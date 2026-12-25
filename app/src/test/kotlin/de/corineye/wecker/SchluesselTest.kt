package de.corineye.wecker

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.schluessel.CodeLeser
import de.corineye.wecker.schluessel.Gelesen
import de.corineye.wecker.schluessel.Nfc
import de.corineye.wecker.schluessel.NfcErgebnis
import de.corineye.wecker.schluessel.Pruefwert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SchluesselTest {
    private val isbn = "9783161484100"

    /** Malt den Code wie ein Kamerabild: grauer Rand, Zeilen mit Auffüllung. */
    private fun bild(inhalt: String, format: BarcodeFormat, drehen: Boolean): Gelesen? {
        val b = 1280
        val h = 720
        val zeile = 1344
        val code = MultiFormatWriter().encode(inhalt, format, 420, if (format == BarcodeFormat.QR_CODE) 420 else 200)
        val y = ByteArray(zeile * h) { 200.toByte() }
        for (cy in 0 until code.height) {
            for (cx in 0 until code.width) {
                val px = 400 + if (drehen) code.height - 1 - cy else cx
                val py = 140 + if (drehen) cx else cy
                y[py * zeile + px] = if (code[cx, cy]) 30 else 225.toByte()
            }
        }
        return CodeLeser().lesen(y, zeile, b, h)
    }

    @Test
    fun liestIsbnInJederLage() {
        for (drehen in listOf(false, true)) {
            assertEquals(Gelesen(SchluesselArt.CODE, isbn, "ISBN"), bild(isbn, BarcodeFormat.EAN_13, drehen))
        }
    }

    @Test
    fun liestStrichcodeUndQr() {
        assertEquals("Strichcode", bild("4006381333931", BarcodeFormat.EAN_13, true)?.typ)
        assertEquals(Gelesen(SchluesselArt.CODE, "WIFI:S:x;P:geheim;;", "QR-Code"), bild("WIFI:S:x;P:geheim;;", BarcodeFormat.QR_CODE, false))
    }

    @Test
    fun leeresBild() = assertNull(CodeLeser().lesen(ByteArray(640 * 480) { 90 }, 640, 640, 480))

    @Test
    fun pruefwertVerraetNichts() {
        val g = Gelesen(SchluesselArt.CODE, "WIFI:P:geheim;;", "QR-Code")
        val s = Pruefwert.anlegen("Router", g)
        assertTrue(Pruefwert.passt(s, g))
        assertFalse(Pruefwert.passt(s, g.copy(inhalt = "anders")))
        assertFalse(Pruefwert.passt(s, g.copy(art = SchluesselArt.NFC)))
        assertFalse(s.toString().contains("geheim"))
    }

    @Test
    fun nfcMitWechselnderNummer() {
        assertEquals(NfcErgebnis.WechselndeNummer, Nfc.auswerten(byteArrayOf(0x08, 1, 2, 3)))
        assertEquals(NfcErgebnis.WechselndeNummer, Nfc.auswerten(ByteArray(0)))
        val tag = Nfc.auswerten(byteArrayOf(0x04, 1, 2, 3, 4, 5, 0x7f)) as NfcErgebnis.Tag
        assertEquals("0401020304057f", tag.gelesen.inhalt)
    }
}
