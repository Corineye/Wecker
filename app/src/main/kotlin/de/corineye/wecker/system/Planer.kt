package de.corineye.wecker.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import de.corineye.wecker.MainActivity
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.EreignisArt
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.ereignisse.Ereignisse
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.widget.NaechsterWidget
import de.corineye.wecker.widget.faelltAus

/**
 * Meldet alle Termine über [AlarmManager.setAlarmClock] bei Android an. Das ist die Schnittstelle
 * für echte Wecker: Sie weckt auch im Tiefschlaf auf die Minute genau, und Android zeigt den
 * nächsten Termin in der Statusleiste und auf dem Sperrbildschirm.
 */
object Planer {
    /** Bis zu dieser Verspätung wird ein verpasster Wecker noch nachgeholt (z. B. nach Neustart). */
    private const val NACHHOLEN_MS = 30 * 60_000L

    /** So lange darf ein fälliger Termin unterwegs sein, bevor er als verpasst gilt. */
    private const val UNTERWEGS_MS = 60_000L
    private const val VERSATZ = 1_000_000

    private enum class Anlass { TERMIN, SCHLUMMERN, WACH }

    /**
     * Immer nur ein Durchgang zur selben Zeit: Der Schichtplan kommt aus einem eigenen Thread und
     * könnte sonst einen gerade geänderten Wecker mit der alten Uhrzeit wieder anmelden.
     */
    @Synchronized
    fun allesPlanen(context: Context, jetzt: Long = System.currentTimeMillis()) {
        verpassteBehandeln(context, jetzt)
        val vorher = Speicher.jetzt.geplant.keys
        val nachher = Speicher.aendern { d ->
            d.copy(
                geplant = d.wecker.filter(d::istAn).mapNotNull { w ->
                    val alt = d.geplant[w.id]
                    val unterwegs = alt != null && alt <= jetzt && alt > jetzt - UNTERWEGS_MS
                    (if (unterwegs) alt else Termin.naechster(w, jetzt, d.schichtplan))?.let { w.id to it }
                }.toMap(),
                wachFragen = d.wachFragen.filter { f ->
                    d.wecker(f.weckerId) != null && (f.bis ?: (f.fragtUm + Ablauf.WACH_FRIST_MS)) > jetzt - NACHHOLEN_MS
                },
                ausgelassen = d.faelltAus(jetzt),
            )
        }
        (vorher - nachher.geplant.keys).forEach { abmelden(context, it) }
        nachher.geplant.forEach { (id, zeit) -> if (zeit > jetzt) anmelden(context, id, zeit) }
        nachher.schlummert.forEach { anmelden(context, it.weckerId, maxOf(it.bis, jetzt + 1000), Anlass.SCHLUMMERN) }
        // Beantwortete Fragen abmelden, sonst zeigt Android weiter einen Wecker in der Statusleiste.
        nachher.wecker.filter { w -> nachher.wachFragen.none { it.weckerId == w.id } }
            .forEach { abmelden(context, it.id, Anlass.WACH) }
        nachher.wachFragen.forEach { anmelden(context, it.weckerId, maxOf(it.bis ?: it.fragtUm, jetzt + 1000), Anlass.WACH) }
        Meldungen.schlummerAnzeigen(context, nachher)
        Meldungen.wachFrageAnzeigen(context, nachher)
        NaechsterWidget.auffrischen(context)
    }

    /** Nach Änderungen an einem Wecker: alten Termin vergessen und neu planen. */
    @Synchronized
    fun neuPlanen(context: Context, id: Int) {
        Speicher.aendern { it.copy(geplant = it.geplant - id) }
        abmelden(context, id)
        abmelden(context, id, Anlass.WACH)
        allesPlanen(context)
    }

    fun schlummerAbmelden(context: Context, id: Int) = abmelden(context, id, Anlass.SCHLUMMERN)

    private fun verpassteBehandeln(context: Context, jetzt: Long) {
        val d = Speicher.jetzt
        val faellig = d.geplant.filterValues { it <= jetzt - UNTERWEGS_MS }
        if (faellig.isEmpty()) return
        val verpasst = mutableListOf<Wecker>()
        faellig.forEach { (id, zeit) ->
            val w = d.wecker(id)?.takeIf(d::istAn) ?: return@forEach
            if (jetzt - zeit <= NACHHOLEN_MS) {
                Speicher.aendern { it.alsSchlummernd(id, jetzt + 2000) }
            } else {
                verpasst += w
            }
        }
        Speicher.aendern { alt ->
            alt.copy(
                geplant = alt.geplant - faellig.keys,
                wecker = alt.wecker.map { if (it.id in faellig && !it.wiederholt) it.copy(aktiv = false) else it },
            )
        }
        verpasst.forEach {
            Ereignisse.melden(EreignisArt.VERPASST, it)
            Meldungen.verpasst(context, it, faellig.getValue(it.id))
        }
    }

    private fun Daten.alsSchlummernd(id: Int, bis: Long) = copy(
        schlummert = schlummert.filter { it.weckerId != id } +
            de.corineye.wecker.daten.Schlummernd(id, bis, geschlummert = 0),
    )

    private fun anmelden(context: Context, id: Int, zeit: Long, anlass: Anlass = Anlass.TERMIN) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val ziel = ausloeser(context, id, anlass, PendingIntent.FLAG_UPDATE_CURRENT)!!
        val zeigen = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
            // Nur auf Android 12 abschaltbar. Die App warnt dann deutlich auf der Startseite.
            Log.w("Wecker", "Genaue Wecker sind nicht erlaubt, plane ungenau")
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, zeit, ziel)
            return
        }
        manager.setAlarmClock(AlarmManager.AlarmClockInfo(zeit, zeigen), ziel)
    }

    private fun abmelden(context: Context, id: Int, anlass: Anlass = Anlass.TERMIN) {
        val ziel = ausloeser(context, id, anlass, PendingIntent.FLAG_NO_CREATE) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(ziel)
        ziel.cancel()
    }

    private fun ausloeser(context: Context, id: Int, anlass: Anlass, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(
            context,
            id + anlass.ordinal * VERSATZ,
            Intent(context, WeckerEmpfaenger::class.java)
                .setAction(if (anlass == Anlass.WACH) WeckerEmpfaenger.WACH_FRAGEN else WeckerEmpfaenger.KLINGELN)
                .putExtra(WeckerEmpfaenger.ID, id)
                .putExtra(WeckerEmpfaenger.SCHLUMMER, anlass == Anlass.SCHLUMMERN),
            flag or PendingIntent.FLAG_IMMUTABLE,
        )
}
