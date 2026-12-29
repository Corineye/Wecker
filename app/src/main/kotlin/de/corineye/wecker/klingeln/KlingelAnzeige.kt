package de.corineye.wecker.klingeln

import android.app.KeyguardManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Huerde
import de.corineye.wecker.daten.Schluessel
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.WachFrage
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.schluessel.NfcErgebnis
import de.corineye.wecker.schluessel.NfcLesen
import de.corineye.wecker.schluessel.Pruefwert
import de.corineye.wecker.system.Meldungen
import de.corineye.wecker.ui.GlasGrund
import de.corineye.wecker.ui.KameraScan
import de.corineye.wecker.ui.KartenForm
import de.corineye.wecker.ui.LocalGlasGrund
import de.corineye.wecker.ui.Uhrzeit
import de.corineye.wecker.ui.Ziffern
import de.corineye.wecker.ui.glas
import de.corineye.wecker.ui.glasGrund
import de.corineye.wecker.ui.jetztMinute
import de.corineye.wecker.ui.kartenFarbe
import de.corineye.wecker.ui.rememberGlasGrund
import de.corineye.wecker.ui.uhrzeit
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private enum class Schritt { KLINGELT, SCHLUESSEL, HUERDE, SCHLUMMER_ENDE, NOTAUSGANG }

@Composable
fun KlingelAnzeige(
    daten: Daten,
    ausSchlummer: Int,
    fertig: Int?,
    schlummern: (Int) -> Unit,
    ausschalten: (Int) -> Unit,
    wach: (Int) -> Unit,
    entsperren: (() -> Unit) -> Unit,
    schliessen: () -> Unit,
) {
    val klingelnd = daten.klingelt.firstOrNull()
    val pause = daten.schlummert.firstOrNull { it.weckerId == ausSchlummer }
    val id = klingelnd?.weckerId ?: pause?.weckerId
    val wecker = id?.let { daten.wecker(it) }

    val frage = daten.wachFragen.firstOrNull { it.bis != null }
    if (wecker == null && frage != null) {
        BistDuWach(frage) { wach(frage.weckerId) }
        return
    }
    if (wecker == null) {
        val erledigt = fertig?.let { daten.wecker(it) }
        if (erledigt != null) {
            Fertig(daten, erledigt, schliessen)
        } else {
            LaunchedEffect(Unit) { schliessen() }
        }
        return
    }

    val code = daten.schluessel(wecker.schluesselId)
    // Beim nächsten Wecker in der Schlange wieder von vorn anfangen.
    var schritt by rememberSaveable(wecker.id, klingelnd?.seit) {
        mutableStateOf(
            when {
                klingelnd != null -> Schritt.KLINGELT
                code != null -> Schritt.SCHLUESSEL
                wecker.huerde != Huerde.KEINE -> Schritt.HUERDE
                else -> Schritt.SCHLUMMER_ENDE
            },
        )
    }
    val nachCode = { if (wecker.huerde == Huerde.KEINE) ausschalten(wecker.id) else schritt = Schritt.HUERDE }
    val zurueck = { if (klingelnd == null) schliessen() else schritt = Schritt.KLINGELT }
    BackHandler { if (schritt != Schritt.KLINGELT) zurueck() }

    // Der Knopf bleibt vom Klingelbildschirm bis zum Scannen derselbe, so kann der Finger liegen bleiben.
    val haltbar = klingelnd != null && !Ablauf.frei(wecker) && schritt != Schritt.NOTAUSGANG
    val loesen = { schritt = if (code != null) Schritt.SCHLUESSEL else Schritt.HUERDE }
    val grund = rememberGlasGrund()
    val dichte = LocalDensity.current
    var knopfHoehe by remember { mutableStateOf(0.dp) }
    val unten = if (haltbar) knopfHoehe else 0.dp

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        if (schritt == Schritt.KLINGELT) Box(Modifier.fillMaxSize().glasGrund(grund).morgenrot())
        Box(Modifier.fillMaxSize().padding(bottom = unten).consumeWindowInsets(PaddingValues(bottom = unten))) {
            when {
                schritt == Schritt.KLINGELT -> Klingelt(
                    wecker,
                    code,
                    grund,
                    schlummern = if (klingelnd != null && Ablauf.darfSchlummern(daten, klingelnd)) {
                        { schlummern(wecker.id) }
                    } else {
                        null
                    },
                    ausschalten = {
                        when (code?.art) {
                            null -> nachCode()
                            // NFC liest Android nur bei entsperrtem Handy.
                            SchluesselArt.NFC -> entsperren(loesen)
                            SchluesselArt.CODE -> loesen()
                        }
                    },
                )
                schritt == Schritt.NOTAUSGANG -> Notausgang(geschafft = { ausschalten(wecker.id) }, zurueck = zurueck)
                schritt == Schritt.HUERDE -> HuerdeLoesen(
                    wecker.huerde,
                    wecker.stufe,
                    geschafft = { ausschalten(wecker.id) },
                    zurueck = zurueck,
                    notausgang = { schritt = Schritt.NOTAUSGANG },
                )
                code == null -> SchlummernBeenden({ ausschalten(wecker.id) }, zurueck)
                else -> SchluesselZeigen(
                    code,
                    entsperren = { entsperren {} },
                    passt = nachCode,
                    zurueck = zurueck,
                    notausgang = { schritt = Schritt.NOTAUSGANG },
                )
            }
        }
        if (haltbar) {
            key(wecker.id, klingelnd?.seit) {
                Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                    Halten(
                        grund.takeIf { schritt == Schritt.KLINGELT },
                        // Wer hält, landet gleich beim Scannen oder bei der Aufgabe und muss nirgends sonst tippen.
                        gedrueckt = { if (schritt == Schritt.KLINGELT) loesen() },
                        Modifier.onSizeChanged { knopfHoehe = with(dichte) { it.height.toDp() } },
                    )
                }
            }
        }
    }
}

