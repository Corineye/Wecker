package de.corineye.wecker.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize

/** Der Inhalt, der unter Glasflächen durchscheint. Glas darf selbst nicht Teil davon sein. */
@Stable
class GlasGrund(val ebene: GraphicsLayer) {
    var ort by mutableStateOf(Offset.Zero)
}

val LocalGlasGrund = staticCompositionLocalOf<GlasGrund?> { null }

@Composable
fun rememberGlasGrund(): GlasGrund {
    val ebene = rememberGraphicsLayer()
    return remember(ebene) { GlasGrund(ebene) }
}

fun Modifier.glasGrund(g: GlasGrund) = this
    .onGloballyPositioned { g.ort = it.positionInRoot() }
    .drawWithContent {
        g.ebene.record { this@drawWithContent.drawContent() }
        drawLayer(g.ebene)
    }

/**
 * Glasfläche: Ab Android 12 mit echter Unschärfe des Inhalts dahinter, ab Android 13 zusätzlich mit
 * Lichtbrechung am Rand. Ältere Handys bekommen eine fast deckende Fläche, die genauso lesbar ist.
 */
@Composable
fun Modifier.glas(ecke: Dp, ton: Color = Color.Unspecified, grund: GlasGrund? = LocalGlasGrund.current): Modifier {
    val form = RoundedCornerShape(ecke)
    val dunkel = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val echt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && grund != null
    val flaeche = MaterialTheme.colorScheme.surfaceContainerLow
    val farbe = when {
        ton != Color.Unspecified -> ton
        echt -> if (dunkel) flaeche.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.50f)
        else -> flaeche.copy(alpha = 0.96f)
    }
    val ebene = rememberGraphicsLayer()
    val dichte = LocalDensity.current
    var ort by remember { mutableStateOf(Offset.Zero) }
    val glanz = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (dunkel) 0.42f else 0.95f),
        0.45f to Color.White.copy(alpha = if (dunkel) 0.06f else 0.25f),
        1f to Color.White.copy(alpha = if (dunkel) 0.22f else 0.70f),
    )
    return this
        .onGloballyPositioned { ort = it.positionInRoot() }
        // Auf weißen Karten hebt sich helles Glas nur durch diese feine Kante ab.
        .border(0.5.dp, Color.Black.copy(alpha = if (dunkel) 0f else 0.12f), form)
        .padding(0.5.dp)
        .clip(form)
        .drawBehind {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && grund != null && size.minDimension > 0f) {
                val versatz = grund.ort - ort
                ebene.record(size = size.toIntSize()) {
                    translate(versatz.x, versatz.y) { drawLayer(grund.ebene) }
                }
                ebene.renderEffect = glasEffekt(size.width, size.height, ecke, dichte).asComposeRenderEffect()
                drawLayer(ebene)
            }
            drawRect(farbe)
        }
        .border(1.dp, glanz, form)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun glasEffekt(breite: Float, hoehe: Float, ecke: Dp, dichte: Density): RenderEffect = with(dichte) {
    val weich = RenderEffect.createBlurEffect(10.dp.toPx(), 10.dp.toPx(), Shader.TileMode.CLAMP)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return weich
    return RenderEffect.createChainEffect(linse(breite, hoehe, ecke, dichte), weich)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun linse(breite: Float, hoehe: Float, ecke: Dp, dichte: Density): RenderEffect = with(dichte) {
    val shader = RuntimeShader(LINSE)
    shader.setFloatUniform("groesse", breite, hoehe)
    shader.setFloatUniform("ecke", minOf(ecke.toPx(), breite / 2, hoehe / 2))
    shader.setFloatUniform("rand", 16.dp.toPx())
    shader.setFloatUniform("staerke", 22.dp.toPx())
    RenderEffect.createRuntimeShaderEffect(shader, "inhalt")
}

/** Biegt das Bild zum Rand hin wie eine dicke Glaskante und verstärkt die Farben leicht. */
private const val LINSE = """
uniform shader inhalt;
uniform float2 groesse;
uniform float ecke;
uniform float rand;
uniform float staerke;

float abstand(float2 p) {
    float2 q = abs(p) - groesse * 0.5 + ecke;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - ecke;
}

half4 main(float2 ort) {
    float2 p = ort - groesse * 0.5;
    float t = clamp(1.0 + abstand(p) / rand, 0.0, 1.0);
    float2 steigung = float2(
        abstand(p + float2(1.0, 0.0)) - abstand(p - float2(1.0, 0.0)),
        abstand(p + float2(0.0, 1.0)) - abstand(p - float2(0.0, 1.0)));
    float2 richtung = steigung / max(length(steigung), 0.0001);
    float biegung = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    float2 ziel = clamp(ort - richtung * biegung * staerke, float2(0.5), groesse - 0.5);
    half4 f = inhalt.eval(ziel);
    half grau = dot(f.rgb, half3(0.299, 0.587, 0.114));
    f.rgb = clamp(mix(half3(grau), f.rgb, 1.35), 0.0, f.a);
    return f;
}
"""

/** Runder Glasknopf, wie er über dem Inhalt schwebt. */
@Composable
fun GlasKnopf(
    icon: ImageVector,
    beschreibung: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    groesse: Dp = 48.dp,
    ton: Color = Color.Unspecified,
    farbe: Color = MaterialTheme.colorScheme.onSurface,
) {
    val druck = remember { MutableInteractionSource() }
    val gedrueckt by druck.collectIsPressedAsState()
    val skala by federn(if (gedrueckt) 0.92f else 1f)
    Box(
        modifier.graphicsLayer {
            scaleX = skala
            scaleY = skala
        }.size(groesse).glas(groesse / 2, ton)
            .clickable(druck, ripple(), role = Role.Button, onClickLabel = beschreibung, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, beschreibung, Modifier.size(24.dp), tint = farbe) }
}

/** Ruhiger Farbschein, damit das Glas etwas zum Durchscheinen hat. */
@Composable
fun Modifier.farbschein(): Modifier {
    val s = MaterialTheme.colorScheme
    val dunkel = s.surface.luminance() < 0.5f
    val oben = s.primaryContainer.copy(alpha = if (dunkel) 0.20f else 0.42f)
    val unten = s.secondaryContainer.copy(alpha = if (dunkel) 0.22f else 0.38f)
    return drawBehind {
        drawRect(s.surface)
        val r = maxOf(size.width, size.height) * 0.6f
        drawRect(Brush.radialGradient(listOf(oben, Color.Transparent), Offset(size.width * 0.85f, 0f), r))
        drawRect(Brush.radialGradient(listOf(unten, Color.Transparent), Offset(0f, size.height), r))
    }
}
