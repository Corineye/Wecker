package de.corineye.wecker.daten

import kotlinx.serialization.Serializable

@Serializable
data class Wecker(
    val id: Int,
    val stunde: Int = 7,
    val minute: Int = 0,
    /** Wochentage nach ISO: 1 = Montag … 7 = Sonntag. Leer = klingelt nur einmal. */
    val tage: Set<Int> = emptySet(),
    val aktiv: Boolean = true,
    val name: String = "",
    /** Wird nach dem Ausschalten angezeigt. */
    val aufgabe: String = "",
    /** Womit der Wecker ausgeschaltet wird. `null` = einfach wischen. */
    val schluesselId: String? = null,
    /** `eigen:<name>`, `still` oder die Adresse eines Klingeltons vom Handy. */
    val ton: String = "eigen:glocken",
    val tonName: String = "Glocken",
    val lautstaerke: Int = 80,
    val ansteigend: Boolean = true,
    val vibration: Boolean = true,
    /** 0 = Schlummern aus. */
    val schlummerMinuten: Int = 5,
    /** Wie oft geschlummert werden darf. 0 = beliebig oft. */
    val schlummerAnzahl: Int = 3,
    /** Termine bis zu diesem Zeitpunkt (Millisekunden) werden ausgelassen. */
    val ueberspringenBis: Long = 0,
) {
    val wiederholt get() = tage.isNotEmpty()
    val minuteDesTages get() = stunde * 60 + minute
}

@Serializable
enum class SchluesselArt { CODE, NFC }

/** Ein Strichcode, QR-Code oder NFC-Tag. Vom Inhalt wird nur ein Prüfwert gespeichert. */
@Serializable
data class Schluessel(
    val id: String,
    val name: String,
    val art: SchluesselArt,
    val salz: String,
    val pruefwert: String,
    /** Lesbare Art des Codes, z. B. „ISBN“ oder „QR-Code“. */
    val typ: String,
)

@Serializable
data class Klingelnd(
    val weckerId: Int,
    val seit: Long,
    val geschlummert: Int = 0,
    val probe: Boolean = false,
)

@Serializable
data class Schlummernd(val weckerId: Int, val bis: Long, val geschlummert: Int, val probe: Boolean = false)

@Serializable
enum class Design { SYSTEM, HELL, DUNKEL }

@Serializable
data class Einstellungen(
    val design: Design = Design.SYSTEM,
    val handyFarben: Boolean = true,
)

@Serializable
enum class EreignisArt { KLINGELT, SCHLUMMERT, AUSGESCHALTET, VERPASST }

@Serializable
data class VerlaufEintrag(val zeit: Long, val art: EreignisArt, val wecker: String)

@Serializable
data class Daten(
    val wecker: List<Wecker> = emptyList(),
    val schluessel: List<Schluessel> = emptyList(),
    val einstellungen: Einstellungen = Einstellungen(),
    /** Der erste Eintrag klingelt gerade, weitere warten. */
    val klingelt: List<Klingelnd> = emptyList(),
    val schlummert: List<Schlummernd> = emptyList(),
    /** Bei Android angemeldete Termine (Wecker-ID → Zeitpunkt), um Verpasstes zu erkennen. */
    val geplant: Map<Int, Long> = emptyMap(),
    /** Wecker-Lautstärke des Handys vor dem Klingeln, damit sie danach zurückgestellt wird. */
    val alteLautstaerke: Int? = null,
    val verlauf: List<VerlaufEintrag> = emptyList(),
) {
    fun wecker(id: Int) = wecker.firstOrNull { it.id == id }
    fun schluessel(id: String?) = id?.let { s -> schluessel.firstOrNull { it.id == s } }
    fun naechsteId() = (wecker.maxOfOrNull { it.id } ?: 0) + 1

    fun mitWecker(id: Int, block: (Wecker) -> Wecker) =
        copy(wecker = wecker.map { if (it.id == id) block(it) else it })
}
