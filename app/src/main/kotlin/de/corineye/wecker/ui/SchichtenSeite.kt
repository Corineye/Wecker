package de.corineye.wecker.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Huerde
import de.corineye.wecker.daten.SchichtArt
import de.corineye.wecker.daten.Schichtplan
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.beschreibung
import de.corineye.wecker.klingeln.moeglich
import de.corineye.wecker.klingeln.titel
import de.corineye.wecker.system.Meldungen
import de.corineye.wecker.system.Schichten
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun zeit(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)

fun schichtText(a: SchichtArt) = if (a.von != null && a.bis != null) "${a.name}, ${zeit(a.von)} bis ${zeit(a.bis)}" else a.name

fun wachText(minuten: Int) = when (minuten) {
    0 -> "Aus"
    else -> "$minuten Minuten nach dem Ausschalten"
}

/** Für jede Schichtart eine Weckzeit. An freien Tagen bleibt es still. */
@Composable
fun SchichtenSeite(daten: Daten, seite: (String) -> Unit, zurueck: () -> Unit) {
    val context = LocalContext.current
    val plan = daten.schichtplan
    val jetzt = jetztMinute()
    LaunchedEffect(Unit) { Schichten.holenDanach(context) }
    val leise = MaterialTheme.colorScheme.onSurfaceVariant
    UnterSeite("Schichtwecker", zurueck) {
        if (plan.arten.isEmpty()) {
            Text(
                if (Schichten.kalenderDa(context)) {
                    "Die Kalender-App hat noch keinen Schichtplan geschickt. Öffne sie einmal und schau unter „Schichten“ nach, ob dein Plan dort steht."
                } else {
                    "Dafür brauchst du die Kalender-App ab Version 1.10. Sie gibt deinen Schichtplan direkt auf dem Handy weiter, ohne Internet."
                },
                Modifier.padding(horizontal = 28.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = leise,
            )
            return@UnterSeite
        }
        Text(
            "Lege für jede Schicht eine Weckzeit fest. An freien Tagen bleibt es still, und Änderungen im Kalender gelten sofort.",
            Modifier.padding(horizontal = 28.dp).padding(bottom = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = leise,
        )
        Karte {
            plan.arten.forEachIndexed { i, a ->
                if (i > 0) Trenner()
                Zeile(schichtText(a), rechts = { Farbpunkt(a) })
                daten.wecker.filter { it.schichtId == a.id }.sortedBy { it.minuteDesTages }.forEach { w ->
                    val an = daten.istAn(w)
                    Zeile(
                        uhrzeit(w.stunde, w.minute).gesprochen + if (Termin.amVortag(w, plan)) " am Vorabend" else "",
                        text = if (an) Termin.naechster(w, jetzt, plan)?.let { "Nächstes Mal: ${tagText(it, jetzt)}" } ?: "Zurzeit nicht im Plan" else "Ausgeschaltet",
                        icon = Icons.Outlined.Alarm,
                        // Beim Schlummern sind Änderungen gesperrt, sonst ließe sich der Code umgehen.
                        onClick = { if (daten.schlummert.none { it.weckerId == w.id }) seite("bearbeiten/${w.id}") },
                    )
                }
                Zeile(
                    "Wecker für ${a.name}",
                    icon = Icons.Outlined.Add,
                    onClick = { seite("bearbeiten/0?schicht=${Uri.encode(a.id)}") },
                )
            }
        }
        Naechste(daten, jetzt)
        val letzter = plan.tage.keys.maxOrNull()?.let(LocalDate::parse)
        Text(
            listOfNotNull(
                plan.person.takeIf { it.isNotBlank() }?.let { "Plan von $it." },
                letzter?.let { "Eingetragen bis ${it.format(DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMAN))}." },
                "Zuletzt geholt: ${tagText(plan.geholt, jetzt)}, ${Meldungen.uhrzeit(context, plan.geholt)}.",
            ).joinToString(" "),
            Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = leise,
        )
    }
}

/** Die nächsten Weckzeiten nach Plan, damit man sieht, was passieren wird. */
@Composable
private fun Naechste(daten: Daten, jetzt: Long) {
    val plan = daten.schichtplan
    val wecker = daten.wecker.filter { it.schichtId != null && daten.istAn(it) }
    val termine = remember(daten, jetzt) {
        wecker.flatMap { w -> generateSequence(Termin.naechster(w, jetzt, plan)) { Termin.naechster(w, it, plan) }.take(7).map { w to it } }
            .sortedBy { it.second }.take(7)
    }
    if (termine.isEmpty()) return
    val context = LocalContext.current
    Abschnitt("So wird geweckt")
    Karte {
        termine.forEachIndexed { i, (w: Wecker, t) ->
            if (i > 0) Trenner()
            Zeile(
                tagText(t, jetzt),
                text = plan.art(w.schichtId)?.name,
                rechts = { Text(Meldungen.uhrzeit(context, t), style = MaterialTheme.typography.bodyLarge) },
            )
        }
    }
}

@Composable
private fun Farbpunkt(a: SchichtArt) {
    val farbe = remember(a.farbe) { runCatching { Color(a.farbe.toColorInt()) }.getOrNull() } ?: return
    Box(Modifier.size(14.dp).background(farbe, CircleShape))
}

@Composable
fun SchichtWahl(plan: Schichtplan, gewaehlt: String?, schliessen: () -> Unit, waehlen: (String?) -> Unit) =
    ModalBottomSheet(onDismissRequest = schliessen) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text("An welchen Schichten?", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
            Auswahl("Nicht nach Schichtplan", null, gewaehlt == null) { waehlen(null) }
            plan.arten.forEach { a -> Auswahl(schichtText(a), null, a.id == gewaehlt) { waehlen(a.id) } }
        }
    }

@Composable
fun WachWahl(gewaehlt: Int, schliessen: () -> Unit, waehlen: (Int) -> Unit) = ModalBottomSheet(onDismissRequest = schliessen) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text("Nachfragen, ob du wach bist", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
        Text(
            "Nach dem Ausschalten fragt die App noch einmal nach. Antwortest du nicht innerhalb von 2 Minuten, klingelt es wieder.",
            Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf(0, 3, 5, 10, 15).forEach { m -> Auswahl(if (m == 0) "Aus" else "Nach $m Minuten", null, m == gewaehlt) { waehlen(m) } }
    }
}

@Composable
fun HuerdeWahl(w: Wecker, schliessen: () -> Unit, aendern: (Wecker) -> Unit) {
    val context = LocalContext.current
    val moegliche = remember { Huerde.entries.filter { it.moeglich(context) } }
    ModalBottomSheet(onDismissRequest = schliessen, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text("Aufgabe zum Ausschalten", Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
            if (w.schluesselId != null) {
                Text(
                    "Kommt zusätzlich, nachdem der Code gelesen wurde.",
                    Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (w.huerde != Huerde.KEINE) {
                Umschalter(listOf("Leicht", "Mittel", "Schwer"), w.stufe - 1) { aendern(w.copy(stufe = it + 1)) }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(Modifier.padding(horizontal = 24.dp))
            }
            moegliche.forEach { h ->
                Auswahl(h.titel, h.beschreibung(w.stufe).ifEmpty { null }, h == w.huerde) { aendern(w.copy(huerde = h)) }
            }
        }
    }
}
