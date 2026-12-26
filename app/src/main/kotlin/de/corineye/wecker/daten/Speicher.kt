package de.corineye.wecker.daten

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Alles liegt in einer kleinen Datei im gerätegeschützten Speicher. Der ist schon vor dem ersten
 * Entsperren lesbar, damit Wecker auch nach einem nächtlichen Neustart klingeln.
 */
object Speicher {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }
    private val zustand = MutableStateFlow(Daten())
    private var datei: AtomicFile? = null

    val daten: StateFlow<Daten> = zustand.asStateFlow()
    val jetzt: Daten get() = zustand.value

    @Synchronized
    fun starten(context: Context) {
        if (datei != null) return
        val ordner = context.createDeviceProtectedStorageContext().filesDir
        val neu = AtomicFile(File(ordner, "wecker.json"))
        datei = neu
        zustand.value = laden(neu, ordner)
    }

    private fun laden(datei: AtomicFile, ordner: File): Daten {
        val text = try {
            datei.readFully().decodeToString()
        } catch (_: java.io.IOException) {
            return Daten()
        }
        return try {
            json.decodeFromString<Daten>(text)
        } catch (e: IllegalArgumentException) {
            Log.e("Wecker", "Gespeicherte Daten sind nicht lesbar", e)
            File(ordner, "wecker-defekt.json").writeText(text)
            Daten()
        }
    }

    /** Ändert die Daten und schreibt sie sofort weg. */
    @Synchronized
    fun aendern(block: (Daten) -> Daten): Daten {
        val vorher = zustand.value
        val neu = block(vorher)
        if (neu == vorher) return neu
        zustand.value = neu
        val ziel = datei ?: return neu
        val strom = ziel.startWrite()
        try {
            strom.write(json.encodeToString(Daten.serializer(), neu).encodeToByteArray())
            ziel.finishWrite(strom)
        } catch (e: java.io.IOException) {
            Log.e("Wecker", "Speichern fehlgeschlagen", e)
            ziel.failWrite(strom)
        }
        return neu
    }
}
