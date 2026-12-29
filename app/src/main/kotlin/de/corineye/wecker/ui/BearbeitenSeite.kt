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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimeInput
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Huerde
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.Klang
import de.corineye.wecker.klingeln.Toene
import de.corineye.wecker.klingeln.beschreibung
import de.corineye.wecker.klingeln.bild
import de.corineye.wecker.klingeln.titel
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json

private val WeckerSaver = Saver<Wecker, String>(
    save = { Json.encodeToString(Wecker.serializer(), it) },
    restore = { Json.decodeFromString(Wecker.serializer(), it) },
)

private enum class Offen { NICHTS, UHR, SCHLUESSEL, TON, SCHLUMMERN, VERWERFEN, HUERDE, WACH, GRUPPE, SCHICHT, NEU_CODE, NEU_NFC }

@Composable
fun BearbeitenSeite(
    daten: Daten,
    id: Int,
    schicht: String?,
    zurueck: () -> Unit,
    speichern: (Wecker, probe: Boolean) -> Unit,
    loeschen: (Wecker) -> Unit,
) {
    val anfang = rememberSaveable(id, stateSaver = WeckerSaver) {
        mutableStateOf(daten.wecker(id) ?: neuerWecker(daten, schicht))
    }.value
    var w by rememberSaveable(id, stateSaver = WeckerSaver) { mutableStateOf(anfang) }
    var offen by rememberSaveable(id) { mutableStateOf(Offen.NICHTS) }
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

    GlasSeite(
        oben = {
            GlasKnopf(Icons.Outlined.Close, "Schließen", schliessen)
            if (id != 0) GlasKnopf(Icons.Outlined.DeleteOutline, "Wecker löschen", { loeschen(anfang) })
        },
        unten = {
            Row(Modifier.widthIn(max = 460.dp).fillMaxWidth().glas(32.dp).padding(6.dp), Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { speichern(w, true) },
                    Modifier.weight(0.7f).heightIn(min = 52.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                ) { Text("Testen", style = MaterialTheme.typography.titleMedium, maxLines = 1) }
                Button(
                    onClick = { speichern(w.copy(aktiv = true), false) },
                    Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Speichern", style = MaterialTheme.typography.titleMedium, maxLines = 1) }
            }
        },
        untenHoehe = 104.dp,
        // Das Zeitrad steht in der Mitte zwischen den Knöpfen und darf neben ihnen beginnen.
        obenHoehe = 12.dp,
    ) { rand ->
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(rand)) {
            SchmaleSpalte {
                Zeitrad(
                    w.stunde,
                    w.minute,
                    DateFormat.is24HourFormat(LocalContext.current),
                    aendern = { h, m -> w = w.copy(stunde = h, minute = m, ueberspringenBis = 0) },
                    tippen = { offen = Offen.UHR },
                )
                Text(
                    Termin.naechster(w, jetzt, daten.schichtplan)?.let { "Klingelt in " + Termin.dauerText(jetzt, it) }
                        ?: "Klingelt, sobald die Schicht im Plan steht",
                    Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 18.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Karte {
                    Text(
                        wann(w, jetzt, daten.schichtplan, an = true),
                        Modifier.padding(horizontal = 22.dp).padding(top = 10.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (w.schichtId == null) {
                        Wochentage(w.tage) { w = w.copy(tage = it, ueberspringenBis = 0) }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (w.schichtId != null || daten.schichtplan.arten.isNotEmpty()) {
                        if (w.schichtId == null) Trenner()
                        Zeile(
                            "Nach Schichtplan",
                            text = w.schichtId?.let { daten.schichtplan.art(it)?.let(::schichtText) ?: "Schichtart gibt es nicht mehr" } ?: "Aus",
                            icon = Icons.Outlined.EventRepeat,
                            onClick = { offen = Offen.SCHICHT },
                        )
                    }
                    val naechster = Termin.naechster(w.copy(ueberspringenBis = 0), jetzt, daten.schichtplan)
                    if (w.wiederholt && naechster != null) {
                        Trenner()
                        val sprung = w.ueberspringenBis > jetzt
                        SchalterZeile("${tagText(naechster, jetzt)} auslassen", sprung) {
                            w = w.copy(ueberspringenBis = if (it) naechster else 0)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Karte {
                    val code = daten.schluessel(w.schluesselId)
                    Zeile(
                        "Ausschalten",
                        text = if (code == null) "Einfach wischen" else "${code.name} (${code.typ})",
                        icon = when (code?.art) {
                            SchluesselArt.CODE -> Icons.Outlined.QrCodeScanner
                            SchluesselArt.NFC -> Icons.Outlined.Nfc
                            null -> Icons.Outlined.Swipe
                        },
                        onClick = { offen = Offen.SCHLUESSEL },
                    )
                    Trenner()
                    Zeile(
                        "Aufgabe zum Ausschalten",
                        text = if (w.huerde == Huerde.KEINE) "Keine" else "${w.huerde.titel}: ${w.huerde.beschreibung(w.stufe)}",
                        icon = if (w.huerde == Huerde.KEINE) Icons.Outlined.Extension else w.huerde.bild,
                        onClick = { offen = Offen.HUERDE },
                    )
                    Trenner()
                    Zeile(
                        "Nachfragen, ob du wach bist",
                        text = wachText(w.wachNach),
                        icon = Icons.Outlined.Visibility,
                        onClick = { offen = Offen.WACH },
                    )
                    if (Ablauf.frei(w)) {
                        Trenner()
                        Zeile("Schlummern", text = schlummerText(w), icon = Icons.Outlined.Snooze, onClick = { offen = Offen.SCHLUMMERN })
                    }
                }

                Spacer(Modifier.height(14.dp))
                Karte {
                    Eingabe("Name", w.name, einzeilig = true) { w = w.copy(name = it.take(60)) }
                    Trenner()
                    val gruppe = daten.gruppe(w.gruppeId)
                    Zeile(
                        "Kategorie",
                        text = gruppe?.name ?: "Keine",
                        icon = gruppe?.symbol?.bild ?: Icons.Outlined.FolderOpen,
                        onClick = { offen = Offen.GRUPPE },
                    )
                    Trenner()
                    Eingabe("Notiz für nach dem Aufstehen", w.aufgabe, einzeilig = false) { w = w.copy(aufgabe = it.take(300)) }
                }

                Spacer(Modifier.height(14.dp))
                Karte {
                    Zeile("Ton", text = w.tonName, icon = Icons.Outlined.MusicNote, onClick = { offen = Offen.TON })
                    if (w.ton != Toene.STILL) {
                        Trenner()
                        Row(Modifier.padding(ZeilenRand), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Regler(
                                w.lautstaerke.toFloat(),
                                { w = w.copy(lautstaerke = (it / 10).roundToInt() * 10) },
                                10f..100f,
                                Modifier.weight(1f).padding(horizontal = 16.dp).semantics { contentDescription = "Lautstärke" },
                            )
                            Text("${w.lautstaerke} %", Modifier.widthIn(min = 48.dp))
                        }
                        Trenner()
                        SchalterZeile("Langsam lauter werden", w.ansteigend) { w = w.copy(ansteigend = it) }
                    }
                    Trenner()
                    SchalterZeile("Vibrieren", w.vibration || w.ton == Toene.STILL) { w = w.copy(vibration = it) }
                }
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
        Offen.HUERDE -> HuerdeWahl(w, { offen = Offen.NICHTS }) { w = it }
        Offen.WACH -> WachWahl(w.wachNach, { offen = Offen.NICHTS }) {
            w = w.copy(wachNach = it)
            offen = Offen.NICHTS
        }
        Offen.GRUPPE -> GruppenWahl(daten, w.gruppeId, { offen = Offen.NICHTS }) {
            w = w.copy(gruppeId = it)
            offen = Offen.NICHTS
        }
        Offen.SCHICHT -> SchichtWahl(daten.schichtplan, w.schichtId, { offen = Offen.NICHTS }) {
            w = w.copy(schichtId = it, tage = emptySet(), ueberspringenBis = 0)
            offen = Offen.NICHTS
        }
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

private fun neuerWecker(daten: Daten, schicht: String?): Wecker {
    // Ton, Lautstärke, Code und Schlummern vom zuletzt angelegten Wecker übernehmen.
    val vorlage = daten.wecker.maxByOrNull { it.id } ?: Wecker(0)
    val art = daten.schichtplan.art(schicht)
    // Vorschlag: anderthalb Stunden vor Schichtbeginn, über Mitternacht hinweg dann am Vorabend.
    val zeit = art?.von?.let { Math.floorMod(it - 90, 24 * 60) } ?: (7 * 60)
    return vorlage.copy(
        id = 0, stunde = zeit / 60, minute = zeit % 60, tage = emptySet(), aktiv = true, name = art?.name.orEmpty().take(60),
        aufgabe = "", ueberspringenBis = 0, gruppeId = null, schichtId = art?.id,
    )
}

private fun schlummerText(w: Wecker) = when {
    w.schlummerMinuten == 0 -> "Aus"
    w.schlummerAnzahl == 0 -> "${w.schlummerMinuten} Minuten, beliebig oft"
    w.schlummerAnzahl == 1 -> "${w.schlummerMinuten} Minuten, einmal"
    else -> "${w.schlummerMinuten} Minuten, höchstens ${w.schlummerAnzahl}-mal"
}

/** Textfeld ohne Rahmen, die Karte gibt ihm die Form. */
@Composable
private fun Eingabe(name: String, text: String, einzeilig: Boolean, aendern: (String) -> Unit) {
    val klar = Color.Transparent
    TextField(
        text,
        aendern,
        Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        label = { Text(name) },
        singleLine = einzeilig,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = klar,
            unfocusedContainerColor = klar,
            focusedIndicatorColor = klar,
            unfocusedIndicatorColor = klar,
        ),
    )
}

@Composable
private fun Wochentage(tage: Set<Int>, aendern: (Set<Int>) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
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
                Modifier.size(40.dp).background(
                    if (an) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
                    CircleShape,
                ).clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    lang.take(2),
                    maxLines = 1,
                    softWrap = false,
                    // Der Kreis wächst nicht mit, deshalb hat die Schrift hier eine Obergrenze.
                    fontSize = with(LocalDensity.current) { minOf(MaterialTheme.typography.labelLarge.fontSize.toPx(), 17.dp.toPx()).toSp() },
                    color = if (an) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** Uhrzeit eintippen, als Ergänzung zum Zeitrad. */
@Composable
private fun UhrDialog(stunde: Int, minute: Int, abbrechen: () -> Unit, fertig: (Int, Int) -> Unit) {
    val uhr = rememberTimePickerState(stunde, minute, DateFormat.is24HourFormat(LocalContext.current))
    val flach = LocalConfiguration.current.screenHeightDp < 480
    val knoepfe = @Composable {
        TextButton(onClick = abbrechen) { Text("Abbrechen", maxLines = 1, softWrap = false) }
        TextButton(onClick = { fertig(uhr.hour, uhr.minute) }) { Text("OK", maxLines = 1, softWrap = false) }
    }
    Dialog(onDismissRequest = abbrechen, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(16.dp), shape = KartenForm, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            if (flach) {
                // Neben der Uhrzeit bleiben die Knöpfe auch über der Tastatur erreichbar.
                Row(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
                    TimeInput(uhr)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { knoepfe() }
                }
            } else {
                Column(Modifier.width(IntrinsicSize.Min).verticalScroll(rememberScrollState()).padding(24.dp)) {
                    TimeInput(uhr)
                    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.End) { knoepfe() }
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
fun Auswahl(titel: String, text: String?, an: Boolean, waehlen: () -> Unit) = Zeile(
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
            Regler(
                w.schlummerMinuten.toFloat(),
                { aendern(w.copy(schlummerMinuten = it.roundToInt())) },
                0f..20f,
                Modifier.semantics { contentDescription = "Schlummerdauer in Minuten" },
            )
            if (w.schlummerMinuten > 0) {
                Spacer(Modifier.height(12.dp))
                val oft = w.schlummerAnzahl
                Text(if (oft == 0) "Beliebig oft" else if (oft == 1) "Höchstens einmal" else "Höchstens $oft-mal")
                Regler(
                    (if (oft == 0) 11 else oft).toFloat(),
                    { aendern(w.copy(schlummerAnzahl = it.roundToInt().let { n -> if (n > 10) 0 else n })) },
                    1f..11f,
                    Modifier.semantics { contentDescription = "Wie oft schlummern" },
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
