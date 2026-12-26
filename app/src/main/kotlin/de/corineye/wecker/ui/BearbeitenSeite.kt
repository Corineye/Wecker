package de.corineye.wecker.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.Klang
import de.corineye.wecker.klingeln.Toene
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val WeckerSaver = Saver<Wecker, String>(
    save = { Json.encodeToString(Wecker.serializer(), it) },
    restore = { Json.decodeFromString(Wecker.serializer(), it) },
)

private enum class Offen { NICHTS, UHR, SCHLUESSEL, TON, SCHLUMMERN, VERWERFEN, NEU_CODE, NEU_NFC }

@Composable
fun BearbeitenSeite(
    daten: Daten,
    id: Int,
    zurueck: () -> Unit,
    speichern: (Wecker, probe: Boolean) -> Unit,
    loeschen: (Wecker) -> Unit,
) {
    val anfang = rememberSaveable(id, stateSaver = WeckerSaver) {
        mutableStateOf(daten.wecker(id) ?: neuerWecker(daten))
    }.value
    var w by rememberSaveable(id, stateSaver = WeckerSaver) { mutableStateOf(anfang) }
    // Bei einem neuen Wecker ist die Uhrzeit immer die erste Frage.
    var offen by rememberSaveable(id) { mutableStateOf(if (id == 0) Offen.UHR else Offen.NICHTS) }
    val jetzt = maxOf(jetztMinute(), remember(w) { System.currentTimeMillis() })
    val schliessen = { if (w == anfang) zurueck() else offen = Offen.VERWERFEN }

    if (offen == Offen.NEU_CODE || offen == Offen.NEU_NFC) {
        SchluesselNeu(
            if (offen == Offen.NEU_CODE) SchluesselArt.CODE else SchluesselArt.NFC,
            daten,
            abbrechen = { offen = Offen.SCHLUESSEL },
            fertig = { s ->
                w = w.copy(schluesselId = s.id)
                offen = Offen.NICHTS
            },
        )
        return
    }
    BackHandler(enabled = w != anfang) { schliessen() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == 0) "Neuer Wecker" else "Wecker bearbeiten") },
                navigationIcon = { IconButton(onClick = schliessen) { Icon(Icons.Outlined.Close, "Schließen") } },
                actions = {
                    if (id != 0) {
                        IconButton(onClick = { loeschen(anfang) }) { Icon(Icons.Outlined.DeleteOutline, "Wecker löschen") }
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                SchmaleSpalte(Modifier.imePadding()) {
                    Row(
                        Modifier.padding(horizontal = 24.dp, vertical = 12.dp).navigationBarsRand(),
                        Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(
                            onClick = { speichern(w, true) },
                            Modifier.heightIn(min = 52.dp),
                        ) { Text("Testen") }
                        Button(
                            onClick = { speichern(w.copy(aktiv = true), false) },
                            Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text("Speichern") }
                    }
                }
            }
        },
    ) { rand ->
        Column(Modifier.fillMaxSize().padding(rand).verticalScroll(rememberScrollState())) {
            SchmaleSpalte {
                val zeit = uhrzeit(w.stunde, w.minute)
                Row(
                    Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp))
                        .clickable(onClickLabel = "Uhrzeit ändern") { offen = Offen.UHR }
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        zeit.text,
                        Modifier.alignByBaseline().semantics { contentDescription = zeit.gesprochen },
                        style = Ziffern.copy(fontSize = 96.sp, lineHeight = 100.sp),
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (zeit.zusatz != null) {
                        Text(zeit.zusatz, Modifier.alignByBaseline().padding(start = 8.dp), style = MaterialTheme.typography.headlineSmall)
                    }
                }
                Text(
                    "In " + Termin.dauerText(jetzt, Termin.naechster(w, jetzt)),
                    Modifier.padding(horizontal = 24.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                Wochentage(w.tage) { w = w.copy(tage = it, ueberspringenBis = 0) }
                Text(
                    wann(w.copy(aktiv = true), jetzt),
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (w.wiederholt) {
                    val sprung = w.ueberspringenBis > jetzt
                    val naechster = Termin.naechster(w.copy(ueberspringenBis = 0), jetzt)
                    SchalterZeile("${tagText(naechster, jetzt)} auslassen", sprung) {
                        w = w.copy(ueberspringenBis = if (it) naechster else 0)
                    }
                }

                Abschnitt("Ausschalten")
                val code = daten.schluessel(w.schluesselId)
                Zeile(
                    code?.name ?: "Einfach wischen",
                    text = if (code == null) "Tippen, um einen Strichcode, QR-Code oder NFC-Tag festzulegen" else code.typ,
                    icon = when (code?.art) {
                        SchluesselArt.CODE -> Icons.Outlined.QrCodeScanner
                        SchluesselArt.NFC -> Icons.Outlined.Nfc
                        null -> Icons.Outlined.Swipe
                    },
                    onClick = { offen = Offen.SCHLUESSEL },
                )
                Zeile(
                    "Schlummern",
                    text = schlummerText(w),
                    icon = Icons.Outlined.Snooze,
                    onClick = { offen = Offen.SCHLUMMERN },
                )

                Abschnitt("Beschriftung")
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        w.name,
                        { w = w.copy(name = it.take(60)) },
                        Modifier.fillMaxWidth(),
                        label = { Text("Name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    OutlinedTextField(
                        w.aufgabe,
                        { w = w.copy(aufgabe = it.take(300)) },
                        Modifier.fillMaxWidth(),
                        label = { Text("Aufgabe nach dem Aufstehen") },
                        minLines = 2,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }

                Abschnitt("Klang")
                Zeile("Ton", text = w.tonName, icon = Icons.Outlined.MusicNote, onClick = { offen = Offen.TON })
                if (w.ton != Toene.STILL) {
                    Row(Modifier.padding(ZeilenRand), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Outlined.VolumeUp, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Slider(
                            w.lautstaerke.toFloat(),
                            { w = w.copy(lautstaerke = (it / 10).roundToInt() * 10) },
                            Modifier.weight(1f).padding(horizontal = 16.dp).semantics { contentDescription = "Lautstärke" },
                            valueRange = 10f..100f,
                        )
                        Text("${w.lautstaerke} %", Modifier.widthIn(min = 48.dp))
                    }
                    SchalterZeile("Langsam lauter werden", w.ansteigend) { w = w.copy(ansteigend = it) }
                }
                SchalterZeile("Vibrieren", w.vibration || w.ton == Toene.STILL) { w = w.copy(vibration = it) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    when (offen) {
        Offen.UHR -> UhrDialog(
            w.stunde,
            w.minute,
            abbrechen = { offen = Offen.NICHTS },
            fertig = { h, m ->
                w = w.copy(stunde = h, minute = m, ueberspringenBis = 0)
                offen = Offen.NICHTS
            },
        )
        Offen.SCHLUESSEL -> SchluesselWahl(
            daten,
            w.schluesselId,
            schliessen = { offen = Offen.NICHTS },
            waehlen = {
                w = w.copy(schluesselId = it)
                offen = Offen.NICHTS
            },
            neu = { offen = if (it == SchluesselArt.CODE) Offen.NEU_CODE else Offen.NEU_NFC },
        )
        Offen.TON -> TonWahl(w, { offen = Offen.NICHTS }) { ton, name -> w = w.copy(ton = ton, tonName = name) }
        Offen.SCHLUMMERN -> SchlummerWahl(w, { offen = Offen.NICHTS }) { w = it }
        Offen.VERWERFEN -> AlertDialog(
            onDismissRequest = { offen = Offen.NICHTS },
            title = { Text("Änderungen verwerfen?") },
            confirmButton = { TextButton(onClick = zurueck) { Text("Verwerfen") } },
            dismissButton = { TextButton(onClick = { offen = Offen.NICHTS }) { Text("Weiter bearbeiten") } },
        )
        else -> Unit
    }
}

private fun neuerWecker(daten: Daten): Wecker {
    // Ton, Lautstärke, Code und Schlummern vom zuletzt angelegten Wecker übernehmen.
    val vorlage = daten.wecker.maxByOrNull { it.id } ?: Wecker(0)
    return vorlage.copy(
        id = 0, stunde = 7, minute = 0, tage = emptySet(), aktiv = true, name = "", aufgabe = "", ueberspringenBis = 0,
    )
}

private fun schlummerText(w: Wecker) = when {
    w.schlummerMinuten == 0 -> "Aus"
    w.schlummerAnzahl == 0 -> "${w.schlummerMinuten} Minuten, beliebig oft"
    w.schlummerAnzahl == 1 -> "${w.schlummerMinuten} Minuten, einmal"
    else -> "${w.schlummerMinuten} Minuten, höchstens ${w.schlummerAnzahl}-mal"
}

@Composable
private fun Wochentage(tage: Set<Int>, aendern: (Set<Int>) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 18.dp),
    Arrangement.SpaceBetween,
) {
    DayOfWeek.entries.forEach { tag ->
        val an = tag.value in tage
        val lang = tag.getDisplayName(TextStyle.FULL, Locale.GERMAN)
        // Die ganze Spalte ist antippbar, der Kreis passt sich schmalen Handys an.
        Box(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .toggleable(an, role = Role.Checkbox) { aendern(if (an) tage - tag.value else tage + tag.value) }
                .semantics { contentDescription = lang },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(42.dp).background(
                    if (an) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    CircleShape,
                ).clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    lang.take(2),
                    color = if (an) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun UhrDialog(stunde: Int, minute: Int, abbrechen: () -> Unit, fertig: (Int, Int) -> Unit) {
    val uhr = rememberTimePickerState(stunde, minute, DateFormat.is24HourFormat(LocalContext.current))
    val hoehe = LocalConfiguration.current.screenHeightDp
    var tippen by rememberSaveable { mutableStateOf(false) }
    // Quer gehalten passt das Zifferblatt nicht, dann gibt es nur die Eingabefelder.
    val platz = hoehe >= 560
    Dialog(onDismissRequest = abbrechen, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.padding(16.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.widthIn(max = if (platz) 360.dp else 560.dp).verticalScroll(rememberScrollState()).padding(if (platz) 24.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (platz) {
                    Text("Uhrzeit", Modifier.fillMaxWidth().padding(bottom = 20.dp), style = MaterialTheme.typography.labelLarge)
                    if (tippen) TimeInput(uhr) else TimePicker(uhr)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { tippen = !tippen }) { Text(if (tippen) "Zifferblatt" else "Tippen") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = abbrechen) { Text("Abbrechen") }
                        TextButton(onClick = { fertig(uhr.hour, uhr.minute) }) { Text("OK") }
                    }
                } else {
                    // Neben der Uhrzeit bleiben die Knöpfe auch über der Tastatur erreichbar.
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        TimeInput(uhr)
                        Column {
                            TextButton(onClick = { fertig(uhr.hour, uhr.minute) }) { Text("OK") }
                            TextButton(onClick = abbrechen) { Text("Abbrechen") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SchluesselWahl(
    daten: Daten,
    gewaehlt: String?,
    schliessen: () -> Unit,
    waehlen: (String?) -> Unit,
    neu: (SchluesselArt) -> Unit,
) = ModalBottomSheet(onDismissRequest = schliessen) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text("Womit ausschalten?", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        Auswahl("Einfach wischen", null, gewaehlt == null) { waehlen(null) }
        daten.schluessel.forEach { s -> Auswahl(s.name, s.typ, s.id == gewaehlt) { waehlen(s.id) } }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Zeile("Strichcode oder QR-Code scannen", icon = Icons.Outlined.QrCodeScanner, onClick = { neu(SchluesselArt.CODE) })
        if (nfcVorhanden()) {
            Zeile("NFC-Tag einlesen", icon = Icons.Outlined.Nfc, onClick = { neu(SchluesselArt.NFC) })
        }
    }
}

@Composable
private fun Auswahl(titel: String, text: String?, an: Boolean, waehlen: () -> Unit) = Zeile(
    titel,
    Modifier.selectable(an, role = Role.RadioButton, onClick = waehlen),
    text,
    rechts = { RadioButton(an, onClick = null) },
)

@Composable
private fun SchlummerWahl(w: Wecker, schliessen: () -> Unit, aendern: (Wecker) -> Unit) =
    ModalBottomSheet(onDismissRequest = schliessen, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Schlummern", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(20.dp))
            Text(if (w.schlummerMinuten == 0) "Aus" else "${w.schlummerMinuten} Minuten")
            Slider(
                w.schlummerMinuten.toFloat(),
                { aendern(w.copy(schlummerMinuten = it.roundToInt())) },
                Modifier.semantics { contentDescription = "Schlummerdauer in Minuten" },
                valueRange = 0f..20f,
            )
            if (w.schlummerMinuten > 0) {
                Spacer(Modifier.height(12.dp))
                val oft = w.schlummerAnzahl
                Text(if (oft == 0) "Beliebig oft" else if (oft == 1) "Höchstens einmal" else "Höchstens $oft-mal")
                Slider(
                    (if (oft == 0) 11 else oft).toFloat(),
                    { aendern(w.copy(schlummerAnzahl = it.roundToInt().let { n -> if (n > 10) 0 else n })) },
                    Modifier.semantics { contentDescription = "Wie oft schlummern" },
                    valueRange = 1f..11f,
                )
            }
        }
    }

@Composable
private fun TonWahl(w: Wecker, schliessen: () -> Unit, waehlen: (String, String) -> Unit) {
    val context = LocalContext.current
    val klang = remember { Klang(context) }
    DisposableEffect(Unit) { onDispose { klang.stop() } }
    val vomHandy = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
        if (r.resultCode == Activity.RESULT_OK && uri != null) {
            val name = runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
            waehlen(uri.toString(), name ?: "Ton vom Handy")
            schliessen()
        }
    }
    ModalBottomSheet(onDismissRequest = schliessen) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text("Ton", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
            Toene.eigene.forEach { t ->
                Auswahl(t.name, null, w.ton == t.kennung) {
                    waehlen(t.kennung, t.name)
                    klang.start(t.kennung, 0.6f)
                }
            }
            Auswahl("Nur vibrieren", null, w.ton == Toene.STILL) {
                klang.stop()
                waehlen(Toene.STILL, "Nur vibrieren")
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            val fremd = w.ton != Toene.STILL && !w.ton.startsWith("eigen:")
            Zeile(
                "Ton vom Handy",
                text = if (fremd) w.tonName else null,
                icon = Icons.Outlined.LibraryMusic,
                onClick = {
                    klang.stop()
                    vomHandy.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, if (fremd) w.ton.toUri() else null),
                    )
                },
            )
        }
    }
}
