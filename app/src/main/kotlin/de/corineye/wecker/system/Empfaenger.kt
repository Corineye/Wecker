package de.corineye.wecker.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.KlingelDienst

/** Wird von Androids AlarmManager zur Weckzeit gerufen. */
class WeckerEmpfaenger : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(ID, -1)
        when (intent.action) {
            KLINGELN -> Ablauf.faellig(context, id, intent.getBooleanExtra(SCHLUMMER, false))
            SCHLUMMERN -> Ablauf.schlummern(context, id)
            AUSSCHALTEN -> if (Speicher.jetzt.wecker(id)?.let(Ablauf::frei) == true) Ablauf.ausschalten(context, id)
            WEGGEWISCHT -> if (Speicher.jetzt.klingelt.firstOrNull()?.weckerId == id) {
                if (Speicher.jetzt.wecker(id)?.let(Ablauf::frei) == true) {
                    Ablauf.ausschalten(context, id)
                } else {
                    // Mit Code kommt die Mitteilung gleich zurück.
                    KlingelDienst.starten(context)
                }
            }
            WACH_FRAGEN -> Ablauf.nachfragen(context, id)
            WACH -> Ablauf.wach(context, id)
        }
    }

    companion object {
        const val KLINGELN = "de.corineye.wecker.KLINGELN"
        const val SCHLUMMERN = "de.corineye.wecker.SCHLUMMERN"
        const val AUSSCHALTEN = "de.corineye.wecker.AUSSCHALTEN"
        const val WEGGEWISCHT = "de.corineye.wecker.WEGGEWISCHT"
        const val WACH_FRAGEN = "de.corineye.wecker.WACH_FRAGEN"
        const val WACH = "de.corineye.wecker.WACH"
        const val ID = "id"
        const val SCHLUMMER = "schlummer"
    }
}

/** Android vergisst Wecker bei Neustart. Hier werden sie wieder angemeldet. */
class NeuPlanenEmpfaenger : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // Uhr umgestellt: Alte Zeitpunkte sagen nichts mehr darüber aus, ob etwas verpasst wurde.
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                Speicher.aendern { it.copy(geplant = emptyMap()) }
            // Die Kalender-App meldet einen neuen Schichtplan. Geplant wird, sobald er geholt ist.
            Schichten.GEAENDERT -> {
                val offen = goAsync()
                Schichten.holenDanach(context) { offen.finish() }
                return
            }
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> Unit
            else -> return
        }
        Ablauf.nachNeustart(context)
        Planer.allesPlanen(context)
        Schichten.holenDanach(context)
    }
}
