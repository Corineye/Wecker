package de.corineye.wecker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val RUNDEN = 1000

/** Uhrzeit zum Drehen. Antippen der Mitte öffnet die Eingabe mit Tasten. */
@Composable
fun Zeitrad(stunde: Int, minute: Int, ist24: Boolean, aendern: (Int, Int) -> Unit, tippen: () -> Unit) {
    val h by rememberUpdatedState(stunde)
    val m by rememberUpdatedState(minute)
    // Feste Höhe in dp, damit große Schrift das Rad nicht sprengt.
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        Arrangement.Center,
        Alignment.CenterVertically,
    ) {
        Rad("Stunde", if (ist24) stunde else stunde % 12, if (ist24) 24 else 12, { if (ist24) "%02d".format(it) else "${if (it == 0) 12 else it}" }, tippen) {
            aendern(if (ist24) it else it + if (h >= 12) 12 else 0, m)
        }
        Text(
            ":",
            Modifier.padding(horizontal = 6.dp).padding(bottom = 8.dp).clearAndSetSemantics {},
            style = radStil(),
        )
        Rad("Minute", minute, 60, { "%02d".format(it) }, tippen) { aendern(h, it) }
        if (!ist24) {
            Column(Modifier.padding(start = 16.dp), Arrangement.spacedBy(6.dp)) {
                listOf("AM" to 0, "PM" to 12).forEach { (name, plus) ->
                    val an = (stunde >= 12) == (plus == 12)
                    Box(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (an) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .selectable(an, role = Role.RadioButton) { aendern(h % 12 + plus, m) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(
                            name,
                            color = if (an) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun radStil() = with(LocalDensity.current) {
    Ziffern.copy(fontSize = 62.dp.toSp(), lineHeight = 72.dp.toSp(), color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Rad(name: String, wert: Int, anzahl: Int, text: (Int) -> String, tippen: () -> Unit, aendern: (Int) -> Unit) {
    val zeile = 72.dp
    val zeilePx = with(LocalDensity.current) { zeile.toPx() }
    // Das erste sichtbare Element steht oben, gewählt ist das mittlere darunter.
    val liste = rememberLazyListState(anzahl * RUNDEN / 2 + wert - 1)
    val haptik = LocalHapticFeedback.current
    val bereich = rememberCoroutineScope()
    val gewaehlt by rememberUpdatedState(wert)
    val melden by rememberUpdatedState(aendern)
    val mitte by remember(zeilePx) {
        derivedStateOf { liste.firstVisibleItemIndex + 1 + (liste.firstVisibleItemScrollOffset / zeilePx).roundToInt() }
    }
    LaunchedEffect(liste) {
        snapshotFlow { mitte }.drop(1).distinctUntilChanged().collect {
            haptik.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            if (it % anzahl != gewaehlt) melden(it % anzahl)
        }
    }
    // Von außen geändert, z. B. über die Tastatur.
    LaunchedEffect(wert) {
        if (!liste.isScrollInProgress && mitte % anzahl != wert) liste.scrollToItem(mitte - mitte % anzahl + wert - 1)
    }
    LazyColumn(
        Modifier.width(92.dp).height(zeile * 3)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, 0.3f to Color.Black, 0.7f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            }
            .clearAndSetSemantics {
                contentDescription = name
                stateDescription = text(wert)
                progressBarRangeInfo = ProgressBarRangeInfo(wert.toFloat(), 0f..(anzahl - 1f), anzahl - 2)
                setProgress { ziel ->
                    melden(ziel.roundToInt().coerceIn(0, anzahl - 1))
                    true
                }
                onClick("Uhrzeit eintippen") {
                    tippen()
                    true
                }
            },
        liste,
        flingBehavior = rememberSnapFlingBehavior(liste),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(anzahl * RUNDEN) { i ->
            Box(
                Modifier.fillMaxWidth().height(zeile).clickable(null, null) {
                    if (i == mitte) tippen() else bereich.launch { liste.animateScrollToItem(i - 1) }
                }.graphicsLayer {
                    val abstand = abs(i - liste.firstVisibleItemIndex - 1 - liste.firstVisibleItemScrollOffset / zeilePx).coerceAtMost(1.5f)
                    val skala = 1f - abstand * 0.32f
                    scaleX = skala
                    scaleY = skala
                    alpha = 1f - abstand * 0.62f
                },
                contentAlignment = Alignment.Center,
            ) { Text(text(i % anzahl), style = radStil(), maxLines = 1, softWrap = false) }
        }
    }
}
