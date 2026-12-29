package de.corineye.wecker

import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Schlummernd
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TerminTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    // 2026-12-25 ist ein Freitag.
    private fun zeit(monat: Int, tag: Int, h: Int, m: Int, s: Int = 0) =
        ZonedDateTime.of(2026, monat, tag, h, m, s, 0, berlin)

    private fun w(h: Int, m: Int, vararg tage: Int) = Wecker(1, h, m, tage.toSet())

    @Test
    fun einmaligHeuteOderMorgen() {
        assertEquals(zeit(12, 25, 23, 0), Termin.naechster(w(23, 0), zeit(12, 25, 22, 0)))
        assertEquals(zeit(12, 26, 6, 30), Termin.naechster(w(6, 30), zeit(12, 25, 22, 0)))
        // Genau zur Weckzeit zählt der nächste Tag, sonst würde er sofort erneut klingeln.
        assertEquals(zeit(12, 26, 6, 30), Termin.naechster(w(6, 30), zeit(12, 25, 6, 30)))
        assertEquals(zeit(12, 26, 6, 30), Termin.naechster(w(6, 30), zeit(12, 25, 6, 30, 5)))
    }

    @Test
    fun wochentage() {
        val werktags = w(6, 0, 1, 2, 3, 4, 5)
        assertEquals(zeit(12, 28, 6, 0), Termin.naechster(werktags, zeit(12, 25, 7, 0)))
        // Nur freitags und heute schon vorbei: in einer Woche.
        assertEquals(zeit(12, 18, 6, 0).plusWeeks(1), Termin.naechster(w(6, 0, 5), zeit(12, 18, 6, 0)))
    }

    @Test
    fun auslassen() {
        val w = w(6, 0, 1, 2, 3, 4, 5).copy(ueberspringenBis = zeit(12, 28, 6, 0).toInstant().toEpochMilli())
        assertEquals(zeit(12, 29, 6, 0), Termin.naechster(w, zeit(12, 25, 7, 0)))
        assertEquals(zeit(12, 30, 6, 0), Termin.naechster(w, zeit(12, 29, 7, 0)))
    }

    @Test
    fun zeitumstellung() {
        // 29. März: 2:30 Uhr gibt es nicht.
        assertEquals(zeit(3, 29, 3, 30), Termin.naechster(w(2, 30), zeit(3, 28, 23, 0)))
        // Um 7:00 Uhr wird trotz kürzerer Nacht um 7:00 Uhr geklingelt.
        assertEquals(zeit(3, 29, 7, 0), Termin.naechster(w(7, 0, 7), zeit(3, 28, 23, 0)))
        // 25. Oktober: 2:30 Uhr gibt es zweimal, geklingelt wird nur beim ersten Mal.
        val erstes = Termin.naechster(w(2, 30), zeit(10, 24, 23, 0))!!
        assertEquals(2, erstes.offset.totalSeconds / 3600)
        assertEquals(26, Termin.naechster(w(2, 30), erstes)!!.dayOfMonth)
    }

    @Test
    fun schlummernZaehltAlsNaechstes() {
        val jetzt = zeit(12, 25, 6, 0).toInstant().toEpochMilli()
        val d = Daten(wecker = listOf(w(7, 0)), schlummert = listOf(Schlummernd(1, jetzt + 300_000, 1)))
        assertEquals(jetzt + 300_000, Termin.naechsterUeberhaupt(d, jetzt)!!.second)
    }

    @Test
    fun dauer() {
        fun t(min: Double) = Termin.dauerText(0, (min * 60_000).toLong())
        assertEquals("1 Min.", t(0.2))
        assertEquals("7 Std. 12 Min.", t(7 * 60 + 12.0))
        assertEquals("8 Std.", t(480.0))
        assertEquals("1 Tag 2 Std.", t(1440 + 125.0))
        assertEquals("3 Tagen", t(3 * 1440.0))
    }
}
