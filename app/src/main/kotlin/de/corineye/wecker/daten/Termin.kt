package de.corineye.wecker.daten

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object Termin {
    /**
     * Nächster Termin nach [ab], `null` nur bei Schichtweckern ohne passende Schicht im [plan].
     * Gibt es die Uhrzeit wegen der Sommerzeit-Umstellung nicht (2:30 Uhr), klingelt es zur
     * entsprechend verschobenen Uhrzeit (3:30 Uhr).
     */
    fun naechster(w: Wecker, ab: ZonedDateTime, plan: Schichtplan = Schichtplan()): ZonedDateTime? {
        val sprung = Instant.ofEpochMilli(w.ueberspringenBis).atZone(ab.zone)
        val start = if (w.wiederholt && sprung.isAfter(ab)) sprung else ab
        val uhrzeit = LocalTime.of(w.stunde, w.minute)
        val kandidaten = if (w.schichtId != null) {
            schichtTage(w, plan)
        } else {
            (0L..8L).asSequence().map { start.toLocalDate().plusDays(it) }
                .filter { !w.wiederholt || it.dayOfWeek.value in w.tage }
        }
        return kandidaten.map { ZonedDateTime.of(it, uhrzeit, start.zone) }.firstOrNull { it.isAfter(start) }
    }

    /** Liegt die Weckzeit nach dem Beginn der Schicht, ist der Abend davor gemeint. */
    fun amVortag(w: Wecker, plan: Schichtplan) = plan.art(w.schichtId)?.von?.let { w.minuteDesTages > it } == true

    private fun schichtTage(w: Wecker, plan: Schichtplan): Sequence<LocalDate> {
        val versatz = if (amVortag(w, plan)) -1L else 0L
        return plan.tage.filterValues { it == w.schichtId }.keys.sorted().asSequence()
            .map { LocalDate.parse(it).plusDays(versatz) }
    }

    fun naechster(w: Wecker, jetzt: Long, plan: Schichtplan): Long? =
        naechster(w, Instant.ofEpochMilli(jetzt).atZone(ZoneId.systemDefault()), plan)?.toInstant()?.toEpochMilli()

    /** Der nächste reguläre Termin aller eingeschalteten Wecker. */
    fun naechsterRegulaer(d: Daten, jetzt: Long): Pair<Wecker, Long>? =
        d.wecker.filter(d::istAn).mapNotNull { w -> naechster(w, jetzt, d.schichtplan)?.let { w to it } }.minByOrNull { it.second }

    /** Der Zeitpunkt, an dem es als Nächstes klingelt, auch nach dem Schlummern. */
    fun naechsterUeberhaupt(d: Daten, jetzt: Long): Pair<Wecker, Long>? {
        val schlummernd = d.schlummert.mapNotNull { s -> d.wecker(s.weckerId)?.let { it to s.bis } }
        return (schlummernd + listOfNotNull(naechsterRegulaer(d, jetzt))).minByOrNull { it.second }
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