/** Stumm, solange der Finger darauf liegt, auch wenn er dabei verrutscht. */
@Composable
private fun Halten(grund: GlasGrund?, gedrueckt: () -> Unit, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    val haptik = LocalHapticFeedback.current
    var haelt by remember { mutableStateOf(false) }
    val beimDruecken by rememberUpdatedState(gedrueckt)
    LaunchedEffect(haelt) {
        if (haelt) {
            delay(Leise.HOECHSTENS_MS)
            haelt = false
        }
    }
    DisposableEffect(Unit) { onDispose { Leise.loslassen() } }
    Box(
        modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 24.dp, end = 24.dp, bottom = 16.dp)
            .widthIn(max = 432.dp)
            .fillMaxWidth()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val finger = awaitFirstDown(requireUnconsumed = false)
                    try {
                        haptik.performHapticFeedback(HapticFeedbackType.LongPress)
                        Leise.halten()
                        haelt = true
                        beimDruecken()
                        do {
                            val punkte = awaitPointerEvent().changes
                            punkte.forEach { it.consume() }
                        } while (punkte.any { it.id == finger.id && it.pressed })
                    } finally {
                        Leise.loslassen()
                        haelt = false
                    }
                }
            },
    ) {
        val farbe = if (haelt) s.onSecondaryContainer else s.onSurface
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp)
                .glas(30.dp, if (haelt) s.secondaryContainer else Color.Unspecified, grund)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            Arrangement.Center,
            Alignment.CenterVertically,
        ) {
            Icon(if (haelt) Icons.AutoMirrored.Outlined.VolumeOff else Icons.Outlined.TouchApp, null, tint = farbe)
            Spacer(Modifier.width(12.dp))
            Text(
                if (haelt) "Loslassen macht wieder laut" else "Halten macht leise",
                style = MaterialTheme.typography.titleMedium,
                color = farbe,
            )
        }
    }
}

