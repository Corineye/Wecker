package de.corineye.wecker

import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Gruppe
import de.corineye.wecker.daten.Huerde
import de.corineye.wecker.daten.SchichtArt
import de.corineye.wecker.daten.Schichtplan
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.klingeln.Leise
import de.corineye.wecker.klingeln.Pegel
import de.corineye.wecker.klingeln.SchrittZaehler
import de.corineye.wecker.klingeln.SchuettelZaehler
import de.corineye.wecker.klingeln.gleicherSatz
import de.corineye.wecker.klingeln.menge
import de.corineye.wecker.system.Schichten
import de.corineye.wecker.widget.auslassen
import de.corineye.wecker.widget.dochWecken
import de.corineye.wecker.widget.faelltAus
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuesTest {
    private val zone = ZoneId.systemDefault()
    private fun zeit(tag: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2027, 1, tag, h, m, 0, 0, zone)
    private fun millis(tag: Int, h: Int, m: Int = 0) = zeit(tag, h, m).toInstant().toEpochMilli()

    private val plan = Schichtplan(
        arten = listOf(SchichtArt("f", "Früh", 6 * 60, 14 * 60), SchichtArt("n", "Nacht", 22 * 60, 6 * 60), SchichtArt("z", "Zeitung", 30, 5 * 60)),
        tage = mapOf("2027-01-04" to "f", "2027-01-05" to "f", "2027-01-08" to "n", "2027-01-10" to "z"),
    )
    private val frueh = Wecker(1, 4, 30, schichtId = "f")

    @Test
    fun schichtweckerNurAnSchichttagen() {
        assertEquals(zeit(4, 4, 30), Termin.naechster(frueh, zeit(1, 12), plan))
        assertEquals(zeit(5, 4, 30), Termin.naechster(frueh, zeit(4, 4, 30), plan))
        // Danach steht keine Frühschicht mehr im Plan, also bleibt es still.
        assertNull(Termin.naechster(frueh, zeit(5, 5), plan))
        assertEquals(zeit(8, 18), Termin.naechster(Wecker(2, 18, 0, schichtId = "n"), zeit(1, 12), plan))
        assertNull(Termin.naechster(frueh, zeit(1, 12), Schichtplan()))
    }

    @Test
    fun weckzeitNachSchichtbeginnMeintDenVorabend() {
        val w = Wecker(3, 23, 15, schichtId = "z")
        assertTrue(Termin.amVortag(w, plan))
        assertEquals(zeit(9, 23, 15), Termin.naechster(w, zeit(1, 12), plan))
        assertFalse(Termin.amVortag(frueh, plan))
    }

    @Test
    fun schichtweckerAuslassen() {
        val w = frueh.copy(ueberspringenBis = millis(4, 4, 30))
        assertEquals(zeit(5, 4, 30), Termin.naechster(w, zeit(1, 12), plan))
    }

    @Test
    fun planAusDerKalenderApp() {
        val p = Schichten.lesen(
            """{"version":1,"person":"Corin","stand":5,"tage":{"2027-01-04":"f","quatsch":"f"},
            "arten":[{"id":"f","name":"Früh","kurz":"F","farbe":"#ff9f0a","von":"06:00","bis":"14:00"},
            {"id":"u","name":"Urlaub","kurz":"U","farbe":"#34c759","von":null,"bis":null}]}""",
        )!!
        assertEquals(SchichtArt("f", "Früh", 360, 840, "#ff9f0a"), p.arten[0])
        assertNull(p.art("u")!!.von)
        assertEquals(mapOf("2027-01-04" to "f"), p.tage)
        assertNull("Ein leerer Plan darf den alten nicht ersetzen", Schichten.lesen("""{"arten":[],"tage":{}}"""))
    }

    private val gruppen = Daten(
        gruppen = listOf(Gruppe("a", "Arbeit")),
        wecker = listOf(Wecker(1, gruppeId = "a"), Wecker(2, gruppeId = "a", aktiv = false), Wecker(3)),
    )

    @Test
    fun kategorieSchaltetAlleUndMerktSichDenStand() {
        val aus = gruppen.gruppeGeschaltet("a", an = false)
        assertEquals(listOf(false, false, true), aus.wecker.map(aus::istAn))
        assertEquals(3, Termin.naechsterRegulaer(aus, millis(1, 8))!!.first.id)
        val an = aus.gruppeGeschaltet("a", an = true)
        assertEquals(listOf(true, false, true), an.wecker.map(an::istAn))
        // War in der Kategorie nichts mehr an, gehen beim Einschalten alle an.
        val alle = gruppen.geschaltet(1, an = false).also { assertFalse(it.gruppeAn("a")) }.gruppeGeschaltet("a", an = true)
        assertEquals(listOf(true, true, true), alle.wecker.map(alle::istAn))
    }

    @Test
    fun einzelnerWeckerInAusgeschalteterKategorie() {
        val d = gruppen.gruppeGeschaltet("a", an = false).geschaltet(2, an = true)
        assertEquals("Nur der angetippte Wecker geht an", listOf(false, true, true), d.wecker.map(d::istAn))
        assertTrue(d.gruppeAn("a"))
        assertEquals(1, d.copy(wecker = d.wecker.filter { it.id == 3 }).gruppen.size)
        assertTrue(d.copy(wecker = d.wecker.filter { it.id == 3 }).ohneLeereGruppen().gruppen.isEmpty())
    }

    @Test
    fun widgetLaesstEinmalAus() {
        val jetzt = millis(4, 20)
        val taeglich = Daten(wecker = listOf(Wecker(1, 6, 0, (1..7).toSet()), Wecker(2, 7, 0)))
        val d = taeglich.auslassen(1, millis(5, 6), jetzt)
        assertEquals(millis(6, 6), Termin.naechster(d.wecker(1)!!, jetzt, plan))
        assertEquals(1, d.faelltAus(jetzt)!!.weckerId)
        assertNull("Vorbei", d.faelltAus(millis(5, 7)))
        assertEquals(taeglich.wecker, d.dochWecken(1, millis(5, 6)).wecker)
        // Ein alter Knopfdruck auf einen anderen Termin bewirkt nichts.
        assertEquals(taeglich, taeglich.auslassen(1, millis(4, 6), jetzt))
        // Von Hand wieder eingeschaltet: Es fällt nichts mehr aus.
        assertNull(d.geschaltet(1, an = true).faelltAus(jetzt))
        val einmalig = taeglich.auslassen(2, millis(5, 7), jetzt)
        assertFalse(einmalig.wecker(2)!!.aktiv)
        assertTrue(einmalig.dochWecken(2, millis(5, 7)).wecker(2)!!.aktiv)
    }

    @Test
    fun alteDatenBleibenLesbar() {
        val alt = """{"wecker":[{"id":1,"stunde":5,"aktiv":true,"schluesselId":"x"}],"klingelt":[{"weckerId":1,"seit":3}],"verlauf":[]}"""
        val d = Json { ignoreUnknownKeys = true }.decodeFromString<Daten>(alt)
        assertTrue(d.istAn(d.wecker(1)!!))
        assertEquals(Huerde.KEINE, d.wecker(1)!!.huerde)
        assertEquals(0, d.wecker(1)!!.wachNach)
        assertFalse(d.klingelt.single().nachfrage)
    }

    /** Sensorwerte mit 50 Messungen pro Sekunde. */
    private fun schwingen(sekunden: Int, proSekunde: Double, staerke: Double, messen: (Float, Float, Float, Long) -> Unit) {
        for (i in 0 until sekunden * 50) {
            val t = i / 50.0
            messen(0f, 0f, (9.81 + staerke * sin(2 * PI * proSekunde * t)).toFloat(), 1000 + (t * 1000).toLong())
        }
    }

    @Test
    fun schritteWerdenGezaehltSchuettelnNicht() {
        val gehen = SchrittZaehler().also { z -> schwingen(15, 1.8, 2.5, z::messen) }
        assertTrue("Schritte: ${gehen.anzahl}", gehen.anzahl in 23..28)
        assertEquals(0, SchrittZaehler().also { z -> schwingen(15, 4.0, 18.0, z::messen) }.anzahl)
        assertEquals("Ruhig liegen", 0, SchrittZaehler().also { z -> schwingen(15, 1.8, 0.1, z::messen) }.anzahl)
    }

    @Test
    fun schuettelnMussKraeftigSein() {
        val z = SchuettelZaehler().also { z -> schwingen(5, 3.0, 18.0, z::messen) }
        assertTrue("Geschüttelt: ${z.anzahl}", z.anzahl >= 14)
        assertEquals(0, SchuettelZaehler().also { z2 -> schwingen(5, 1.8, 3.0, z2::messen) }.anzahl)
    }

    @Test
    fun satzOhneKleinlichkeit() {
        assertTrue(gleicherSatz("ich bin  wach und das ist auch gut so. ", "Ich bin wach und das ist auch gut so"))
        assertFalse(gleicherSatz("ich bin wach und das ist gut so", "Ich bin wach und das ist auch gut so"))
        Huerde.entries.filter { it != Huerde.KEINE }.forEach { h -> assertTrue(h.name, h.menge(1) in 1..h.menge(3)) }
    }

    @Test
    fun haltenIstStummUndLoslassenSofortLaut() {
        val p = Pegel(ansteigend = false)
        fun laut(t: Long, haelt: Boolean, scannt: Boolean = false) = p.jetzt(t, haelt, scannt, telefoniert = false)
        assertEquals(1f, laut(0, false), 0f)
        assertEquals(0.3f, laut(200, false, scannt = true), 0f)
        assertEquals(0f, laut(400, true), 0f)
        assertEquals(0f, laut(600, true, scannt = true), 0f)
        assertEquals("Nach dem Loslassen auch beim Scannen laut", 1f, laut(800, false, scannt = true), 0f)
        // Mit dem Finger auf dem Handy eingeschlafen
        assertEquals(0f, laut(1000, true), 0f)
        assertEquals(0f, laut(999 + Leise.HOECHSTENS_MS, true), 0f)
        assertEquals(1f, laut(1000 + Leise.HOECHSTENS_MS, true), 0f)
        assertEquals(1f, laut(1200 + Leise.HOECHSTENS_MS, false), 0f)
        assertEquals("Neu gedrückt gilt wieder", 0f, laut(1400 + Leise.HOECHSTENS_MS, true), 0f)
    }

    @Test
    fun beimScannenNurEineWeileLeiser() {
        val p = Pegel(ansteigend = false)
        var t = 0L
        while (t < Pegel.DAEMPFEN_MS) {
            assertEquals(0.3f, p.jetzt(t, gehalten = false, scannt = true, telefoniert = false), 0f)
            t += 200
        }
        p.jetzt(t, gehalten = false, scannt = true, telefoniert = false)
        assertEquals(1f, p.jetzt(t + 200, gehalten = false, scannt = true, telefoniert = false), 0f)
    }

    /** Aufbau der Datei aus Fassung 1.0.1. Schlägt das fehl, gingen beim Update gestellte Wecker verloren. */
    @Test
    fun weckerAusAlterFassungBleibenErhalten() {
        val alt = javaClass.getResource("/wecker-1.0.1.json")!!.readText()
        val d = Speicher.lesen(alt)!!
        assertEquals(listOf("05:15", "09:30", "13:00"), d.wecker.map { "%02d:%02d".format(it.stunde, it.minute) })
        assertEquals(listOf(true, false, true), d.wecker.map(d::istAn))
        assertEquals(setOf(1, 2, 3, 4, 5), d.wecker(1)!!.tage)
        assertEquals("Buch am Bett", d.schluessel(d.wecker(1)!!.schluesselId)?.name)
        assertEquals(SchluesselArt.NFC, d.schluessel(d.wecker(2)!!.schluesselId)?.art)
        assertEquals(100, d.wecker(1)!!.lautstaerke)
        assertEquals(1, d.verlauf.size)
    }
}
