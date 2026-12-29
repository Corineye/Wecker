package de.corineye.wecker.klingeln

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.net.toUri

private val WECKER_TON: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_ALARM)
    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
    .build()

/** Spielt einen Weckton in Schleife. Ist ein Ton nicht abspielbar, springt ein eingebauter ein. */
class Klang(private val context: Context) {
    private var spieler: MediaPlayer? = null

    fun start(ton: String, laut: Float) {
        stop()
        if (ton == Toene.STILL) return
        spieler = versuchen(ton, laut) ?: versuchen(Toene.eigene.first().kennung, laut)
    }

    fun laut(faktor: Float) {
        spieler?.setVolume(faktor, faktor)
    }

    fun stop() {
        spieler?.release()
        spieler = null
    }

    private fun versuchen(ton: String, laut: Float): MediaPlayer? {
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(WECKER_TON)
            if (ton.startsWith("eigen:")) {
                context.resources.openRawResourceFd(Toene.datei(ton)).use { p.setDataSource(it) }
            } else {
                p.setDataSource(context, ton.toUri())
            }
            p.isLooping = true
            p.setVolume(laut, laut)
            p.setOnErrorListener { _, _, _ ->
                if (ton != Toene.eigene.first().kennung) start(Toene.eigene.first().kennung, laut)
                true
            }
            p.prepare()
            p.start()
            p
        } catch (e: Exception) {
            // Je nach Quelle kommen sehr verschiedene Fehler (gelöscht, gesperrt, kaputt). Es muss trotzdem klingeln.
            Log.w("Wecker", "Ton nicht abspielbar: $ton", e)
            p.release()
            null
        }
    }
}

class Vibration(context: Context) {
    private val motor: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    fun start() {
        val muster = VibrationEffect.createWaveform(longArrayOf(0, 500, 250, 500, 1000), 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            motor.vibrate(muster, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            motor.vibrate(muster, WECKER_TON)
        }
    }

    fun stop() = motor.cancel()
}