@Composable
private fun Klingelt(w: Wecker, code: Schluessel?, grund: GlasGrund, schlummern: (() -> Unit)?, ausschalten: () -> Unit) {
    val jetzt = Instant.ofEpochMilli(jetztMinute()).atZone(ZoneId.systemDefault())
    val zeit = uhrzeit(jetzt.hour, jetzt.minute)
    CompositionLocalProvider(LocalGlasGrund provides grund) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val quer = maxWidth > maxHeight && maxHeight < 600.dp
            if (quer) {
                Row(
                    Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 32.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Beschriftung(w, jetzt)
                        GrosseZeit(zeit, untereinander = false, Modifier.weight(1f, fill = false))
                    }
                    Spacer(Modifier.width(32.dp))
                    Knoepfe(w, code, schlummern, ausschalten, Modifier.weight(1f))
                }
            } else {
                Column(
                    Modifier.fillMaxHeight().widthIn(max = 480.dp).fillMaxWidth().align(Alignment.TopCenter)
                        .safeDrawingPadding().padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Beschriftung(w, jetzt)
                    GrosseZeit(zeit, untereinander = true, Modifier.weight(1f).padding(vertical = 16.dp))
                    Knoepfe(w, code, schlummern, ausschalten, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Kräftiges Licht vom unteren Rand, wie kurz vor Sonnenaufgang. */
@Composable
private fun Modifier.morgenrot(): Modifier {
    val s = MaterialTheme.colorScheme
    val dunkel = s.surface.luminance() < 0.5f
    val kern = if (dunkel) s.primary.copy(alpha = 0.75f) else s.primaryContainer
    val saum = if (dunkel) s.tertiary.copy(alpha = 0.28f) else s.primaryContainer.copy(alpha = 0.45f)
    return drawBehind {
        drawRect(s.surface)
        drawRect(
            Brush.radialGradient(
                0f to kern,
                0.45f to saum,
                1f to Color.Transparent,
                center = Offset(size.width / 2, size.height * 1.08f),
                radius = maxOf(size.width, size.height) * 0.85f,
            ),
        )
    }
}

/** Füllt den freien Platz, unabhängig von der Schriftgröße des Handys. */
@Composable
private fun GrosseZeit(zeit: Uhrzeit, untereinander: Boolean, modifier: Modifier) {
    val farbe = MaterialTheme.colorScheme.onSurface
    BoxWithConstraints(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = zeit.gesprochen },
        contentAlignment = Alignment.Center,
    ) {
        // Eine Ziffer ist gut 0,6-mal so breit wie die Schriftgröße, eine Zeile 0,86-mal so hoch.
        val zeilen = if (untereinander) 2 else 1
        val zeichen = if (untereinander) 1.5f else if (zeit.zusatz == null) 2.6f else 3.1f
        val hoehe = minOf(maxHeight / (zeilen * 0.86f + 0.1f), maxWidth / zeichen)
        val sp = with(LocalDensity.current) { hoehe.toSp() }
        val stil = Ziffern.copy(fontSize = sp, lineHeight = TextUnit.Unspecified, color = farbe)
        val zusatz = @Composable { grund: Modifier ->
            if (zeit.zusatz != null) {
                Text(
                    zeit.zusatz,
                    grund.padding(start = 8.dp),
                    style = Ziffern.copy(fontSize = sp * 0.18f),
                    color = farbe,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        // Die Zeilen bekommen ihre Höhe von hier. Die Schrift selbst ist höher und darf darüber hinausragen.
        val zeile = Modifier.height(hoehe * 0.86f).wrapContentHeight(unbounded = true)
        Column {
            if (untereinander) Text(zeit.stunde, zeile, style = stil, maxLines = 1, softWrap = false)
            Row(zeile) {
                Text(
                    if (untereinander) zeit.minute else zeit.text,
                    Modifier.alignByBaseline(),
                    style = stil,
                    maxLines = 1,
                    softWrap = false,
                )
                zusatz(Modifier.alignByBaseline())
            }
        }
    }
}

@Composable
private fun Beschriftung(w: Wecker, jetzt: ZonedDateTime) {
    Text(
        jetzt.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    if (w.name.isNotBlank()) {
        Text(
            w.name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Knoepfe(w: Wecker, code: Schluessel?, schlummern: (() -> Unit)?, ausschalten: () -> Unit, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    Column(modifier, Arrangement.spacedBy(14.dp)) {
        if (schlummern != null) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 72.dp).glas(36.dp)
                    .clickable(role = Role.Button, onClick = schlummern).padding(horizontal = 24.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Noch ${w.schlummerMinuten} Minuten", style = MaterialTheme.typography.titleLarge) }
        }
        if (Ablauf.frei(w)) {
            Wischen("Ausschalten", ausschalten)
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 72.dp).glas(36.dp, s.primary.copy(alpha = 0.90f))
                    .clickable(role = Role.Button, onClick = ausschalten).padding(horizontal = 24.dp, vertical = 12.dp),
                Arrangement.Center,
                Alignment.CenterVertically,
            ) {
                Icon(
                    when (code?.art) {
                        SchluesselArt.NFC -> Icons.Outlined.Nfc
                        SchluesselArt.CODE -> Icons.Outlined.QrCodeScanner
                        null -> w.huerde.bild
                    },
                    null,
                    tint = s.onPrimary,
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Ausschalten", style = MaterialTheme.typography.titleLarge, color = s.onPrimary)
                    Text(
                        listOfNotNull(code?.name, w.huerde.titel.takeIf { w.huerde != Huerde.KEINE }).joinToString(", dann "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = s.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Schieberegler zum Ausschalten, damit ein verschlafener Griff aufs Handy nicht reicht.
 * Die Bewegung wird sofort übernommen, und ausgelöst wird ohne auf eine Animation zu warten: Eine abgebrochene
 * Animation darf den Wecker nicht weiterklingeln lassen.
 */
@Composable
private fun Wischen(text: String, geschafft: () -> Unit, bild: ImageVector = Icons.Outlined.AlarmOff) {
    val farben = MaterialTheme.colorScheme
    val griff = 60.dp
    val rand = 6.dp
    val haptik = LocalHapticFeedback.current
    var x by remember { mutableFloatStateOf(0f) }
    var weite by remember { mutableFloatStateOf(1f) }
    var ausgeloest by remember { mutableStateOf(false) }
    var zieht by remember { mutableStateOf(false) }
    val abzug = with(LocalDensity.current) { (griff + rand * 2).toPx() }
    val fertig by rememberUpdatedState(geschafft)
    val ausloesen = {
        if (!ausgeloest) {
            ausgeloest = true
            x = weite
            haptik.performHapticFeedback(HapticFeedbackType.Confirm)
            fertig()
        }
    }
    // Steht der Regler danach immer noch da, etwa weil gleich der nächste Wecker klingelt, geht es von vorn los.
    LaunchedEffect(ausgeloest) {
        if (ausgeloest) {
            delay(1000)
            x = 0f
            ausgeloest = false
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(griff + rand * 2)
            // Der Griff liegt nah am Bildschirmrand. Sonst hält Android das Schieben für die Zurück-Geste.
            .systemGestureExclusion()
            .glas(36.dp)
            .onSizeChanged { weite = (it.width - abzug).coerceAtLeast(1f) }
            .draggable(
                rememberDraggableState { d ->
                    if (!ausgeloest) x = (x + d).coerceIn(0f, weite)
                    if (x >= weite * 0.95f) ausloesen()
                },
                Orientation.Horizontal,
                onDragStarted = { zieht = true },
                onDragStopped = { tempo ->
                    zieht = false
                    if (x > weite * 0.6f || (tempo > 1500 && x > weite * 0.3f)) {
                        ausloesen()
                    } else if (!ausgeloest) {
                        animate(x, 0f) { wert, _ -> if (!ausgeloest && !zieht) x = wert }
                    }
                },
            )
            .clearAndSetSemantics {
                contentDescription = text
                role = Role.Button
                onClick {
                    fertig()
                    true
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            Modifier.fillMaxWidth().padding(start = griff, end = 16.dp),
            style = MaterialTheme.typography.titleLarge,
            color = farben.onSurface.copy(alpha = (1f - x / weite * 1.6f).coerceIn(0f, 1f)),
            textAlign = TextAlign.Center,
        )
        Box(
            Modifier
                .padding(rand)
                .offset { IntOffset(x.roundToInt(), 0) }
                .size(griff)
                .background(farben.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(bild, null, tint = farben.onPrimary) }
    }
}

@Composable
private fun SchluesselZeigen(
    code: Schluessel,
    entsperren: () -> Unit,
    passt: () -> Unit,
    zurueck: () -> Unit,
    notausgang: () -> Unit,
) {
    // NFC liest Android nur bei entsperrtem Handy. Das Entsperrfenster nimmt den Finger vom Knopf und macht
    // damit wieder laut, deshalb kommt es erst nach dem Loslassen.
    var gesperrt by remember { mutableStateOf(false) }
    if (code.art == SchluesselArt.NFC) {
        val sperre = LocalContext.current.getSystemService(KeyguardManager::class.java)
        LaunchedEffect(Unit) {
            while (true) {
                gesperrt = sperre.isKeyguardLocked
                delay(300)
            }
        }
        LaunchedEffect(Unit) {
            Leise.gehalten.collect { haelt -> if (!haelt) entsperren() }
        }
    }
    var falsch by remember { mutableIntStateOf(0) }
    var hinweis by remember { mutableStateOf<String?>(null) }
    val haptik = LocalHapticFeedback.current
    LaunchedEffect(falsch) {
        if (falsch > 0) {
            delay(2500)
            hinweis = null
        }
    }
    val ablehnen = { text: String ->
        if (hinweis == null) haptik.performHapticFeedback(HapticFeedbackType.Reject)
        hinweis = text
        falsch++
    }
    DisposableEffect(Unit) {
        KlingelDienst.scannerOffen = true
        onDispose { KlingelDienst.scannerOffen = false }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            hinweis ?: when {
                code.art == SchluesselArt.CODE -> "„${code.name}“ scannen"
                gesperrt -> "Zum Lesen von „${code.name}“ loslassen und entsperren"
                else -> "Handy an „${code.name}“ halten"
            },
            Modifier.padding(horizontal = 24.dp, vertical = 20.dp).fillMaxWidth(),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            color = if (hinweis != null) MaterialTheme.colorScheme.error else LocalContentColor.current,
        )
        if (code.art == SchluesselArt.CODE) {
            KameraScan(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp).clip(KartenForm)) {
                if (Pruefwert.passt(code, it)) passt() else ablehnen("Das ist der falsche Code")
            }
        } else {
            NfcLesen {
                if (it is NfcErgebnis.Tag && Pruefwert.passt(code, it.gelesen)) passt() else ablehnen("Das ist der falsche Tag")
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { NfcBild() }
        }
        Row(Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(12.dp), Arrangement.SpaceBetween) {
            TextButton(onClick = zurueck) { Text("Zurück") }
            TextButton(onClick = notausgang) { Text(if (code.art == SchluesselArt.NFC) "Tag nicht zur Hand?" else "Code nicht zur Hand?") }
        }
    }
}

@Composable
fun NfcBild() = Box(
    Modifier.size(160.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
    contentAlignment = Alignment.Center,
) {
    Icon(Icons.Outlined.Nfc, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
}

@Composable
private fun SchlummernBeenden(ausschalten: () -> Unit, zurueck: () -> Unit) = Column(
    Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
    Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    Text("Schlummern beenden?", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Button(onClick = ausschalten, Modifier.widthIn(max = 480.dp).fillMaxWidth().heightIn(min = 56.dp)) { Text("Wecker ausschalten") }
    TextButton(onClick = zurueck) { Text("Weiter schlummern") }
}

/** Die Nachfrage ein paar Minuten nach dem Ausschalten. */
@Composable
private fun BistDuWach(frage: WachFrage, wach: () -> Unit) {
    val bis = frage.bis ?: return
    var rest by remember(bis) { mutableLongStateOf(bis - System.currentTimeMillis()) }
    LaunchedEffect(bis) {
        while (rest > 0) {
            delay(250)
            rest = bis - System.currentTimeMillis()
        }
    }
    val grund = rememberGlasGrund()
    CompositionLocalProvider(LocalGlasGrund provides grund) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Box(Modifier.matchParentSize().glasGrund(grund).morgenrot())
            Column(
                Modifier.widthIn(max = 480.dp).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                Arrangement.spacedBy(28.dp),
                Alignment.CenterHorizontally,
            ) {
                Text(
                    "Bist du wach?",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                val sekunden = ((rest + 999) / 1000).coerceAtLeast(0)
                Text(
                    "Sonst klingelt es in %d:%02d wieder.".format(sekunden / 60, sekunden % 60),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Wischen("Ich bin wach", wach, Icons.Outlined.WbSunny)
            }
        }
    }
}

@Composable
private fun Fertig(daten: Daten, w: Wecker, schliessen: () -> Unit) {
    val jetzt = System.currentTimeMillis()
    val stunde = Instant.ofEpochMilli(jetzt).atZone(ZoneId.systemDefault()).hour
    if (w.aufgabe.isBlank()) {
        LaunchedEffect(Unit) {
            delay(5000)
            schliessen()
        }
    }
    Box(Modifier.fillMaxSize().morgenrot(), Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            Arrangement.spacedBy(24.dp),
            Alignment.CenterHorizontally,
        ) {
            Text(
                when (stunde) {
                    in 4..10 -> "Guten Morgen"
                    in 11..17 -> "Guten Tag"
                    else -> "Guten Abend"
                },
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (w.aufgabe.isNotBlank()) {
                Column(
                    Modifier.fillMaxWidth().background(kartenFarbe(), KartenForm).padding(24.dp),
                    Arrangement.spacedBy(6.dp),
                ) {
                    Text("Das steht jetzt an", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(w.aufgabe, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            daten.wachFragen.firstOrNull { it.weckerId == w.id }?.let {
                Text(
                    "Um ${Meldungen.uhrzeit(LocalContext.current, it.fragtUm)} frage ich nach, ob du wirklich wach bist.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
            Termin.naechsterUeberhaupt(daten, jetzt)?.let { (_, zeit) ->
                Text(
                    "Nächster Wecker in ${Termin.dauerText(jetzt, zeit)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Button(onClick = schliessen, Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                Text(if (w.aufgabe.isBlank()) "Schließen" else "Erledigt", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
