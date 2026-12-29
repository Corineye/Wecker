package de.corineye.wecker.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Gruppe
import de.corineye.wecker.daten.Huerde
import de.corineye.wecker.daten.Schichtplan
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.bild
import de.corineye.wecker.klingeln.titel
import de.corineye.wecker.system.Bereitschaft
import de.corineye.wecker.system.Meldungen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class Reiter(val titel: String, val icon: ImageVector) {
    WECKER("Wecker", Icons.Outlined.Alarm),
    CODES("Codes", Icons.Outlined.QrCodeScanner),
    EINSTELLUNGEN("Optionen", Icons.Outlined.Tune),
}

/** Die drei Hauptbereiche mit der schwebenden Glasleiste. */
@Composable
fun HauptSeite(
    daten: Daten,
    hinweise: SnackbarHostState,
    neu: () -> Unit,
    oeffnen: (Wecker) -> Unit,
    schalten: (Wecker, Boolean) -> Unit,
    gruppeSchalten: (Gruppe, Boolean) -> Unit,
    seite: (String) -> Unit,
) {
    var reiter by rememberSaveable { mutableStateOf(Reiter.WECKER) }
    BackHandler(reiter != Reiter.WECKER) { reiter = Reiter.WECKER }
    GlasSeite(
        unten = {
            Column(Modifier.widthIn(max = 460.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                SnackbarHost(hinweise)
                Row {
                    Leiste(reiter, Modifier.weight(1f)) { reiter = it }
                    AnimatedVisibility(
                        reiter == Reiter.WECKER,
                        enter = fadeIn() + expandHorizontally(expandFrom = Alignment.Start),
                        exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.Start),
                    ) {
                        GlasKnopf(
                            Icons.Outlined.Add,
                            "Neuer Wecker",
                            neu,
                            Modifier.padding(start = 12.dp),
                            groesse = 64.dp,
                            ton = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                            farbe = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        },
        untenHoehe = 100.dp,
    ) { rand ->
        Crossfade(reiter, animationSpec = tween(180), label = "Reiter") {
            when (it) {
                Reiter.WECKER -> WeckerListe(daten, rand, oeffnen, schalten, gruppeSchalten) { seite("zuverlaessig") }
                Reiter.CODES -> SchluesselListe(daten, rand) { art -> seite("neu/${art.name}") }
                Reiter.EINSTELLUNGEN -> EinstellungenListe(daten, rand, seite)
            }
        }
    }
}

@Composable
private fun Leiste(gewaehlt: Reiter, modifier: Modifier, waehlen: (Reiter) -> Unit) {
    val lage by federn(gewaehlt.ordinal.toFloat())
    val markierung = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Row(
        modifier.height(64.dp).glas(32.dp).drawBehind {
            // Die Markierung gleitet unter den Symbolen mit.
            val rand = 5.dp.toPx()
            val breite = (size.width - 2 * rand) / Reiter.entries.size
            drawRoundRect(
                markierung,
                Offset(rand + lage * breite, rand),
                Size(breite, size.height - 2 * rand),
                CornerRadius((size.height - 2 * rand) / 2),
            )
        }.padding(5.dp).selectableGroup(),
    ) {
        Reiter.entries.forEach { r ->
            val an = r == gewaehlt
            val farbe = if (an) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(an, role = Role.Tab) { waehlen(r) },
                Arrangement.Center,
                Alignment.CenterHorizontally,
            ) {
                Icon(r.icon, null, Modifier.size(24.dp), tint = farbe)
                // Bei sehr großer Schrift bleibt die Leiste ein Stück kleiner, damit nichts abgeschnitten wird.
                val dichte = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(dichte.density, dichte.fontScale.coerceAtMost(1.2f))) {
                    Text(
                        r.titel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (an) FontWeight.SemiBold else FontWeight.Medium,
                        color = farbe,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun WeckerListe(
    daten: Daten,
    rand: PaddingValues,
    oeffnen: (Wecker) -> Unit,
    schalten: (Wecker, Boolean) -> Unit,
    gruppeSchalten: (Gruppe, Boolean) -> Unit,
    pruefen: () -> Unit,
) {
    var gruppeOffen by rememberSaveable { mutableStateOf<String?>(null) }
    daten.gruppe(gruppeOffen)?.let { g -> GruppeBearbeiten(g) { gruppeOffen = null } }
    val context = LocalContext.current
    val jetzt = maxOf(jetztMinute(), remember(daten) { System.currentTimeMillis() })
    var probleme by remember { mutableStateOf(0) }
    fun neuPruefen() {
        probleme = Bereitschaft.pruefen(context, daten).count { it.wichtig && !it.ok }
    }
    LaunchedEffect(daten.wecker) { neuPruefen() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { neuPruefen() }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val fragen = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { neuPruefen() }
        // Erst fragen, wenn es einen Wecker gibt, dann ist der Grund offensichtlich.
        LaunchedEffect(daten.wecker.isNotEmpty()) {
            if (daten.wecker.isNotEmpty()) fragen.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val richtung = LocalLayoutDirection.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Wie bei Samsung: Oben steht die Auskunft, die Bedienung rückt in Reichweite des Daumens.
        val kopf = (maxHeight * 0.27f).coerceIn(96.dp, 260.dp)
        LazyVerticalGrid(
            GridCells.Adaptive(330.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = rand.calculateStartPadding(richtung) + 14.dp,
                end = rand.calculateEndPadding(richtung) + 14.dp,
                top = rand.calculateTopPadding(),
                bottom = rand.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { Kopf(daten, jetzt, Modifier.heightIn(min = kopf)) }
            if (probleme > 0) {
                item(span = { GridItemSpan(maxLineSpan) }) { Warnung(probleme, pruefen) }
            }
            val sortiert = daten.wecker.sortedBy { it.minuteDesTages }
            fun karten(liste: List<Wecker>) = items(liste, key = { it.id }) { w ->
                WeckerKarte(w, daten, jetzt, Modifier.animateItem(), { oeffnen(w) }, { schalten(w, it) })
            }
            karten(sortiert.filter { daten.gruppe(it.gruppeId) == null })
            daten.gruppen.forEach { g ->
                val darin = sortiert.filter { it.gruppeId == g.id }
                if (darin.isEmpty()) return@forEach
                item("gruppe-${g.id}", span = { GridItemSpan(maxLineSpan) }) {
                    GruppenKopf(g, darin.size, daten.gruppeAn(g.id), Modifier.animateItem(), { gruppeOffen = g.id }) { gruppeSchalten(g, it) }
                }
                karten(darin)
            }
        }
    }
}

@Composable
private fun Kopf(daten: Daten, jetzt: Long, modifier: Modifier) {
    val naechster = Termin.naechsterUeberhaupt(daten, jetzt)
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        Arrangement.Center,
        Alignment.CenterHorizontally,
    ) {
        val leise = MaterialTheme.colorScheme.onSurfaceVariant
        when {
            daten.wecker.isEmpty() -> {
                Text("Noch kein Wecker", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(
                    "Tippe auf Plus. Ausschalten kannst du ihn mit dem Strichcode der Zahnpasta, " +
                        "einem Buch im Regal oder einem NFC-Tag an der Kaffeemaschine.",
                    Modifier.padding(top = 12.dp).widthIn(max = 420.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = leise,
                    textAlign = TextAlign.Center,
                )
            }
            naechster == null ->
                Text("Alle Wecker sind aus", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            else -> {
                Text("Klingelt in", style = MaterialTheme.typography.titleMedium, color = leise)
                Text(
                    Termin.dauerText(jetzt, naechster.second),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Warnung(anzahl: Int, pruefen: () -> Unit) = Surface(
    onClick = pruefen,
    modifier = Modifier.fillMaxWidth(),
    shape = KartenForm,
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
) {
    Row(Modifier.padding(horizontal = 22.dp, vertical = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Icon(Icons.Outlined.ErrorOutline, null)
        Column {
            Text("Der Wecker könnte ausfallen", fontWeight = FontWeight.Medium)
            Text(
                if (anzahl == 1) "Eine Einstellung am Handy fehlt noch. Tippen zum Beheben." else "$anzahl Einstellungen am Handy fehlen noch. Tippen zum Beheben.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun WeckerKarte(
    w: Wecker,
    daten: Daten,
    jetzt: Long,
    modifier: Modifier,
    oeffnen: () -> Unit,
    schalten: (Boolean) -> Unit,
) {
    val zeit = uhrzeit(w.stunde, w.minute)
    val pause = daten.schlummert.firstOrNull { it.weckerId == w.id }
    val code = daten.schluessel(w.schluesselId)
    val an = daten.istAn(w)
    val wach = an || pause != null
    val farbe = if (wach) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().clip(KartenForm).background(kartenFarbe())
            .clickable(onClickLabel = "Bearbeiten", onClick = oeffnen)
            .padding(start = 22.dp, top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (w.name.isNotBlank()) Nebenzeile(w.name)
            Row {
                Text(
                    zeit.text,
                    Modifier.alignByBaseline(),
                    style = Ziffern.copy(
                        fontSize = 50.sp,
                        lineHeight = 54.sp,
                        fontWeight = if (wach) FontWeight.Medium else FontWeight.Light,
                    ),
                    color = farbe,
                    maxLines = 1,
                    softWrap = false,
                )
                if (zeit.zusatz != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(zeit.zusatz, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = farbe)
                }
            }
            Text(
                if (pause != null) "Schlummert bis ${Meldungen.uhrzeit(LocalContext.current, pause.bis)}. Tippen zum Ausschalten." else wann(w, jetzt, daten.schichtplan, an),
                style = MaterialTheme.typography.bodyLarge,
                color = farbe,
            )
            if (!Ablauf.frei(w)) {
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        when (code?.art) {
                            SchluesselArt.NFC -> Icons.Outlined.Nfc
                            SchluesselArt.CODE -> Icons.Outlined.QrCodeScanner
                            null -> w.huerde.bild
                        },
                        "Ausschalten mit",
                        Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Nebenzeile(listOfNotNull(code?.name, w.huerde.titel.takeIf { w.huerde != Huerde.KEINE }).joinToString(", "))
                }
            }
        }
        if (pause == null) {
            // Großzügige Fläche rund um den Schalter, damit man nicht versehentlich den Wecker öffnet.
            Box(
                Modifier.clip(CircleShape)
                    .toggleable(an, role = Role.Switch, onValueChange = schalten)
                    .semantics { contentDescription = "Wecker ${zeit.gesprochen}" }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) { SchalterBild(an) }
        } else {
            Spacer(Modifier.width(22.dp))
        }
    }
}

@Composable
private fun Nebenzeile(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

fun wann(w: Wecker, jetzt: Long, plan: Schichtplan, an: Boolean): String {
    val naechster = Termin.naechster(w, jetzt, plan)
    if (w.schichtId != null) {
        val art = plan.art(w.schichtId)?.name ?: return "Schichtart gibt es nicht mehr"
        val wann = if (Termin.amVortag(w, plan)) "Am Vorabend von $art" else "Bei $art"
        return if (!an) wann else if (naechster == null) "$wann, zurzeit nicht im Plan" else "$wann, ${tagText(naechster, jetzt)}"
    }
    if (!w.wiederholt) return if (an) tagText(naechster!!, jetzt) else "Einmalig"
    val tage = Termin.tageKurz(w.tage)
    return if (an && w.ueberspringenBis > jetzt) "$tage, wieder ab ${tagText(naechster!!, jetzt)}" else tage
}

fun tagText(zeit: Long, jetzt: Long): String {
    val zone = ZoneId.systemDefault()
    val tag = Instant.ofEpochMilli(zeit).atZone(zone).toLocalDate()
    return when (ChronoUnit.DAYS.between(Instant.ofEpochMilli(jetzt).atZone(zone).toLocalDate(), tag)) {
        0L -> "Heute"
        1L -> "Morgen"
        in 2L..6L -> tag.format(DateTimeFormatter.ofPattern("EEEE", Locale.GERMAN))
        else -> tag.format(DateTimeFormatter.ofPattern("EE d. MMMM", Locale.GERMAN))
    }
}
