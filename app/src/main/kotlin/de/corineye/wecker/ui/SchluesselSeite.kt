package de.corineye.wecker.ui

import android.nfc.NfcAdapter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Schluessel
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.klingeln.NfcBild
import de.corineye.wecker.schluessel.Gelesen
import de.corineye.wecker.schluessel.NfcErgebnis
import de.corineye.wecker.schluessel.NfcLesen
import de.corineye.wecker.schluessel.Pruefwert
import de.corineye.wecker.system.Behebung
import de.corineye.wecker.system.Bereitschaft

@Composable
fun nfcVorhanden(): Boolean {
    val context = LocalContext.current
    return remember { NfcAdapter.getDefaultAdapter(context) != null }
}

/** Alle Codes und Tags. */
@Composable
fun SchluesselListe(daten: Daten, rand: PaddingValues, neu: (SchluesselArt) -> Unit) {
    var weg by remember { mutableStateOf<Schluessel?>(null) }
    // Solange etwas schlummert, darf sein Code nicht verschwinden.
    val gesperrt = (daten.schlummert.map { it.weckerId } + daten.wachFragen.map { it.weckerId }).mapNotNull { daten.wecker(it)?.schluesselId }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(rand)) {
        SchmaleSpalte {
            Ueberschrift("Codes")
            if (daten.schluessel.isNotEmpty()) {
                Karte {
                    daten.schluessel.forEachIndexed { i, s ->
                        if (i > 0) Trenner()
                        val anzahl = daten.wecker.count { it.schluesselId == s.id }
                        Zeile(
                            s.name,
                            text = s.typ + when (anzahl) {
                                0 -> ", nicht benutzt"
                                1 -> ", bei einem Wecker"
                                else -> ", bei $anzahl Weckern"
                            },
                            icon = if (s.art == SchluesselArt.NFC) Icons.Outlined.Nfc else Icons.Outlined.QrCodeScanner,
                            rechts = {
                                IconButton(onClick = { weg = s }, enabled = s.id !in gesperrt) {
                                    Icon(Icons.Outlined.DeleteOutline, "${s.name} löschen")
                                }
                            },
                        )
                    }
                }
                Abschnitt("Hinzufügen")
            }
            Karte {
                Zeile("Strichcode oder QR-Code scannen", icon = Icons.Outlined.QrCodeScanner, onClick = { neu(SchluesselArt.CODE) })
                if (nfcVorhanden()) {
                    Trenner()
                    Zeile("NFC-Tag einlesen", icon = Icons.Outlined.Nfc, onClick = { neu(SchluesselArt.NFC) })
                }
            }
            Text(
                "Gespeichert wird nur ein Prüfwert. Was in deinem Code steht, lässt sich daraus nicht zurücklesen.",
                Modifier.padding(horizontal = 28.dp, vertical = 14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    weg?.let { s ->
        val betroffen = daten.wecker.count { it.schluesselId == s.id }
        AlertDialog(
            onDismissRequest = { weg = null },
            title = { Text("„${s.name}“ löschen?") },
            text = if (betroffen > 0) {
                { Text(if (betroffen == 1) "Ein Wecker lässt sich dann einfach per Wischen ausschalten." else "$betroffen Wecker lassen sich dann einfach per Wischen ausschalten.") }
            } else {
                null
            },
            confirmButton = {
                TextButton(onClick = {
                    Speicher.aendern { d ->
                        d.copy(
                            schluessel = d.schluessel - s,
                            wecker = d.wecker.map { if (it.schluesselId == s.id) it.copy(schluesselId = null) else it },
                        )
                    }
                    weg = null
                }) { Text("Löschen") }
            },
            dismissButton = { TextButton(onClick = { weg = null }) { Text("Abbrechen") } },
        )
    }
}

/** Einmal scannen, benennen, fertig. */
@Composable
fun SchluesselNeu(art: SchluesselArt, daten: Daten, abbrechen: () -> Unit, fertig: (Schluessel) -> Unit) {
    var gelesen by remember { mutableStateOf<Gelesen?>(null) }
    var hinweis by remember { mutableStateOf<String?>(null) }
    BackHandler { if (gelesen != null) gelesen = null else abbrechen() }

    GlasSeite(
        oben = { GlasKnopf(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück", { if (gelesen != null) gelesen = null else abbrechen() }) },
    ) { rand ->
        Column(Modifier.fillMaxSize().padding(rand)) {
            val g = gelesen
            when {
                g != null -> Benennen(g, daten, fertig)
                art == SchluesselArt.CODE -> {
                    Text(
                        "Halte den Code in den Rahmen. Nimm etwas, das morgens nicht am Bett liegt.",
                        Modifier.padding(horizontal = 28.dp).padding(bottom = 16.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    KameraScan(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp).clip(KartenForm)) { gelesen = it }
                }
                else -> NfcEinlesen(hinweis, Modifier.weight(1f)) {
                    when (it) {
                        is NfcErgebnis.Tag -> gelesen = it.gelesen
                        NfcErgebnis.WechselndeNummer ->
                            hinweis = "Dieser Tag meldet sich jedes Mal mit einer anderen Nummer und eignet sich nicht. Nimm am besten einen NFC-Aufkleber."
                    }
                }
            }
        }
    }
}

@Composable
private fun NfcEinlesen(hinweis: String?, modifier: Modifier, gelesen: (NfcErgebnis) -> Unit) {
    val context = LocalContext.current
    fun an() = NfcAdapter.getDefaultAdapter(context)?.isEnabled == true
    var bereit by remember { mutableStateOf(an()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { bereit = an() }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(32.dp),
        Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        NfcBild()
        if (bereit) {
            NfcLesen(gelesen)
            Text(
                hinweis ?: "Halte die Rückseite des Handys an den Tag.",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = if (hinweis != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        } else {
            Text("NFC ist ausgeschaltet.", style = MaterialTheme.typography.titleMedium)
            Button(onClick = { Bereitschaft.einstellungenOeffnen(context, Behebung.NFC) }) { Text("NFC einschalten") }
        }
    }
}

@Composable
private fun Benennen(g: Gelesen, daten: Daten, fertig: (Schluessel) -> Unit) {
    val bekannt = remember(g) { daten.schluessel.firstOrNull { Pruefwert.passt(it, g) } }
    var name by rememberSaveable { mutableStateOf(bekannt?.name ?: "") }
    val fokus = remember { FocusRequester() }
    val vorschlag = when (g.typ) {
        "ISBN" -> "Buch"
        "NFC-Tag" -> "NFC-Tag"
        else -> g.typ
    }
    val speichern = {
        val s = bekannt?.copy(name = name.trim().ifBlank { bekannt.name })
            ?: Pruefwert.anlegen(name.trim().ifBlank { vorschlag }, g)
        Speicher.aendern { d ->
            d.copy(schluessel = if (bekannt != null) d.schluessel.map { if (it.id == s.id) s else it } else d.schluessel + s)
        }
        fertig(s)
    }
    LaunchedEffect(Unit) { fokus.requestFocus() }
    Box(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        SchmaleSpalte {
            Column(Modifier.padding(24.dp), Arrangement.spacedBy(20.dp)) {
                Text("${g.typ} erkannt", style = MaterialTheme.typography.headlineSmall)
                if (bekannt != null) Text("Den kennst du schon als „${bekannt.name}“.")
                OutlinedTextField(
                    name,
                    { name = it.take(40) },
                    Modifier.fillMaxWidth().focusRequester(fokus),
                    label = { Text("Was ist es und wo?") },
                    placeholder = { Text("Zahnpasta im Bad") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { speichern() }),
                )
                Row {
                    Button(onClick = speichern, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Übernehmen") }
                }
            }
        }
    }
}
