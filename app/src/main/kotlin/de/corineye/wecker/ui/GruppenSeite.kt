package de.corineye.wecker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Gruppe
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Symbol
import de.corineye.wecker.system.Planer
import java.util.UUID

val Symbol.bild: ImageVector get() = when (this) {
    Symbol.ARBEIT -> Icons.Outlined.WorkOutline
    Symbol.SCHICHT -> Icons.Outlined.EventRepeat
    Symbol.WOCHENENDE -> Icons.Outlined.Weekend
    Symbol.SPORT -> Icons.AutoMirrored.Outlined.DirectionsRun
    Symbol.MEDIZIN -> Icons.Outlined.Medication
    Symbol.FAMILIE -> Icons.Outlined.FamilyRestroom
    Symbol.LERNEN -> Icons.Outlined.School
    Symbol.URLAUB -> Icons.Outlined.BeachAccess
    Symbol.STERN -> Icons.Outlined.StarOutline
}

/** Zugleich der Name, unter dem eine Kategorie vorgeschlagen wird. */
private val Symbol.titel get() = when (this) {
    Symbol.ARBEIT -> "Arbeit"
    Symbol.SCHICHT -> "Schicht"
    Symbol.WOCHENENDE -> "Wochenende"
    Symbol.SPORT -> "Sport"
    Symbol.MEDIZIN -> "Medikamente"
    Symbol.FAMILIE -> "Familie"
    Symbol.LERNEN -> "Lernen"
    Symbol.URLAUB -> "Urlaub"
    Symbol.STERN -> "Stern"
}

/** Überschrift einer Kategorie. Der Schalter gilt für alle Wecker darin. */
@Composable
fun GruppenKopf(g: Gruppe, anzahl: Int, an: Boolean, modifier: Modifier, bearbeiten: () -> Unit, schalten: (Boolean) -> Unit) = Row(
    modifier.fillMaxWidth().padding(top = 14.dp).clip(KartenForm),
    verticalAlignment = Alignment.CenterVertically,
) {
    Row(
        Modifier.weight(1f).clip(KartenForm).clickable(onClickLabel = "Kategorie bearbeiten", onClick = bearbeiten)
            .padding(start = 22.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(g.symbol.bild, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                g.name,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (anzahl == 1) "1 Wecker" else "$anzahl Wecker",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Box(
        Modifier.clip(CircleShape).toggleable(an, role = Role.Switch, onValueChange = schalten)
            .semantics { contentDescription = "Alle Wecker in ${g.name}" }
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) { SchalterBild(an) }
}

@Composable
fun GruppenWahl(daten: Daten, gewaehlt: String?, schliessen: () -> Unit, waehlen: (String?) -> Unit) {
    fun anlegen(name: String, symbol: Symbol) {
        val g = Gruppe(UUID.randomUUID().toString(), name.trim().take(40), symbol)
        Speicher.aendern { it.copy(gruppen = it.gruppen + g) }
        waehlen(g.id)
    }
    var eigene by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = schliessen, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text("Kategorie", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
            Text(
                "Alle Wecker einer Kategorie lassen sich zusammen ein- und ausschalten.",
                Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Auswahl("Keine", null, gewaehlt == null) { waehlen(null) }
            daten.gruppen.forEach { g -> Auswahl(g.name, null, g.id == gewaehlt) { waehlen(g.id) } }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text("Neue Kategorie", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleSmall)
            FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                Symbol.entries.filter { s -> s != Symbol.STERN && daten.gruppen.none { it.name.equals(s.titel, ignoreCase = true) } }.forEach { s ->
                    SuggestionChip(
                        onClick = { anlegen(s.titel, s) },
                        label = { Text(s.titel) },
                        icon = { Icon(s.bild, null, Modifier.size(18.dp)) },
                    )
                }
            }
            Row(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Namensfeld(eigene, "Eigener Name", Modifier.weight(1f)) { eigene = it }
                Button(onClick = { anlegen(eigene, Symbol.STERN) }, enabled = eigene.isNotBlank()) { Text("Anlegen") }
            }
        }
    }
}

@Composable
fun GruppeBearbeiten(g: Gruppe, schliessen: () -> Unit) {
    val context = LocalContext.current
    var name by remember(g.id) { mutableStateOf(g.name) }
    var symbol by remember(g.id) { mutableStateOf(g.symbol) }
    fun speichern() {
        Speicher.aendern { d ->
            d.copy(gruppen = d.gruppen.map { if (it.id == g.id) it.copy(name = name.trim().ifEmpty { g.name }, symbol = symbol) else it })
        }
        schliessen()
    }
    ModalBottomSheet(onDismissRequest = ::speichern, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Kategorie", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Namensfeld(name, "Name", Modifier.fillMaxWidth()) { name = it }
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Symbol.entries.forEach { s ->
                    val an = s == symbol
                    Box(
                        Modifier.size(52.dp).clip(CircleShape)
                            .background(if (an) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                            .selectable(an, role = Role.RadioButton) { symbol = s }
                            .semantics { contentDescription = "Symbol ${s.titel}" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(s.bild, null, tint = if (an) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        // Die Wecker bleiben und sehen danach so aus wie vorher: Was aus war, bleibt aus.
                        Speicher.aendern { d ->
                            d.copy(
                                gruppen = d.gruppen.filter { it.id != g.id },
                                wecker = d.wecker.map { if (it.gruppeId == g.id) it.copy(gruppeId = null, aktiv = d.istAn(it)) else it },
                            )
                        }
                        Planer.allesPlanen(context)
                        schliessen()
                    },
                ) { Text("Auflösen") }
                Button(onClick = ::speichern) { Text("Fertig") }
            }
        }
    }
}

@Composable
private fun Namensfeld(text: String, name: String, modifier: Modifier, aendern: (String) -> Unit) = OutlinedTextField(
    text,
    { aendern(it.take(40)) },
    modifier,
    label = { Text(name) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
)
