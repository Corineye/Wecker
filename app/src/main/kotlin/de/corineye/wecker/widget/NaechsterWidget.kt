package de.corineye.wecker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import de.corineye.wecker.MainActivity
import de.corineye.wecker.R
import de.corineye.wecker.daten.Ausgelassen
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.system.Meldungen
import de.corineye.wecker.system.Planer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Zeigt auf dem Startbildschirm den nächsten Wecker und lässt ihn auf Wunsch einmal aus. */
class NaechsterWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, bauen(context, Speicher.jetzt, System.currentTimeMillis()))
    }

    companion object {
        fun auffrischen(context: Context) {
            // Das Widget ist nur Anzeige. Ein Fehler hier darf das Planen nie stören.
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, NaechsterWidget::class.java))
                if (ids.isNotEmpty()) manager.updateAppWidget(ids, bauen(context, Speicher.jetzt, System.currentTimeMillis()))
            } catch (e: RuntimeException) {
                Log.w("Wecker", "Widget lässt sich nicht auffrischen", e)
            }
        }

        fun bauen(context: Context, d: Daten, jetzt: Long): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_naechster)
            v.setOnClickPendingIntent(
                R.id.widget,
                PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            val naechster = Termin.naechsterRegulaer(d, jetzt)
            val ausgelassen = d.faelltAus(jetzt)
            if (naechster == null) {
                v.setTextViewText(R.id.widget_oben, "Wecker")
                v.setTextViewText(R.id.widget_zeit, "Aus")
            } else {
                val (w, zeit) = naechster
                // Der Wochentag stimmt auch dann noch, wenn das Widget über Mitternacht stehen bleibt.
                val tag = Instant.ofEpochMilli(zeit).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("EEEE, d. MMM", Locale.GERMAN))
                v.setTextViewText(R.id.widget_oben, tag)
                v.setTextViewText(R.id.widget_zeit, Meldungen.uhrzeit(context, zeit))
                v.setOnClickPendingIntent(R.id.widget_taste, taste(context, WidgetTaste.AUSLASSEN, w.id, zeit))
            }
            val unten = if (ausgelassen != null) {
                "${Meldungen.uhrzeit(context, ausgelassen.zeit)} fällt aus"
            } else {
                naechster?.first?.name.orEmpty()
            }
            v.setTextViewText(R.id.widget_unten, unten)
            v.setViewVisibility(R.id.widget_unten, if (unten.isEmpty()) View.GONE else View.VISIBLE)
            v.setTextViewText(R.id.widget_taste, if (ausgelassen != null) "Doch\nwecken" else "Einmal\nauslassen")
            if (ausgelassen != null) {
                v.setOnClickPendingIntent(R.id.widget_taste, taste(context, WidgetTaste.ZURUECK, ausgelassen.weckerId, ausgelassen.zeit))
            }
            v.setViewVisibility(R.id.widget_taste, if (naechster == null && ausgelassen == null) View.GONE else View.VISIBLE)
            return v
        }

        private fun taste(context: Context, was: String, id: Int, zeit: Long) = PendingIntent.getBroadcast(
            context,
            5,
            Intent(context, WidgetTaste::class.java).setAction(was)
                .putExtra(WidgetTaste.ID, id).putExtra(WidgetTaste.ZEIT, zeit),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class WidgetTaste : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(ID, -1)
        val zeit = intent.getLongExtra(ZEIT, 0)
        val neu = Speicher.aendern { d ->
            when (intent.action) {
                AUSLASSEN -> d.auslassen(id, zeit, System.currentTimeMillis())
                ZURUECK -> d.dochWecken(id, zeit)
                else -> d
            }
        }
        if (neu.wecker(id) != null) Planer.neuPlanen(context, id)
    }

    companion object {
        const val AUSLASSEN = "de.corineye.wecker.AUSLASSEN"
        const val ZURUECK = "de.corineye.wecker.DOCH_WECKEN"
        const val ID = "id"
        const val ZEIT = "zeit"
    }
}

/** Der ausgelassene Termin, solange er noch bevorsteht und niemand den Wecker anders gestellt hat. */
fun Daten.faelltAus(jetzt: Long): Ausgelassen? = ausgelassen?.takeIf { a ->
    val w = wecker(a.weckerId) ?: return null
    a.zeit > jetzt && if (w.wiederholt) istAn(w) && w.ueberspringenBis == a.zeit else !w.aktiv
}

/** Lässt genau den angezeigten Termin aus. Ist er inzwischen ein anderer, passiert nichts. */
fun Daten.auslassen(id: Int, zeit: Long, jetzt: Long): Daten {
    val w = wecker(id) ?: return this
    if (!istAn(w) || zeit <= jetzt || Termin.naechster(w, jetzt, schichtplan) != zeit) return this
    return mitWecker(id) { if (it.wiederholt) it.copy(ueberspringenBis = zeit) else it.copy(aktiv = false) }
        .copy(ausgelassen = Ausgelassen(id, zeit))
}

fun Daten.dochWecken(id: Int, zeit: Long): Daten {
    if (ausgelassen != Ausgelassen(id, zeit)) return this
    return mitWecker(id) {
        if (it.wiederholt) (if (it.ueberspringenBis == zeit) it.copy(ueberspringenBis = 0) else it) else it.copy(aktiv = true)
    }.copy(ausgelassen = null)
}
