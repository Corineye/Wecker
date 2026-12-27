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
    /** Kategorie, die alle ihre Wecker zusammen ein- und ausschaltet. */
    val gruppeId: String? = null,
    /** Klingelt an Tagen mit dieser Schichtart statt an festen Wochentagen. */
    val schichtId: String? = null,
    /** Zusätzliche Aufgabe vor dem Ausschalten. */
    val huerde: Huerde = Huerde.KEINE,
    /** Schwierigkeit der Aufgabe von 1 bis 3. */
    val stufe: Int = 2,
    /** So viele Minuten nach dem Ausschalten fragt die App, ob du wach bist. 0 = gar nicht. */
    val wachNach: Int = 0,
) {
    val wiederholt get() = tage.isNotEmpty() || schichtId != null
    val minuteDesTages get() = stunde * 60 + minute
}

@Serializable
enum class Huerde { KEINE, RECHNEN, MERKEN, ABTIPPEN, SCHUETTELN, GEHEN, WAAGE, LICHT }

@Serializable
enum class Symbol { ARBEIT, SCHICHT, WOCHENENDE, SPORT, MEDIZIN, FAMILIE, LERNEN, URLAUB, STERN }

@Serializable
data class Gruppe(val id: String, val name: String, val symbol: Symbol = Symbol.STERN, val an: Boolean = true)

/** Uhrzeiten als Minute des Tages. Ohne Uhrzeit ist es z. B. Urlaub. */
@Serializable
data class SchichtArt(val id: String, val name: String, val von: Int? = null, val bis: Int? = null, val farbe: String = "")

/** Kopie des Schichtplans aus der Kalender-App, damit der Wecker auch ohne sie auskommt. */
@Serializable
data class Schichtplan(
    val person: String = "",
    val geholt: Long = 0,
    val arten: List<SchichtArt> = emptyList(),
    /** Datum (2027-01-31) → ID der Schichtart. Tage ohne Eintrag sind frei. */
    val tage: Map<String, String> = emptyMap(),
) {
    fun art(id: String?) = arten.firstOrNull { it.id == id }
}

/** Nachfrage nach dem Ausschalten. Ohne Antwort bis [bis] klingelt es wieder. */
@Serializable
data class WachFrage(val weckerId: Int, val fragtUm: Long, val bis: Long? = null)

/** Ein über das Widget ausgelassener Termin, damit sich das zurücknehmen lässt. */
@Serializable
data class Ausgelassen(val weckerId: Int, val zeit: Long)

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
    /** Klingelt, weil auf die Frage „Bist du wach?“ niemand geantwortet hat. */
    val nachfrage: Boolean = false,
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
enum class EreignisArt { KLINGELT, SCHLUMMERT, AUSGESCHALTET, VERPASST, WACH, KEINE_ANTWORT }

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
    val gruppen: List<Gruppe> = emptyList(),
    val schichtplan: Schichtplan = Schichtplan(),
    val wachFragen: List<WachFrage> = emptyList(),
    val ausgelassen: Ausgelassen? = null,
) {
    fun wecker(id: Int) = wecker.firstOrNull { it.id == id }
    fun schluessel(id: String?) = id?.let { s -> schluessel.firstOrNull { it.id == s } }
    fun gruppe(id: String?) = id?.let { g -> gruppen.firstOrNull { it.id == g } }

    /** Klingelt nur, wenn der Wecker und seine Kategorie eingeschaltet sind. */
    fun istAn(w: Wecker) = w.aktiv && gruppe(w.gruppeId)?.an != false

    fun naechsteId() = (wecker.maxOfOrNull { it.id } ?: 0) + 1

    fun mitWecker(id: Int, block: (Wecker) -> Wecker) =
        copy(wecker = wecker.map { if (it.id == id) block(it) else it })

    /**
     * Schaltet einen Wecker so, wie es auf dem Bildschirm aussieht: Ist seine Kategorie aus, geht sie an,
     * aber nur mit diesem einen Wecker.
     */
    fun geschaltet(id: Int, an: Boolean): Daten {
        val w = wecker(id) ?: return this
        val gruppe = gruppe(w.gruppeId)
        val einzeln = an && gruppe?.an == false
        return copy(
            wecker = wecker.map {
                when {
                    it.id == id -> it.copy(aktiv = an, ueberspringenBis = 0)
                    einzeln && it.gruppeId == gruppe.id -> it.copy(aktiv = false)
                    else -> it
                }
            },
            gruppen = if (einzeln) gruppen.map { if (it.id == gruppe.id) it.copy(an = true) else it } else gruppen,
        )
    }

    /** Beim Einschalten gilt wieder, was vorher an war. War alles aus, gehen alle Wecker an. */
    fun gruppeGeschaltet(id: String, an: Boolean): Daten {
        val alleAus = wecker.none { it.gruppeId == id && it.aktiv }
        return copy(
            gruppen = gruppen.map { if (it.id == id) it.copy(an = an) else it },
            wecker = if (an && alleAus) wecker.map { if (it.gruppeId == id) it.copy(aktiv = true) else it } else wecker,
        )
    }

    fun gruppeAn(id: String) = wecker.any { it.gruppeId == id && istAn(it) }

    fun ohneLeereGruppen() = copy(gruppen = gruppen.filter { g -> wecker.any { it.gruppeId == g.id } })
}
