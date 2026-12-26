package de.corineye.wecker.ui

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.corineye.wecker.R
import de.corineye.wecker.daten.Design
import de.corineye.wecker.daten.Einstellungen

/** Nur für Uhrzeiten. Alles andere nutzt die Schrift des Handys. */
private val Barlow = FontFamily(
    Font(R.font.barlow_light, FontWeight.Light),
    Font(R.font.barlow_medium, FontWeight.Medium),
)

val Ziffern = TextStyle(
    fontFamily = Barlow,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.5).sp,
)

// Eigene Farben: ein klassischer Reisewecker in Schwarz, Weiß und einem gelben Zeiger.
private val Hell = lightColorScheme(
    primary = Color(0xFF1D1E20),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFC91F),
    onPrimaryContainer = Color(0xFF231A00),
    secondary = Color(0xFF5B5D61),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE28A),
    onSecondaryContainer = Color(0xFF241A00),
    tertiary = Color(0xFF7A5900),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE4E5E7),
    onTertiaryContainer = Color(0xFF1D1E20),
    background = Color(0xFFF0F0F2),
    onBackground = Color(0xFF17181A),
    surface = Color(0xFFF0F0F2),
    onSurface = Color(0xFF17181A),
    surfaceVariant = Color(0xFFE4E4E1),
    onSurfaceVariant = Color(0xFF55575B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEFEFEC),
    surfaceContainerHigh = Color(0xFFE9E9E6),
    surfaceContainerHighest = Color(0xFFE2E2DF),
    outline = Color(0xFF7B7D81),
    outlineVariant = Color(0xFFD3D3CF),
)

private val Dunkel = darkColorScheme(
    primary = Color(0xFFFFC91F),
    onPrimary = Color(0xFF241A00),
    primaryContainer = Color(0xFFFFC91F),
    onPrimaryContainer = Color(0xFF231A00),
    secondary = Color(0xFFC4C6CA),
    onSecondary = Color(0xFF2B2D30),
    secondaryContainer = Color(0xFF4A3B00),
    onSecondaryContainer = Color(0xFFFFE28A),
    tertiary = Color(0xFFE9C25A),
    onTertiary = Color(0xFF3C2E00),
    tertiaryContainer = Color(0xFF303236),
    onTertiaryContainer = Color(0xFFE6E7E9),
    background = Color(0xFF0B0C0E),
    onBackground = Color(0xFFECEDEE),
    surface = Color(0xFF0B0C0E),
    onSurface = Color(0xFFECEDEE),
    surfaceVariant = Color(0xFF3A3C40),
    onSurfaceVariant = Color(0xFFB0B3B8),
    surfaceContainerLowest = Color(0xFF0C0D0E),
    surfaceContainerLow = Color(0xFF191A1D),
    surfaceContainer = Color(0xFF1E1F22),
    surfaceContainerHigh = Color(0xFF282A2D),
    surfaceContainerHighest = Color(0xFF333538),
    outline = Color(0xFF8C8F94),
    outlineVariant = Color(0xFF3A3C40),
)

@Composable
fun WeckerThema(e: Einstellungen, inhalt: @Composable () -> Unit) {
    val dunkel = when (e.design) {
        Design.SYSTEM -> isSystemInDarkTheme()
        Design.HELL -> false
        Design.DUNKEL -> true
    }
    val context = LocalContext.current
    val farben = when {
        e.handyFarben && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dunkel) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dunkel -> Dunkel
        else -> Hell
    }
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, dunkel) {
        val leisten = if (dunkel) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, 0x66000000)
        }
        activity?.enableEdgeToEdge(leisten, leisten)
    }
    MaterialTheme(colorScheme = farben, content = inhalt)
}
