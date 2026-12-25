package de.corineye.wecker.ui

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Uhrzeit in der Schreibweise des Handys, bei 12 Stunden mit getrenntem AM/PM. */
data class Uhrzeit(val stunde: String, val minute: String, val zusatz: String?) {
    val text get() = "$stunde:$minute"
    val gesprochen get() = if (zusatz == null) "$text Uhr" else "$text $zusatz"
}

@Composable
fun uhrzeit(stunde: Int, minute: Int): Uhrzeit = uhrzeit(stunde, minute, DateFormat.is24HourFormat(LocalContext.current))

fun uhrzeit(stunde: Int, minute: Int, ist24: Boolean): Uhrzeit {
    val t = LocalTime.of(stunde, minute)
    val min = t.format(DateTimeFormatter.ofPattern("mm"))
    if (ist24) return Uhrzeit(t.format(DateTimeFormatter.ofPattern("HH")), min, null)
    return Uhrzeit(t.format(DateTimeFormatter.ofPattern("h")), min, if (stunde < 12) "AM" else "PM")
}

/** Läuft zur vollen Minute weiter. */
@Composable
fun jetztMinute(): Long {
    var jetzt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000 + 20)
            jetzt = System.currentTimeMillis()
        }
    }
    return jetzt
}

/** Hält Text und Regler auf Tablets und quer gehaltenen Handys in lesbarer Breite. */
@Composable
fun SchmaleSpalte(modifier: Modifier = Modifier, inhalt: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth()) { inhalt() }
    }
}

@Composable
fun ZurueckLeiste(titel: String, zurueck: () -> Unit) = TopAppBar(
    title = { Text(titel) },
    navigationIcon = {
        IconButton(onClick = zurueck) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
    },
)

@Composable
fun Abschnitt(titel: String) = Text(
    titel,
    Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 4.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

val ZeilenRand = PaddingValues(horizontal = 24.dp, vertical = 12.dp)

@Composable
fun Zeile(
    titel: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    icon: ImageVector? = null,
    iconFarbe: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
    rechts: (@Composable () -> Unit)? = null,
) = Row(
    modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .heightIn(min = 56.dp)
        .padding(ZeilenRand),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(24.dp), tint = iconFarbe)
        Spacer(Modifier.width(20.dp))
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(titel, style = MaterialTheme.typography.bodyLarge)
        if (text != null) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (rechts != null) {
        Spacer(Modifier.width(16.dp))
        rechts()
    }
}

@Composable
fun SchalterZeile(titel: String, an: Boolean, text: String? = null, icon: ImageVector? = null, aendern: (Boolean) -> Unit) =
    Zeile(
        titel,
        Modifier.toggleable(an, role = Role.Switch, onValueChange = aendern),
        text,
        icon,
        rechts = { Switch(an, onCheckedChange = null) },
    )
