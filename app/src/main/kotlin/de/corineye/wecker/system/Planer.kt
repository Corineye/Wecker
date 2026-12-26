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
    private const val SCHLUMMER_VERSATZ = 1_000_000

    fun allesPlanen(context: Context, jetzt: Long = System.currentTimeMillis()) {
        verpassteBehandeln(context, jetzt)
        val vorher = Speicher.jetzt.geplant.keys
        val nachher = Speicher.aendern { d ->
            d.copy(
                geplant = d.wecker.filter { it.aktiv }.associate { w ->
                    val alt = d.geplant[w.id]
                    val unterwegs = alt != null && alt <= jetzt && alt > jetzt - UNTERWEGS_MS
                    w.id to if (unterwegs) alt!! else Termin.naechster(w, jetzt)
                },
            )
        }
        (vorher - nachher.geplant.keys).forEach { abmelden(context, it, schlummer = false) }
        nachher.geplant.forEach { (id, zeit) -> if (zeit > jetzt) anmelden(context, id, zeit, schlummer = false) }
        nachher.schlummert.forEach { anmelden(context, it.weckerId, maxOf(it.bis, jetzt + 1000), schlummer = true) }
        Meldungen.schlummerAnzeigen(context, nachher)
    }

    /** Nach Änderungen an einem Wecker: alten Termin vergessen und neu planen. */
    fun neuPlanen(context: Context, id: Int) {
        Speicher.aendern { it.copy(geplant = it.geplant - id) }
        abmelden(context, id, schlummer = false)
        allesPlanen(context)
    }

    fun schlummerAbmelden(context: Context, id: Int) = abmelden(context, id, schlummer = true)

    private fun verpassteBehandeln(context: Context, jetzt: Long) {
        val d = Speicher.jetzt
        val faellig = d.geplant.filterValues { it <= jetzt - UNTERWEGS_MS }
        if (faellig.isEmpty()) return
        val verpasst = mutableListOf<Wecker>()
        faellig.forEach { (id, zeit) ->
            val w = d.wecker(id)?.takeIf { it.aktiv } ?: return@forEach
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

    private fun anmelden(context: Context, id: Int, zeit: Long, schlummer: Boolean) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val ziel = ausloeser(context, id, schlummer, PendingIntent.FLAG_UPDATE_CURRENT)!!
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

    private fun abmelden(context: Context, id: Int, schlummer: Boolean) {
        val ziel = ausloeser(context, id, schlummer, PendingIntent.FLAG_NO_CREATE) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(ziel)
        ziel.cancel()
    }

    private fun ausloeser(context: Context, id: Int, schlummer: Boolean, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(
            context,
            if (schlummer) id + SCHLUMMER_VERSATZ else id,
            Intent(context, WeckerEmpfaenger::class.java)
                .setAction(WeckerEmpfaenger.KLINGELN)
                .putExtra(WeckerEmpfaenger.ID, id)
                .putExtra(WeckerEmpfaenger.SCHLUMMER, schlummer),
            flag or PendingIntent.FLAG_IMMUTABLE,
        )
}
