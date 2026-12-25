package de.corineye.wecker.schluessel

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.schluessel.Pruefwert.hex

sealed interface NfcErgebnis {
    data class Tag(val gelesen: Gelesen) : NfcErgebnis

    /** Handys und manche Karten melden sich jedes Mal mit einer anderen Nummer. */
    data object WechselndeNummer : NfcErgebnis
}

object Nfc {
    fun auswerten(tag: Tag): NfcErgebnis = auswerten(tag.id ?: ByteArray(0))

    fun auswerten(id: ByteArray): NfcErgebnis =
        if (id.isEmpty() || (id.size == 4 && id[0] == 0x08.toByte())) {
            NfcErgebnis.WechselndeNummer
        } else {
            NfcErgebnis.Tag(Gelesen(SchluesselArt.NFC, id.hex(), "NFC-Tag"))
        }

    fun vorhanden(a: Activity) = NfcAdapter.getDefaultAdapter(a) != null
    fun eingeschaltet(a: Activity) = NfcAdapter.getDefaultAdapter(a)?.isEnabled == true
}

/** Liest NFC-Tags, solange diese Stelle der Oberfläche sichtbar ist. */
@Composable
fun NfcLesen(ergebnis: (NfcErgebnis) -> Unit) {
    val activity = LocalActivity.current ?: return
    val besitzer = LocalLifecycleOwner.current
    val aktuell by rememberUpdatedState(ergebnis)
    DisposableEffect(activity, besitzer) {
        val adapter = NfcAdapter.getDefaultAdapter(activity)
        val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        val beobachter = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> adapter?.enableReaderMode(
                    activity,
                    { tag -> activity.runOnUiThread { aktuell(Nfc.auswerten(tag)) } },
                    flags,
                    null,
                )
                Lifecycle.Event.ON_PAUSE -> adapter?.disableReaderMode(activity)
                else -> Unit
            }
        }
        // addObserver holt ON_RESUME sofort nach, wenn die Activity schon sichtbar ist.
        besitzer.lifecycle.addObserver(beobachter)
        onDispose {
            besitzer.lifecycle.removeObserver(beobachter)
            if (!activity.isDestroyed) adapter?.disableReaderMode(activity)
        }
    }
}
