package de.corineye.wecker.klingeln

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Solange der Finger auf „Gedrückt halten“ liegt, ist der Wecker stumm. Danach klingelt er sofort weiter.
 * Ausschalten geht weiterhin nur mit Code, Tag oder Aufgabe.
 */
object Leise {
    private val _gehalten = MutableStateFlow(false)
    val gehalten: StateFlow<Boolean> = _gehalten

    fun halten() {
        _gehalten.value = true
    }

    fun loslassen() {
        _gehalten.value = false
    }
}

/** Rechnet aus, wie laut es gerade sein soll, von 0 bis 1. */
class Pegel(private val ansteigend: Boolean) {
    private var gedaempftBis = DAEMPFEN_MS
    private var gedaempft = 0L
    private var zuletzt = 0L

    /** [dauer] ist die Zeit seit Beginn des Klingelns. */
    fun jetzt(dauer: Long, gehalten: Boolean, scannt: Boolean, telefoniert: Boolean): Float {
        val vergangen = dauer - zuletzt
        zuletzt = dauer
        if (gehalten) {
            // Wer losgelassen hat, soll es auch beim Scannen wieder richtig hören.
            gedaempftBis = 0
            return 0f
        }
        val anstieg = if (ansteigend) (dauer / ANSTIEG_MS).coerceIn(ANFANG, 1f) else 1f
        val leiser = scannt && gedaempft < gedaempftBis
        if (leiser) gedaempft += vergangen
        return anstieg * when {
            telefoniert -> 0.08f
            leiser -> 0.3f
            else -> 1f
        }
    }

    companion object {
        const val ANFANG = 0.08f
        private const val ANSTIEG_MS = 40_000f

        /** So lange klingelt es beim Scannen leiser, danach wieder normal. */
        const val DAEMPFEN_MS = 90_000L
    }
}
