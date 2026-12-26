package de.corineye.wecker.klingeln

import android.content.Context
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.EreignisArt
import de.corineye.wecker.daten.Klingelnd
import de.corineye.wecker.daten.Schlummernd
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.ereignisse.Ereignisse
import de.corineye.wecker.system.Meldungen
import de.corineye.wecker.system.Planer

/** Alle Übergänge zwischen „gestellt“, „klingelt“, „schlummert“ und „aus“. */
object Ablauf {
    fun faellig(context: Context, id: Int, ausSchlummer: Boolean) {
        val vorher = Speicher.jetzt
        val w = vorher.wecker(id)
        val pause = vorher.schlummert.firstOrNull { it.weckerId == id }
        val gueltig = w != null && if (ausSchlummer) pause != null else w.aktiv
        if (!gueltig) return
        Speicher.aendern { d -> d.jetztKlingelnd(id, ausSchlummer, System.currentTimeMillis()) }
        KlingelDienst.starten(context)
        Planer.schlummerAbmelden(context, id)
        Ereignisse.melden(EreignisArt.KLINGELT, w)
        Planer.allesPlanen(context)
    }

    fun probe(context: Context, id: Int) {
        Speicher.aendern { d ->
            d.copy(klingelt = d.klingelt.filter { it.weckerId != id } +
                Klingelnd(id, System.currentTimeMillis(), probe = true))
        }
        KlingelDienst.starten(context)
    }

    fun darfSchlummern(d: Daten, k: Klingelnd): Boolean {
        val w = d.wecker(k.weckerId) ?: return false
        return w.schlummerMinuten > 0 && (w.schlummerAnzahl == 0 || k.geschlummert < w.schlummerAnzahl)
    }

    fun schlummern(context: Context, id: Int) {
        val d = Speicher.jetzt
        val k = d.klingelt.firstOrNull { it.weckerId == id } ?: return
        val w = d.wecker(id) ?: return
        if (!darfSchlummern(d, k)) return
        val bis = System.currentTimeMillis() + w.schlummerMinuten * 60_000L
        Speicher.aendern {
            it.copy(
                klingelt = it.klingelt - k,
                schlummert = it.schlummert.filter { s -> s.weckerId != id } +
                    Schlummernd(id, bis, k.geschlummert + 1, k.probe),
            )
        }
        if (!k.probe) Ereignisse.melden(EreignisArt.SCHLUMMERT, w)
        Planer.allesPlanen(context)
    }

    /** Beendet Klingeln und Schlummern. Ob das erlaubt ist, prüft vorher die Oberfläche. */
    fun ausschalten(context: Context, id: Int) = beenden(context, id, EreignisArt.AUSGESCHALTET)

    /** Nach einer Stunde ohne Reaktion ist vermutlich niemand da. */
    fun aufgeben(context: Context, id: Int) {
        val d = Speicher.jetzt
        val k = d.klingelt.firstOrNull { it.weckerId == id } ?: return
        beenden(context, id, EreignisArt.VERPASST)
        if (!k.probe) d.wecker(id)?.let { Meldungen.verpasst(context, it, k.seit) }
    }

    /** Hat es beim Ausschalten des Handys geklingelt, klingelt es danach weiter. */
    fun nachNeustart(context: Context) {
        val offen = Speicher.jetzt.klingelt.filter { !it.probe }
        if (KlingelDienst.laeuft) return
        val jetzt = System.currentTimeMillis()
        Speicher.aendern { d ->
            d.copy(
                klingelt = emptyList(),
                schlummert = d.schlummert.filter { s -> !s.probe && offen.none { it.weckerId == s.weckerId } } +
                    offen.filter { jetzt - it.seit < KlingelDienst.HOECHSTDAUER_MS }
                        .map { Schlummernd(it.weckerId, jetzt + 2000, it.geschlummert) },
            )
        }
    }

    private fun beenden(context: Context, id: Int, art: EreignisArt) {
        val d = Speicher.jetzt
        val probe = d.klingelt.firstOrNull { it.weckerId == id }?.probe
            ?: d.schlummert.firstOrNull { it.weckerId == id }?.probe
            ?: return
        Speicher.aendern {
            it.copy(
                klingelt = it.klingelt.filter { k -> k.weckerId != id },
                schlummert = it.schlummert.filter { s -> s.weckerId != id },
            )
        }
        Planer.schlummerAbmelden(context, id)
        if (!probe) d.wecker(id)?.let { Ereignisse.melden(art, it) }
        Planer.allesPlanen(context)
    }
}

/** Neuer Zustand, sobald Wecker [id] losgeht. */
internal fun Daten.jetztKlingelnd(id: Int, ausSchlummer: Boolean, jetzt: Long): Daten {
    val pause = schlummert.firstOrNull { it.weckerId == id }
    val neu = Klingelnd(id, jetzt, if (ausSchlummer) pause?.geschlummert ?: 0 else 0, ausSchlummer && pause?.probe == true)
    return copy(
        klingelt = klingelt.filter { it.weckerId != id } + neu,
        schlummert = schlummert.filter { it.weckerId != id },
        geplant = if (ausSchlummer) geplant else geplant - id,
        // Ein einmaliger Wecker hat mit dem Klingeln seine Aufgabe erfüllt.
        wecker = if (ausSchlummer) wecker else wecker.map { if (it.id == id && !it.wiederholt) it.copy(aktiv = false) else it },
    )
}
