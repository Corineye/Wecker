package de.corineye.wecker.schluessel

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.HybridBinarizer
import de.corineye.wecker.daten.SchluesselArt

/** Liest Strich- und QR-Codes aus einem Helligkeitsbild, komplett auf dem Gerät. */
class CodeLeser {
    private val leser = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
                    BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.ITF,
                    BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC,
                ),
            ),
        )
    }

    /** [bild] enthält einen Helligkeitswert pro Pixel, zeilenweise mit [zeile] Bytes Abstand. */
    fun lesen(bild: ByteArray, zeile: Int, breite: Int, hoehe: Int): Gelesen? {
        val gerade = PlanarYUVLuminanceSource(bild, zeile, hoehe, 0, 0, breite, hoehe, false)
        versuchen(gerade)?.let { return it }
        // Strichcodes werden nur entlang der Zeilen erkannt, deshalb ein zweiter Versuch um 90° gedreht.
        val gedreht = ByteArray(breite * hoehe)
        for (y in 0 until hoehe) {
            for (x in 0 until breite) gedreht[x * hoehe + hoehe - 1 - y] = bild[y * zeile + x]
        }
        return versuchen(PlanarYUVLuminanceSource(gedreht, hoehe, breite, 0, 0, hoehe, breite, false))
    }

    private fun versuchen(quelle: LuminanceSource): Gelesen? = try {
        auswerten(leser.decodeWithState(BinaryBitmap(HybridBinarizer(quelle))))
    } catch (_: NotFoundException) {
        null
    } finally {
        leser.reset()
    }

    companion object {
        fun auswerten(r: Result): Gelesen {
            // UPC-A ist EAN-13 mit führender Null. Je nach Bild wird mal das eine, mal das andere erkannt.
            val inhalt = if (r.barcodeFormat == BarcodeFormat.UPC_A) "0" + r.text else r.text
            val buch = r.barcodeFormat == BarcodeFormat.EAN_13 &&
                (inhalt.startsWith("978") || inhalt.startsWith("979"))
            val typ = when (r.barcodeFormat) {
                BarcodeFormat.QR_CODE -> "QR-Code"
                BarcodeFormat.DATA_MATRIX -> "Data-Matrix-Code"
                BarcodeFormat.AZTEC -> "Aztec-Code"
                else -> if (buch) "ISBN" else "Strichcode"
            }
            return Gelesen(SchluesselArt.CODE, inhalt, typ)
        }
    }
}
