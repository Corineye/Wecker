package de.corineye.wecker.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import de.corineye.wecker.system.Pruefung
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun EinstellungenListe(daten: Daten, rand: PaddingValues, seite: (String) -> Unit) {
    val e = daten.einstellungen
    fun aendern(block: (Einstellungen) -> Einstellungen) = Speicher.aendern { it.copy(einstellungen = block(it.einstellungen)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(rand)) {
        SchmaleSpalte {
            Ueberschrift("Optionen")
            Karte {
                val auswahl = listOf(Design.SYSTEM to "Auto", Design.HELL to "Hell", Design.DUNKEL to "Dunkel")
                Text("Aussehen", Modifier.padding(horizontal = 22.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyLarge)
                Umschalter(auswahl.map { it.second }, auswahl.indexOfFirst { it.first == e.design }) { i ->
                    aendern { it.copy(design = auswahl[i].first) }
                }
                Spacer(Modifier.height(10.dp))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Trenner()
                    SchalterZeile("Farben vom Handy", e.handyFarben, "Passt sich deinem Hintergrundbild an") { an ->
                        aendern { it.copy(handyFarben = an) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Karte {
                Zeile(
                    "Schichtwecker",
                    text = "Weckt nach dem Schichtplan aus der Kalender-App",
                    icon = Icons.Outlined.EventRepeat,
                    onClick = { seite("schichten") },
                )
            }
            Spacer(Modifier.height(14.dp))
            Karte {
                Zeile(
                    "Zuverlässigkeit prüfen",
                    text = "Ob dein Handy den Wecker klingeln lässt",
                    icon = Icons.Outlined.VerifiedUser,
                    onClick = { seite("zuverlaessig") },
                )
                Trenner()
                Zeile("Verlauf", icon = Icons.Outlined.History, onClick = { seite("verlauf") })
            }
            Text(
                "Version ${BuildConfig.VERSION_NAME}. Ohne Werbung und ohne Konto. Die App hat keinen Internetzugang, alles bleibt auf diesem Handy.",
                Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Auswahl mit gleitender Markierung. */
@Composable
fun Umschalter(namen: List<String>, gewaehlt: Int, waehlen: (Int) -> Unit) {
    val lage by federn(gewaehlt.toFloat())
    val s = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(CircleShape).background(s.onSurface.copy(alpha = 0.07f))
            .drawBehind {
                val rand = 4.dp.toPx()
                val breite = (size.width - 2 * rand) / namen.size
                drawRoundRect(
                    s.primary,
                    Offset(rand + lage * breite, rand),
                    Size(breite, size.height - 2 * rand),
                    CornerRadius(size.height / 2),
                )
            }.selectableGroup(),
    ) {
        namen.forEachIndexed { i, name ->
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                    .selectable(i == gewaehlt, role = Role.RadioButton) { waehlen(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (i == gewaehlt) s.onPrimary else s.onSurface,
                    maxLines = 1,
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
    val (offen, gut) = stand.partition { !it.ok && it.wichtig }

    UnterSeite(if (offen.isEmpty()) "Dein Wecker ist bereit" else "Das fehlt noch", zurueck) {
        if (offen.isNotEmpty()) {
            Pruefungen(offen)
            Spacer(Modifier.height(14.dp))
        }
        Pruefungen(gut.sortedBy { it.ok })
    }
}

@Composable
private fun Pruefungen(liste: List<Pruefung>) = Karte {
    val context = LocalContext.current
    liste.forEachIndexed { i, p ->
        if (i > 0) Trenner()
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

@Composable
fun VerlaufSeite(daten: Daten, zurueck: () -> Unit) {
    val context = LocalContext.current
    val tag = remember { DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN) }
    val nachTag = remember(daten.verlauf) {
        daten.verlauf.groupBy { Instant.ofEpochMilli(it.zeit).atZone(ZoneId.systemDefault()).toLocalDate() }
    }
    UnterSeite("Verlauf", zurueck) {
        if (nachTag.isEmpty()) {
            Text(
                "Hier siehst du später, wann es geklingelt hat und wann du aufgestanden bist.",
                Modifier.padding(horizontal = 28.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        nachTag.forEach { (datum, eintraege) ->
            Abschnitt(datum.format(tag))
            Karte {
                eintraege.forEachIndexed { i, v ->
                    if (i > 0) Trenner()
                    Zeile(
                        when (v.art) {
                            EreignisArt.KLINGELT -> "Geklingelt"
                            EreignisArt.SCHLUMMERT -> "Geschlummert"
                            EreignisArt.AUSGESCHALTET -> "Ausgeschaltet"
                            EreignisArt.VERPASST -> "Verpasst"
                            EreignisArt.WACH -> "Wach bestätigt"
                            EreignisArt.KEINE_ANTWORT -> "Keine Antwort, noch mal geklingelt"
                        },
                        text = v.wecker.ifBlank { null },
                        rechts = { Text(Meldungen.uhrzeit(context, v.zeit), style = MaterialTheme.typography.bodyLarge) },
                    )
                }
            }
        }
    }
}
