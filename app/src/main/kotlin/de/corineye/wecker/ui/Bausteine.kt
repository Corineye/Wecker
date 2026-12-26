package de.corineye.wecker.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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
fun SchmaleSpalte(modifier: Modifier = Modifier, inhalt: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth(), content = inhalt)
    }
}

/**
 * Grundgerüst jeder Seite: Der Inhalt läuft über den ganzen Bildschirm, Knöpfe schweben als Glas darüber.
 * [inhalt] bekommt die Ränder, die unter Statusleiste und Knöpfen frei bleiben müssen.
 */
@Composable
fun GlasSeite(
    oben: (@Composable RowScope.() -> Unit)? = null,
    unten: (@Composable BoxScope.() -> Unit)? = null,
    untenHoehe: Dp = 88.dp,
    obenHoehe: Dp = 72.dp,
    inhalt: @Composable (PaddingValues) -> Unit,
) {
    val grund = rememberGlasGrund()
    val rand = WindowInsets.safeDrawing.asPaddingValues()
    val oberkante = rand.calculateTopPadding()
    val richtung = LocalLayoutDirection.current
    val seiten = PaddingValues(
        start = rand.calculateStartPadding(richtung),
        end = rand.calculateEndPadding(richtung),
        top = oberkante + if (oben != null) obenHoehe else 8.dp,
        bottom = rand.calculateBottomPadding() + if (unten != null) untenHoehe else 24.dp,
    )
    val flaeche = MaterialTheme.colorScheme.surface
    CompositionLocalProvider(LocalGlasGrund provides grund, LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().glasGrund(grund).farbschein()) { inhalt(seiten) }
            // Uhrzeit und Akku bleiben lesbar, wenn Text darunter durchläuft.
            Box(
                Modifier.fillMaxWidth().height(oberkante + 12.dp).background(
                    Brush.verticalGradient(listOf(flaeche.copy(alpha = 0.92f), flaeche.copy(alpha = 0f))),
                ),
            )
            if (oben != null) {
                Row(
                    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    Arrangement.SpaceBetween,
                    Alignment.CenterVertically,
                    oben,
                )
            }
            if (unten != null) {
                // Der Inhalt läuft unter der Glasleiste aus, statt an ihrer Unterkante wieder scharf aufzutauchen.
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(rand.calculateBottomPadding() + 56.dp).background(
                        Brush.verticalGradient(0f to flaeche.copy(alpha = 0f), 0.7f to flaeche.copy(alpha = 0.94f)),
                    ),
                )
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.BottomCenter,
                    content = unten,
                )
            }
        }
    }
}

/** Unterseite mit Zurück-Knopf und großer Überschrift. */
@Composable
fun UnterSeite(titel: String, zurueck: () -> Unit, inhalt: @Composable ColumnScope.() -> Unit) = GlasSeite(
    oben = { GlasKnopf(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück", zurueck) },
) { rand ->
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(rand)) {
        SchmaleSpalte {
            Ueberschrift(titel)
            inhalt()
        }
    }
}

@Composable
fun Ueberschrift(titel: String) = Text(
    titel,
    Modifier.padding(start = 28.dp, end = 28.dp, top = 12.dp, bottom = 16.dp).semantics { heading() },
    style = MaterialTheme.typography.headlineLarge,
    fontWeight = FontWeight.SemiBold,
)

@Composable
fun Abschnitt(titel: String) = Text(
    titel,
    Modifier.padding(start = 28.dp, end = 28.dp, top = 22.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
fun kartenFarbe(): Color {
    val s = MaterialTheme.colorScheme
    return if (s.surface.luminance() < 0.5f) s.surfaceContainerHigh.copy(alpha = 0.72f) else s.surfaceContainerLowest.copy(alpha = 0.82f)
}

val KartenForm = RoundedCornerShape(28.dp)

/** Fasst zusammengehörige Zeilen in einer runden Karte zusammen. */
@Composable
fun Karte(modifier: Modifier = Modifier, inhalt: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(KartenForm).background(kartenFarbe()).padding(vertical = 6.dp),
    content = inhalt,
)

@Composable
fun Trenner() = HorizontalDivider(
    Modifier.padding(horizontal = 22.dp),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
)

val ZeilenRand = PaddingValues(horizontal = 22.dp, vertical = 12.dp)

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
        Spacer(Modifier.width(18.dp))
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
        rechts = { SchalterBild(an) },
    )

/** Schalter mit weißem Knopf. Bedient wird er von der Fläche, die ihn umgibt. */
@Composable
fun SchalterBild(an: Boolean, modifier: Modifier = Modifier) {
    val lage by federn(if (an) 1f else 0f)
    val s = MaterialTheme.colorScheme
    val bahn = lerp(s.outline.copy(alpha = 0.55f), s.primary, lage.coerceIn(0f, 1f))
    val knopf = if (an) s.onPrimary else Color.White
    Box(modifier.size(54.dp, 32.dp).background(bahn, CircleShape).padding(4.dp)) {
        Box(Modifier.offset { IntOffset((lage * 22.dp.toPx()).roundToInt(), 0) }.size(24.dp).background(knopf, CircleShape))
    }
}

/** Schieberegler mit runder weißer Kappe, passend zum Schalter. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Regler(wert: Float, aendern: (Float) -> Unit, bereich: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    Slider(
        wert,
        aendern,
        modifier,
        valueRange = bereich,
        thumb = { Box(Modifier.size(26.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape)) },
        track = {
            val teil = (wert - bereich.start) / (bereich.endInclusive - bereich.start)
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                val rund = CornerRadius(size.height / 2)
                val rechts = layoutDirection == LayoutDirection.Rtl
                drawRoundRect(s.onSurface.copy(alpha = 0.14f), cornerRadius = rund)
                val breite = size.width * teil
                drawRoundRect(s.primary, Offset(if (rechts) size.width - breite else 0f, 0f), Size(breite, size.height), rund)
            }
        },
    )
}

/** Federnde Bewegung ohne Überschwingen, überall dieselbe. */
@Composable
fun federn(ziel: Float) = animateFloatAsState(
    ziel,
    spring(dampingRatio = 0.85f, stiffness = 500f),
    label = "federn",
)
