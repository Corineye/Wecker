package de.corineye.wecker.daten

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object Termin {
    /**
     * Nächster Termin nach [ab]. Gibt es die Uhrzeit wegen der Sommerzeit-Umstellung nicht
     * (2:30 Uhr), klingelt es zur entsprechend verschobenen Uhrzeit (3:30 Uhr).
     */
    fun naechster(w: Wecker, ab: ZonedDateTime): ZonedDateTime {
        val sprung = Instant.ofEpochMilli(w.ueberspringenBis).atZone(ab.zone)
        val start = if (w.wiederholt && sprung.isAfter(ab)) sprung else ab
        val uhrzeit = LocalTime.of(w.stunde, w.minute)
        for (i in 0L..8L) {
            val tag = start.toLocalDate().plusDays(i)
            if (w.wiederholt && tag.dayOfWeek.value !in w.tage) continue
            val termin = ZonedDateTime.of(tag, uhrzeit, start.zone)
            if (termin.isAfter(start)) return termin
        }
        error("Kein Termin für Wecker ${w.id} mit Tagen ${w.tage}")
    }

    fun naechster(w: Wecker, jetzt: Long = System.currentTimeMillis()): Long =
        naechster(w, Instant.ofEpochMilli(jetzt).atZone(ZoneId.systemDefault())).toInstant().toEpochMilli()

    /** Der Zeitpunkt, an dem es als Nächstes klingelt, auch nach dem Schlummern. */
    fun naechsterUeberhaupt(d: Daten, jetzt: Long): Pair<Wecker, Long>? {
        val regulaer = d.wecker.filter { it.aktiv }.map { it to naechster(it, jetzt) }
        val schlummernd = d.schlummert.mapNotNull { s -> d.wecker(s.weckerId)?.let { it to s.bis } }
        return (regulaer + schlummernd).minByOrNull { it.second }
    }

    /** „7 Std. 12 Min.“, aufgerundet auf volle Minuten. */
    fun dauerText(von: Long, bis: Long): String {
        val minuten = (Duration.ofMillis((bis - von).coerceAtLeast(0)).seconds + 59) / 60
        val tage = minuten / 1440
        val std = minuten % 1440 / 60
        val min = minuten % 60
        return when {
            tage > 0 && std > 0 -> "${tageText(tage)} $std Std."
            tage > 0 -> tageText(tage)
            std > 0 && min > 0 -> "$std Std. $min Min."
            std > 0 -> "$std Std."
            else -> "$min Min."
        }
    }

    private fun tageText(n: Long) = if (n == 1L) "1 Tag" else "$n Tagen"

    private val KURZ = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    fun tageKurz(tage: Set<Int>): String = when (tage) {
        emptySet<Int>() -> "Einmalig"
        (1..7).toSet() -> "Jeden Tag"
        (1..5).toSet() -> "Mo bis Fr"
        setOf(6, 7) -> "Wochenende"
        else -> tage.sorted().joinToString(", ") { KURZ[it - 1] }
    }
}
