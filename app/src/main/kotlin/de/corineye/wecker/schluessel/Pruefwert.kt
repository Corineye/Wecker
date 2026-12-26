package de.corineye.wecker.schluessel

import de.corineye.wecker.daten.Schluessel
import de.corineye.wecker.daten.SchluesselArt
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/** Was Kamera oder NFC gerade gelesen haben. */
data class Gelesen(val art: SchluesselArt, val inhalt: String, val typ: String)

/**
 * Codes können Vertrauliches enthalten, z. B. ein WLAN-Passwort im QR-Code.
 * Deshalb wird nie der Inhalt gespeichert, sondern nur ein gesalzener Prüfwert.
 */
object Pruefwert {
    fun anlegen(name: String, g: Gelesen): Schluessel {
        val salz = ByteArray(16).also { SecureRandom().nextBytes(it) }.hex()
        return Schluessel(UUID.randomUUID().toString(), name, g.art, salz, rechnen(salz, g.inhalt), g.typ)
    }

    fun passt(s: Schluessel, g: Gelesen) =
        s.art == g.art && MessageDigest.isEqual(
            s.pruefwert.toByteArray(),
            rechnen(s.salz, g.inhalt).toByteArray(),
        )

    private fun rechnen(salz: String, inhalt: String) =
        MessageDigest.getInstance("SHA-256").digest((salz + inhalt).toByteArray()).hex()

    fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
}
