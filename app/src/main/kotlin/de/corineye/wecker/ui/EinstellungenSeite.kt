package de.corineye.wecker.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.corineye.wecker.BuildConfig
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Design
import de.corineye.wecker.daten.Einstellungen
import de.corineye.wecker.daten.EreignisArt
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.system.Bereitschaft
import de.corineye.wecker.system.Meldungen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun EinstellungenSeite(daten: Daten, zurueck: () -> Unit, oeffnen: (String) -> Unit) {
    val e = daten.einstellungen
    fun aendern(block: (Einstellungen) -> Einstellungen) = Speicher.aendern { it.copy(einstellungen = block(it.einstellungen)) }

    Scaffold(topBar = { ZurueckLeiste("Einstellungen", zurueck) }) { rand ->
        Column(Modifier.fillMaxSize().padding(rand).verticalScroll(rememberScrollState())) {
            SchmaleSpalte {
                Abschnitt("Aussehen")
                val auswahl = listOf(Design.SYSTEM to "Auto", Design.HELL to "Hell", Design.DUNKEL to "Dunkel")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                    auswahl.forEachIndexed { i, (design, name) ->
                        SegmentedButton(
                            e.design == design,
                            onClick = { aendern { it.copy(design = design) } },
                            shape = SegmentedButtonDefaults.itemShape(i, auswahl.size),
                            icon = {},
                        ) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SchalterZeile("Farben vom Handy", e.handyFarben, "Passt sich deinem Hintergrundbild an") { an ->
                        aendern { it.copy(handyFarben = an) }
                    }
                }
                Abschnitt("Wecker")
                Zeile(
                    "Zuverlässigkeit prüfen",
                    text = "Ob dein Handy den Wecker klingeln lässt",
                    icon = Icons.Outlined.VerifiedUser,
                    onClick = { oeffnen("zuverlaessig") },
                )
                Zeile("Codes und NFC-Tags", icon = Icons.Outlined.QrCodeScanner, onClick = { oeffnen("schluessel") })
                Zeile("Verlauf", icon = Icons.Outlined.History, onClick = { oeffnen("verlauf") })
                Abschnitt("Über")
                Zeile(
                    "Version ${BuildConfig.VERSION_NAME}",
                    text = "Ohne Werbung und ohne Konto. Die App hat keinen Internetzugang, alles bleibt auf diesem Handy.",
                )
            }
        }
    }
}

@Composable
fun ZuverlaessigSeite(daten: Daten, zurueck: () -> Unit) {
    val context = LocalContext.current
    var stand by remember(daten.wecker) { mutableStateOf(Bereitschaft.pruefen(context, daten)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { stand = Bereitschaft.pruefen(context, daten) }
    val offen = stand.filter { !it.ok && it.wichtig }

    Scaffold(topBar = { ZurueckLeiste("Zuverlässigkeit", zurueck) }) { rand ->
        Column(Modifier.fillMaxSize().padding(rand).verticalScroll(rememberScrollState())) {
            SchmaleSpalte {
                Text(
                    if (offen.isEmpty()) "Dein Wecker ist bereit." else "Tippe an, was noch fehlt.",
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.headlineSmall,
                )
                stand.sortedBy { it.ok }.forEach { p ->
                    Zeile(
                        p.titel,
                        text = p.erklaerung,
                        icon = when {
                            p.ok -> Icons.Outlined.CheckCircle
                            p.wichtig -> Icons.Outlined.ErrorOutline
                            else -> Icons.Outlined.Info
                        },
                        iconFarbe = if (!p.ok && p.wichtig) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { Bereitschaft.einstellungenOeffnen(context, p.beheben) },
                    )
                }
            }
        }
    }
}

@Composable
fun VerlaufSeite(daten: Daten, zurueck: () -> Unit) {
    val context = LocalContext.current
    val tag = remember { DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN) }
    val nachTag = remember(daten.verlauf) {
        daten.verlauf.groupBy { Instant.ofEpochMilli(it.zeit).atZone(ZoneId.systemDefault()).toLocalDate() }
    }
    Scaffold(topBar = { ZurueckLeiste("Verlauf", zurueck) }) { rand ->
        LazyColumn(Modifier.fillMaxSize().padding(rand)) {
            if (nachTag.isEmpty()) {
                item {
                    SchmaleSpalte {
                        Text(
                            "Hier siehst du später, wann es geklingelt hat und wann du aufgestanden bist.",
                            Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            nachTag.forEach { (datum, eintraege) ->
                item { SchmaleSpalte { Abschnitt(datum.format(tag)) } }
                items(eintraege) { v ->
                    SchmaleSpalte {
                        Zeile(
                            when (v.art) {
                                EreignisArt.KLINGELT -> "Geklingelt"
                                EreignisArt.SCHLUMMERT -> "Geschlummert"
                                EreignisArt.AUSGESCHALTET -> "Ausgeschaltet"
                                EreignisArt.VERPASST -> "Verpasst"
                            },
                            text = v.wecker.ifBlank { null },
                            rechts = { Text(Meldungen.uhrzeit(context, v.zeit), style = MaterialTheme.typography.bodyLarge) },
                        )
                    }
                }
            }
        }
    }
}
