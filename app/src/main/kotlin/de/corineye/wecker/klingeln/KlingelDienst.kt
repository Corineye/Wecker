package de.corineye.wecker.klingeln

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import de.corineye.wecker.daten.Klingelnd
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.system.Meldungen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ceil

/**
 * Klingelt, solange in den Daten ein klingelnder Wecker steht. Läuft unabhängig von der Anzeige:
 * Wegwischen oder Schließen der App macht den Wecker nicht leise.
 */
class KlingelDienst : LifecycleService() {
    private val klang by lazy { Klang(this) }
    private val vibration by lazy { Vibration(this) }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private var wach: PowerManager.WakeLock? = null
    private var verlauf: Job? = null

    override fun onCreate() {
        super.onCreate()
        laeuft = true
        wach = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wecker:klingeln")
            .apply { acquire(HOECHSTDAUER_MS * 2) }
        vordergrund(meldung())
        lifecycleScope.launch {
            Speicher.daten.map { it.klingelt.firstOrNull() }.distinctUntilChanged().collect(::wechseln)
        }
        lifecycleScope.launch {
            KlingelActivity.sichtbar.collect {
                if (Speicher.jetzt.klingelt.isNotEmpty()) vordergrund(meldung())
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        vordergrund(meldung())
        if (Speicher.jetzt.klingelt.isEmpty()) beenden()
        return START_STICKY
    }

    private fun meldung() = Meldungen.klingelt(this, Speicher.jetzt, leise = KlingelActivity.sichtbar.value)

    private fun vordergrund(n: Notification) {
        val typ = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, Meldungen.KLINGELN_ID, n, typ)
        } catch (e: IllegalStateException) {
            // Möglich, wenn Android den Dienst selbst neu startet. Klingeln ist wichtiger als die Anzeige.
            Log.e("Wecker", "Vordergrunddienst nicht erlaubt", e)
        }
    }

    private fun wechseln(k: Klingelnd?) {
        verlauf?.cancel()
        klang.stop()
        vibration.stop()
        val w = k?.let { Speicher.jetzt.wecker(it.weckerId) }
        if (w == null) {
            // Ein Eintrag ohne Wecker darf nachfolgende nicht aufhalten.
            if (k != null) Speicher.aendern { it.copy(klingelt = it.klingelt - k) } else beenden()
            return
        }
        vordergrund(meldung())
        lautstaerkeSetzen(w)
        verlauf = lifecycleScope.launch { klingeln(k, w) }
    }

    private suspend fun klingeln(k: Klingelnd, w: Wecker) {
        val start = SystemClock.elapsedRealtime()
        val pegel = Pegel(w.ansteigend)
        val vibriert = w.vibration || w.ton == Toene.STILL
        klang.start(w.ton, if (w.ansteigend) Pegel.ANFANG else 1f)
        if (vibriert) vibration.start()
        var stumm = false
        while (true) {
            val gehalten = Leise.gehalten.value
            val dauer = SystemClock.elapsedRealtime() - start
            if (dauer > HOECHSTDAUER_MS) {
                Ablauf.aufgeben(this, k.weckerId)
                return
            }
            val wert = pegel.jetzt(dauer, gehalten, scannerOffen, telefoniert())
            klang.laut(wert)
            laut = wert
            if (vibriert && stumm != (wert == 0f)) {
                stumm = wert == 0f
                if (stumm) vibration.stop() else vibration.start()
            }
            // Beim Halten und Loslassen nicht erst den nächsten Takt abwarten.
            withTimeoutOrNull(TAKT_MS) { Leise.gehalten.first { it != gehalten } }
        }
    }

    private fun telefoniert() =
        audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION

    /** Der Wecker bringt seine Lautstärke selbst mit, egal wie das Handy gerade steht. */
    private fun lautstaerkeSetzen(w: Wecker) {
        val hoechste = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val vorher = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        Speicher.aendern { if (it.alteLautstaerke == null) it.copy(alteLautstaerke = vorher) else it }
        stelleLautstaerke(ceil(hoechste * w.lautstaerke / 100f).toInt().coerceIn(1, hoechste))
    }

    private fun stelleLautstaerke(wert: Int) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, wert, 0)
        } catch (e: SecurityException) {
            Log.w("Wecker", "Lautstärke lässt sich gerade nicht ändern", e)
        }
    }

    private fun beenden() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(this).cancel(Meldungen.KLINGELN_ID)
        stopSelf()
    }

    override fun onDestroy() {
        verlauf?.cancel()
        klang.stop()
        vibration.stop()
        Speicher.jetzt.alteLautstaerke?.let { alt ->
            stelleLautstaerke(alt)
            Speicher.aendern { it.copy(alteLautstaerke = null) }
        }
        wach?.takeIf { it.isHeld }?.release()
        laeuft = false
        super.onDestroy()
        // Ist genau beim Beenden ein weiterer Wecker losgegangen, übernimmt ein neuer Dienst.
        if (Speicher.jetzt.klingelt.isNotEmpty()) {
            runCatching { starten(applicationContext) }
                .onFailure { Log.e("Wecker", "Neustart des Klingeldienstes fehlgeschlagen", it) }
        }
    }

    companion object {
        const val HOECHSTDAUER_MS = 60 * 60_000L
        private const val TAKT_MS = 200L

        @Volatile
        var laeuft = false
            private set

        @Volatile
        var scannerOffen = false

        /** Zuletzt eingestellte Lautstärke des Wecktons, von 0 bis 1. */
        @Volatile
        var laut = 0f
            private set

        fun starten(context: Context) {
            val dienst = context.startForegroundService(Intent(context, KlingelDienst::class.java))
            if (dienst != null) {
                laeuft = true
            } else {
                // Bis Android 11 lehnt das System den Dienst still ab, wenn die App unter „Akku“ eingeschränkt ist.
                // Die Vollbild-Mitteilung öffnet dann den Klingelbildschirm, und der darf den Dienst starten.
                Log.w("Wecker", "Klingeldienst abgelehnt, öffne den Klingelbildschirm")
                Meldungen.zeigen(context, Meldungen.KLINGELN_ID, Meldungen.klingelt(context, Speicher.jetzt, leise = false))
            }
        }
    }
}
