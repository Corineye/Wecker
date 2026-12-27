package de.corineye.wecker.system

import android.content.Context
import android.net.Uri
import android.os.UserManager
import android.util.Log
import de.corineye.wecker.daten.SchichtArt
import de.corineye.wecker.daten.Schichtplan
import de.corineye.wecker.daten.Speicher
import java.time.LocalDate
import java.time.LocalTime
import kotlin.concurrent.thread
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Holt den Schichtplan aus Corins Kalender-App, direkt auf dem Handy und ohne Internet. Der Wecker
 * behält eine Kopie. Fehlt die Kalender-App oder antwortet sie nicht, gilt der letzte Stand weiter.
 */
object Schichten {
    const val GEAENDERT = "de.corin.kalender.SCHICHTEN_GEAENDERT"
    private val ADRESSE by lazy { Uri.parse("content://de.corin.kalender.schichten") }
    private val json = Json { ignoreUnknownKeys = true }

    fun kalenderDa(context: Context) = context.packageManager.resolveContentProvider(ADRESSE.authority!!, 0) != null

    /** Holt im Hintergrund und plant neu, wenn sich etwas geändert hat. */
    fun holenDanach(context: Context, danach: () -> Unit = {}) {
        val app = context.applicationContext
        thread(name = "schichten") {
            try {
                if (holen(app)) Planer.allesPlanen(app)
            } finally {
                danach()
            }
        }
    }

    private fun holen(context: Context): Boolean {
        // Vor dem ersten Entsperren ist der Plan der Kalender-App noch verschlüsselt.
        if (!context.getSystemService(UserManager::class.java).isUserUnlocked || !kalenderDa(context)) return false
        val plan = try {
            // Ausdrücklich „unstable“: Bei einer festen Verbindung beendet Android den Wecker mit,
            // wenn die Kalender-App gerade abstürzt oder aktualisiert wird, sogar während er klingelt.
            context.contentResolver.acquireUnstableContentProviderClient(ADRESSE)?.use { it.call("lesen", null, null) }
                ?.getString("plan")?.let(::lesen)
        } catch (e: Exception) {
            Log.w("Wecker", "Schichtplan nicht lesbar", e)
            null
        } ?: return false
        val vorher = Speicher.jetzt.schichtplan
        Speicher.aendern { it.copy(schichtplan = plan.copy(geholt = System.currentTimeMillis())) }
        return plan.copy(geholt = 0) != vorher.copy(geholt = 0)
    }

    @Serializable
    private data class Art(val id: String, val name: String, val von: String? = null, val bis: String? = null, val farbe: String = "")

    @Serializable
    private data class Paket(val person: String = "", val arten: List<Art> = emptyList(), val tage: Map<String, String> = emptyMap())

    /** `null`, wenn die Antwort keinen brauchbaren Plan enthält. Dann bleibt der alte Plan gültig. */
    fun lesen(text: String): Schichtplan? {
        val p = json.decodeFromString<Paket>(text)
        if (p.arten.isEmpty()) return null
        return Schichtplan(
            person = p.person,
            arten = p.arten.map { SchichtArt(it.id, it.name, it.von?.let(::minute), it.bis?.let(::minute), it.farbe) },
            tage = p.tage.filterKeys { tag -> runCatching { LocalDate.parse(tag) }.isSuccess },
        )
    }

    private fun minute(zeit: String) = runCatching { LocalTime.parse(zeit).toSecondOfDay() / 60 }.getOrNull()
}
