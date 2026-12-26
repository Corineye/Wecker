package de.corineye.wecker.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.system.Bereitschaft
import de.corineye.wecker.system.Meldungen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun StartSeite(
    daten: Daten,
    hinweise: SnackbarHostState,
    neu: () -> Unit,
    oeffnen: (Wecker) -> Unit,
    schalten: (Wecker, Boolean) -> Unit,
    einstellungen: () -> Unit,
    pruefen: () -> Unit,
) {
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                actions = { IconButton(onClick = einstellungen) { Icon(Icons.Outlined.Settings, "Einstellungen") } },
            )
        },
        floatingActionButton = {
            if (daten.wecker.isNotEmpty()) FloatingActionButton(
                onClick = neu,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Outlined.Add, "Neuer Wecker") }
        },
        snackbarHost = { SnackbarHost(hinweise) },
    ) { rand ->
        LazyVerticalGrid(
            GridCells.Adaptive(340.dp),
            Modifier.fillMaxSize().padding(rand),
            contentPadding = PaddingValues(bottom = 104.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { Kopf(daten, jetzt) }
            if (probleme > 0) {
                item(span = { GridItemSpan(maxLineSpan) }) { Warnung(probleme, pruefen) }
            }
            if (daten.wecker.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Leer(neu) }
            }
            items(daten.wecker.sortedBy { it.minuteDesTages }, key = { it.id }) { w ->
                WeckerZeile(w, daten, jetzt, Modifier.animateItem(), { oeffnen(w) }, { schalten(w, it) })
            }
        }
    }
}

@Composable
private fun Kopf(daten: Daten, jetzt: Long) {
    if (daten.wecker.isEmpty()) return
    val naechster = Termin.naechsterUeberhaupt(daten, jetzt)
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
        if (naechster == null) {
            Text("Kein Wecker an", style = MaterialTheme.typography.headlineLarge)
        } else {
            Text("Klingelt in", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(Termin.dauerText(jetzt, naechster.second), style = MaterialTheme.typography.headlineLarge)
        }
    }
}

@Composable
private fun Warnung(anzahl: Int, pruefen: () -> Unit) = Surface(
    onClick = pruefen,
    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
) {
    Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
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
private fun Leer(neu: () -> Unit) = Column(
    Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Text("Noch kein Wecker", style = MaterialTheme.typography.headlineLarge)
    Text(
        "Stell einen Wecker und leg fest, womit du ihn ausschaltest: mit dem Strichcode der Zahnpasta, " +
            "einem Buch im Regal oder einem NFC-Tag an der Kaffeemaschine.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(onClick = neu) { Text("Wecker stellen") }
}

@Composable
private fun WeckerZeile(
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
    val farbe = if (w.aktiv || pause != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Bearbeiten", onClick = oeffnen)
                .padding(start = 24.dp, end = 20.dp, top = 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).alpha(if (w.aktiv || pause != null) 1f else 0.75f)) {
                Row {
                    Text(
                        zeit.text,
                        Modifier.alignByBaseline(),
                        style = Ziffern.copy(
                            fontSize = 60.sp,
                            lineHeight = 64.sp,
                            fontWeight = if (w.aktiv) FontWeight.Medium else FontWeight.Light,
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
                    if (pause != null) "Schlummert bis ${Meldungen.uhrzeit(LocalContext.current, pause.bis)}. Tippen zum Ausschalten." else wann(w, jetzt),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (pause != null) MaterialTheme.colorScheme.primary else farbe,
                )
                if (w.name.isNotBlank()) Nebenzeile(w.name)
                if (code != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (code.art == SchluesselArt.NFC) Icons.Outlined.Nfc else Icons.Outlined.QrCodeScanner,
                            "Ausschalten mit",
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(6.dp))
                        Nebenzeile(code.name)
                    }
                }
            }
            if (pause == null) {
                Box(Modifier.padding(start = 12.dp)) {
                    Switch(w.aktiv, schalten, Modifier.semantics { contentDescription = "Wecker ${zeit.gesprochen}" })
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.outlineVariant)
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

fun wann(w: Wecker, jetzt: Long): String {
    if (!w.wiederholt) return if (w.aktiv) tagText(Termin.naechster(w, jetzt), jetzt) else "Einmalig"
    val tage = Termin.tageKurz(w.tage)
    return if (w.aktiv && w.ueberspringenBis > jetzt) "$tage, wieder ab ${tagText(Termin.naechster(w, jetzt), jetzt)}" else tage
}

fun tagText(zeit: Long, jetzt: Long): String {
    val zone = ZoneId.systemDefault()
    val tag = Instant.ofEpochMilli(zeit).atZone(zone).toLocalDate()
    return when (ChronoUnit.DAYS.between(Instant.ofEpochMilli(jetzt).atZone(zone).toLocalDate(), tag)) {
        0L -> "Heute"
        1L -> "Morgen"
        else -> tag.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN))
    }
}
