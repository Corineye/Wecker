package de.corineye.wecker.klingeln

import kotlin.math.abs
import kotlin.math.sqrt

/** Zählt kräftiges Schütteln. Bekommt die drei Werte des Beschleunigungssensors in m/s². */
class SchuettelZaehler {
    var anzahl = 0
        private set
    private var bereit = true
    private var zuletzt = 0L

    fun messen(x: Float, y: Float, z: Float, millis: Long) {
        val kraft = abs(sqrt(x * x + y * y + z * z) - ERDE)
        if (bereit && kraft > KRAEFTIG && millis - zuletzt > PAUSE_MS) {
            anzahl++
            bereit = false
            zuletzt = millis
        } else if (kraft < RUHIG) {
            bereit = true
        }
    }

    private companion object {
        const val KRAEFTIG = 11f
        const val RUHIG = 5f
        const val PAUSE_MS = 150L
    }
}

/**
 * Erkennt Schritte am gleichmäßigen Auf und Ab. Androids eigener Schrittzähler bräuchte eine
 * zusätzliche Erlaubnis und meldet Schritte erst spät. Erst nach [ANLAUF] gleichmäßigen Schritten
 * wird gezählt, Schütteln beginnt wieder von vorn.
 */
class SchrittZaehler {
    var anzahl = 0
        private set
    private var mittel = ERDE
    private var glatt = ERDE
    private var oben = false
    private var zuletzt = 0L
    private var folge = 0

    fun messen(x: Float, y: Float, z: Float, millis: Long) {
        val betrag = sqrt(x * x + y * y + z * z)
        mittel += (betrag - mittel) * 0.02f
        glatt += (betrag - glatt) * 0.25f
        if (abs(betrag - ERDE) > ZU_HEFTIG) {
            folge = 0
            return
        }
        val ausschlag = glatt - mittel
        if (!oben && ausschlag > SCHRITT) {
            oben = true
            val abstand = millis - zuletzt
            if (abstand < SCHNELLSTENS_MS) return
            zuletzt = millis
            folge = if (abstand <= LANGSAMSTENS_MS) folge + 1 else 1
            if (folge == ANLAUF) anzahl += ANLAUF else if (folge > ANLAUF) anzahl++
        } else if (oben && ausschlag < SCHRITT / 4) {
            oben = false
        }
    }

    private companion object {
        const val SCHRITT = 0.7f
        const val ZU_HEFTIG = 12f
        const val SCHNELLSTENS_MS = 280L
        const val LANGSAMSTENS_MS = 1300L
        const val ANLAUF = 4
    }
}

private const val ERDE = 9.81f
