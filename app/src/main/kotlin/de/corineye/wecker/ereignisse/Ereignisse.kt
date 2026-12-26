package de.corineye.wecker.ereignisse

import de.corineye.wecker.daten.EreignisArt
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.VerlaufEintrag
import de.corineye.wecker.daten.Wecker
import java.util.concurrent.CopyOnWriteArrayList

/** Bewusst klein: Uhrzeiten, Aufgaben und Codes gehören nicht in ein Ereignis. */
data class Ereignis(val art: EreignisArt, val weckerId: Int, val name: String, val zeit: Long)

/** Anschluss für alles, was auf den Wecker reagieren soll. Darf nie blockieren. */
fun interface EreignisEmpfaenger {
    fun empfangen(e: Ereignis)
}

object Ereignisse {
    private val empfaenger = CopyOnWriteArrayList<EreignisEmpfaenger>()

    fun anmelden(e: EreignisEmpfaenger) {
        empfaenger.addIfAbsent(e)
    }

    fun melden(art: EreignisArt, w: Wecker) {
        val e = Ereignis(art, w.id, w.name, System.currentTimeMillis())
        // Ein Fehler in einem Empfänger darf den Wecker nicht aufhalten.
        empfaenger.forEach { runCatching { it.empfangen(e) } }
    }
}

object VerlaufEmpfaenger : EreignisEmpfaenger {
    private const val HOECHSTENS = 100

    override fun empfangen(e: Ereignis) {
        Speicher.aendern {
            it.copy(verlauf = (listOf(VerlaufEintrag(e.zeit, e.art, e.name)) + it.verlauf).take(HOECHSTENS))
        }
    }
}
