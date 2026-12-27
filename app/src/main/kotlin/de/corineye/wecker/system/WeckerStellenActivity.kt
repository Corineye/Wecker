package de.corineye.wecker.system

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.widget.Toast
import de.corineye.wecker.MainActivity
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import java.util.Calendar

/** Nimmt „Stelle einen Wecker auf 7 Uhr“ von Assistenten und anderen Apps entgegen. */
class WeckerStellenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bearbeiten(intent)
        finish()
    }

    private fun bearbeiten(intent: Intent) {
        val stunde = intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
        val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0)
        if (stunde !in 0..23 || minute !in 0..59) {
            // Ohne gültige Uhrzeit soll der Nutzer selbst einen Wecker stellen.
            startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.NEUER_WECKER))
            return
        }
        val tage = intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS).orEmpty()
            .mapNotNull { isoTag(it) }.toSet()
        val name = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().take(60)
        val gleich = { w: Wecker -> w.stunde == stunde && w.minute == minute && w.tage == tage && w.name == name && w.schichtId == null }

        val d = Speicher.aendern { d ->
            if (d.wecker.any(gleich)) {
                d.geschaltet(d.wecker.first(gleich).id, an = true)
            } else {
                val vibration = intent.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true)
                d.copy(wecker = d.wecker + Wecker(d.naechsteId(), stunde, minute, tage, name = name, vibration = vibration))
            }
        }
        val w = d.wecker.first(gleich)
        Planer.neuPlanen(this, w.id)

        val jetzt = System.currentTimeMillis()
        val dauer = Termin.dauerText(jetzt, Termin.naechster(w, jetzt, d.schichtplan) ?: jetzt)
        Toast.makeText(this, "Wecker klingelt in $dauer", Toast.LENGTH_LONG).show()
        if (!intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)) {
            startActivity(Intent(this, MainActivity::class.java))
        }
    }

    private fun isoTag(calendarTag: Int) = when (calendarTag) {
        Calendar.SUNDAY -> 7
        in Calendar.MONDAY..Calendar.SATURDAY -> calendarTag - 1
        else -> null
    }
}
