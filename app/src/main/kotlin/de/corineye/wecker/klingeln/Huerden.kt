package de.corineye.wecker.klingeln

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.corineye.wecker.daten.Huerde
import de.corineye.wecker.ui.Ziffern
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

val Huerde.titel get() = when (this) {
    Huerde.KEINE -> "Keine Aufgabe"
    Huerde.RECHNEN -> "Rechnen"
    Huerde.MERKEN -> "Reihenfolge merken"
    Huerde.ABTIPPEN -> "Satz abtippen"
    Huerde.SCHUETTELN -> "Handy schütteln"
    Huerde.GEHEN -> "Ein paar Schritte gehen"
    Huerde.WAAGE -> "Kugel balancieren"
    Huerde.LICHT -> "Licht anmachen"
}

val Huerde.bild: ImageVector get() = when (this) {
    Huerde.KEINE -> Icons.Outlined.Swipe
    Huerde.RECHNEN -> Icons.Outlined.Calculate
    Huerde.MERKEN -> Icons.Outlined.GridView
    Huerde.ABTIPPEN -> Icons.Outlined.Keyboard
    Huerde.SCHUETTELN -> Icons.Outlined.Vibration
    Huerde.GEHEN -> Icons.AutoMirrored.Outlined.DirectionsWalk
    Huerde.WAAGE -> Icons.Outlined.Adjust
    Huerde.LICHT -> Icons.Outlined.LightMode
}

private fun stufe(stufe: Int, leicht: Int, mittel: Int, schwer: Int) = when (stufe) {
    1 -> leicht
    2 -> mittel
    else -> schwer
}

/** Wie viel zu tun ist: Aufgaben, Felder, Sätze, Schütteln, Schritte, Sekunden oder Lux. */
fun Huerde.menge(stufe: Int): Int = when (this) {
    Huerde.KEINE -> 0
    Huerde.RECHNEN -> stufe(stufe, 3, 3, 5)
    Huerde.MERKEN -> stufe(stufe, 4, 5, 7)
    Huerde.ABTIPPEN -> stufe(stufe, 1, 2, 3)
    Huerde.SCHUETTELN -> stufe(stufe, 15, 30, 60)
    Huerde.GEHEN -> stufe(stufe, 15, 30, 60)
    Huerde.WAAGE -> stufe(stufe, 5, 10, 20)
    Huerde.LICHT -> stufe(stufe, 30, 80, 200)
}

fun Huerde.beschreibung(stufe: Int): String {
    val n = menge(stufe)
    return when (this) {
        Huerde.KEINE -> ""
        Huerde.RECHNEN -> "$n Aufgaben wie ${stufe(stufe, 0, 1, 2).let { listOf("34 + 27", "7 × 8 + 15", "14 × 6 + 37")[it] }}"
        Huerde.MERKEN -> "$n Felder in der richtigen Reihenfolge antippen"
        Huerde.ABTIPPEN -> if (n == 1) "Einen Satz fehlerfrei schreiben" else "$n Sätze fehlerfrei schreiben"
        Huerde.SCHUETTELN -> "$n-mal kräftig schütteln"
        Huerde.GEHEN -> "$n Schritte mit dem Handy in der Hand"
        Huerde.WAAGE -> "Kugel $n Sekunden im wandernden Kreis halten"
        Huerde.LICHT -> stufe(stufe, 0, 1, 2).let {
            listOf("Kleine Lampe genügt", "Zimmerlicht an oder Vorhang auf", "Richtig hell, am besten ans Fenster")[it]
        }
    }
}

private fun Huerde.sensor() = when (this) {
    Huerde.SCHUETTELN, Huerde.GEHEN, Huerde.WAAGE -> Sensor.TYPE_ACCELEROMETER
    Huerde.LICHT -> Sensor.TYPE_LIGHT
    else -> null
}

/** Nicht jedes Handy hat jeden Sensor. */
fun Huerde.moeglich(context: Context): Boolean {
    val typ = sensor() ?: return true
    return context.getSystemService(SensorManager::class.java).getDefaultSensor(typ) != null
}

/** Eine Aufgabe, danach geht der Wecker aus. Bis dahin klingelt es weiter, die erste Zeit leiser. */
@Composable
fun HuerdeLoesen(huerde: Huerde, stufe: Int, geschafft: () -> Unit, zurueck: () -> Unit, notausgang: () -> Unit) {
    DisposableEffect(Unit) {
        KlingelDienst.scannerOffen = true
        onDispose { KlingelDienst.scannerOffen = false }
    }
    val haptik = LocalHapticFeedback.current
    val menge = huerde.menge(stufe)
    val fertig = {
        haptik.performHapticFeedback(HapticFeedbackType.Confirm)
        geschafft()
    }
    // Rechnen ist selbst schon der Notausgang für alles andere.
    val ausweg = if (huerde == Huerde.RECHNEN) null else notausgang
    when (huerde) {
        Huerde.KEINE -> LaunchedEffect(Unit) { geschafft() }
        Huerde.RECHNEN -> Rechnen("Rechne dich wach", menge, stufe, vonVorn = false, fertig, zurueck)
        Huerde.MERKEN -> Merken(menge, fertig, zurueck, ausweg)
        Huerde.ABTIPPEN -> Abtippen(menge, fertig, zurueck, ausweg)
        Huerde.SCHUETTELN -> Bewegen("Kräftig schütteln!", "-mal", menge, fertig, zurueck, ausweg, remember { SchuettelZaehler() }.let { z ->
            { w, t ->
                z.messen(w[0], w[1], w[2], t)
                z.anzahl
            }
        })
        Huerde.GEHEN -> Bewegen("Lauf ein paar Schritte", " Schritte", menge, fertig, zurueck, ausweg, remember { SchrittZaehler() }.let { z ->
            { w, t ->
                z.messen(w[0], w[1], w[2], t)
                z.anzahl
            }
        })
        Huerde.WAAGE -> Waage(menge, fertig, zurueck, ausweg)
        Huerde.LICHT -> Licht(menge, fertig, zurueck, ausweg)
    }
}

/** Mühsamer Ausweg, falls Code, Tag oder Sensor nicht zur Hand sind. Dabei klingelt es normal weiter. */
@Composable
fun Notausgang(geschafft: () -> Unit, zurueck: () -> Unit) =
    Rechnen("Trotzdem ausschalten", NOTAUSGANG_AUFGABEN, stufe = 1, vonVorn = true, geschafft, zurueck)

private const val NOTAUSGANG_AUFGABEN = 6

@Composable
private fun Seite(
    titel: String,
    text: String,
    zurueck: () -> Unit,
    notausgang: (() -> Unit)?,
    fehler: Boolean = false,
    inhalt: @Composable ColumnScope.() -> Unit,
) = Column(
    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
    Arrangement.spacedBy(20.dp),
    Alignment.CenterHorizontally,
) {
    Text(titel, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(
        text,
        color = if (fehler) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    inhalt()
    Row(Modifier.widthIn(max = 480.dp).fillMaxWidth(), Arrangement.SpaceBetween) {
        TextButton(onClick = zurueck) { Text("Zurück") }
        if (notausgang != null) TextButton(onClick = notausgang) { Text("Klappt nicht?") }
    }
}

private fun rechenaufgabe(stufe: Int): Pair<String, Int> = when (stufe) {
    1 -> (Random.nextInt(23, 90) to Random.nextInt(13, 90)).let { (a, b) -> "$a + $b" to a + b }
    2 -> Triple(Random.nextInt(4, 10), Random.nextInt(6, 10), Random.nextInt(11, 40))
        .let { (a, b, c) -> "$a × $b + $c" to a * b + c }
    else -> Triple(Random.nextInt(12, 20), Random.nextInt(4, 10), Random.nextInt(23, 90))
        .let { (a, b, c) -> "$a × $b + $c" to a * b + c }
}

@Composable
private fun Rechnen(titel: String, anzahl: Int, stufe: Int, vonVorn: Boolean, geschafft: () -> Unit, zurueck: () -> Unit) {
    var richtig by rememberSaveable { mutableIntStateOf(0) }
    var aufgabe by rememberSaveable { mutableStateOf(rechenaufgabe(stufe)) }
    var eingabe by rememberSaveable { mutableStateOf("") }
    var falsch by remember { mutableStateOf(false) }
    val fokus = remember { FocusRequester() }
    LaunchedEffect(Unit) { fokus.requestFocus() }

    val pruefen = {
        falsch = eingabe.toIntOrNull() != aufgabe.second
        // Beim Notausgang lohnt sich Raten nicht.
        richtig = if (!falsch) richtig + 1 else if (vonVorn) 0 else richtig
        eingabe = ""
        aufgabe = rechenaufgabe(stufe)
        if (richtig >= anzahl) geschafft()
    }
    val stand = "Geschafft: $richtig von $anzahl"
    Seite(
        titel,
        when {
            falsch -> if (vonVorn) "Falsch, noch mal von vorn." else "Falsch, hier kommt eine andere. $stand"
            vonVorn -> "Löse $anzahl Aufgaben hintereinander. $stand"
            else -> stand
        },
        zurueck,
        notausgang = null,
        fehler = falsch,
    ) {
        Text(aufgabe.first, style = Ziffern.copy(fontSize = MaterialTheme.typography.displayMedium.fontSize), textAlign = TextAlign.Center)
        OutlinedTextField(
            eingabe,
            { eingabe = it.filter(Char::isDigit).take(3) },
            Modifier.width(160.dp).focusRequester(fokus),
            textStyle = Ziffern.copy(
                fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                textAlign = TextAlign.Center,
                color = LocalContentColor.current,
            ),
            singleLine = true,
            label = { Text("Ergebnis") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (eingabe.isNotEmpty()) pruefen() }),
        )
        Button(onClick = pruefen, enabled = eingabe.isNotEmpty()) { Text("Prüfen") }
    }
}

private val Feldfarben = listOf(Color(0xFFE5484D), Color(0xFF3E8BFF), Color(0xFFFFC91F), Color(0xFF30A46C))

/** Vier Felder leuchten nacheinander auf und werden danach in derselben Reihenfolge angetippt. */
@Composable
private fun Merken(laenge: Int, geschafft: () -> Unit, zurueck: () -> Unit, notausgang: (() -> Unit)?) {
    var runde by remember { mutableIntStateOf(0) }
    val folge = remember(runde) { List(laenge) { Random.nextInt(4) } }
    var leuchtet by remember { mutableIntStateOf(-1) }
    var zeigt by remember { mutableStateOf(true) }
    var stelle by remember(runde) { mutableIntStateOf(0) }
    var falsch by remember { mutableStateOf(false) }
    val haptik = LocalHapticFeedback.current
    LaunchedEffect(runde) {
        zeigt = true
        delay(900)
        folge.forEach {
            leuchtet = it
            delay(520)
            leuchtet = -1
            delay(180)
        }
        zeigt = false
        falsch = false
    }
    Seite(
        "Merk dir die Reihenfolge",
        when {
            falsch -> "Das war das falsche Feld. Hier kommt eine neue Reihenfolge."
            zeigt -> "Schau genau hin"
            else -> "Jetzt du: $stelle von $laenge"
        },
        zurueck,
        notausgang,
        fehler = falsch,
    ) {
        Column(Modifier.widthIn(max = 340.dp).fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            for (reihe in 0..1) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (spalte in 0..1) {
                        val feld = reihe * 2 + spalte
                        Box(
                            Modifier.weight(1f).aspectRatio(1.15f).clip(RoundedCornerShape(28.dp))
                                .background(Feldfarben[feld].copy(alpha = if (leuchtet == feld) 1f else if (zeigt) 0.22f else 0.6f))
                                .clickable(enabled = !zeigt, role = Role.Button) {
                                    if (feld == folge[stelle]) {
                                        haptik.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        stelle++
                                        if (stelle == laenge) geschafft()
                                    } else {
                                        haptik.performHapticFeedback(HapticFeedbackType.Reject)
                                        falsch = true
                                        zeigt = true
                                        runde++
                                    }
                                }
                                .semantics { contentDescription = "Feld ${feld + 1}" + if (leuchtet == feld) ", leuchtet" else "" },
                        )
                    }
                }
            }
        }
    }
}

private val Saetze = listOf(
    "Heute stehe ich beim ersten Klingeln auf",
    "Der frühe Vogel darf den Wurm behalten",
    "Kaffee gibt es nur für wache Menschen",
    "Mein Bett und ich machen jetzt eine Pause",
    "Sieben Schneeschaufeln stehen schief im Schuppen",
    "Zwischen Kissen und Decke liegt kein Frühstück",
    "Ich bin wach und das ist auch gut so",
    "Zehn zahme Ziegen ziehen zum Zoo",
    "Draußen wartet ein ziemlich guter Tag",
)

/** Groß- und Kleinschreibung, Satzzeichen und doppelte Leerzeichen zählen nicht. */
internal fun gleicherSatz(a: String, b: String): Boolean {
    fun glatt(s: String) = s.lowercase().filter { it.isLetter() || it == ' ' }.split(' ').filter { it.isNotEmpty() }
    return glatt(a) == glatt(b)
}

@Composable
private fun Abtippen(anzahl: Int, geschafft: () -> Unit, zurueck: () -> Unit, notausgang: (() -> Unit)?) {
    val saetze = rememberSaveable { Saetze.shuffled().take(anzahl) }
    var nummer by rememberSaveable { mutableIntStateOf(0) }
    var eingabe by rememberSaveable { mutableStateOf("") }
    var falsch by remember { mutableStateOf(false) }
    val fokus = remember { FocusRequester() }
    LaunchedEffect(Unit) { fokus.requestFocus() }
    val satz = saetze[nummer.coerceAtMost(anzahl - 1)]
    val pruefen = {
        falsch = !gleicherSatz(eingabe, satz)
        if (!falsch) {
            eingabe = ""
            nummer++
            if (nummer >= anzahl) geschafft()
        }
    }
    Seite(
        "Schreib den Satz ab",
        if (falsch) "Da stimmt noch etwas nicht." else "Satz ${min(nummer + 1, anzahl)} von $anzahl",
        zurueck,
        notausgang,
        fehler = falsch,
    ) {
        Text(satz, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        OutlinedTextField(
            eingabe,
            {
                eingabe = it.take(120)
                falsch = false
            },
            Modifier.widthIn(max = 480.dp).fillMaxWidth().focusRequester(fokus),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { pruefen() }),
        )
        Button(onClick = pruefen, enabled = eingabe.isNotBlank()) { Text("Prüfen") }
    }
}

@Composable
private fun Sensorwerte(typ: Int, empfangen: (FloatArray, Long) -> Unit) {
    val manager = LocalContext.current.getSystemService(SensorManager::class.java)
    val aktuell by rememberUpdatedState(empfangen)
    DisposableEffect(typ) {
        val hoerer = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) = aktuell(e.values, e.timestamp / 1_000_000)
            override fun onAccuracyChanged(s: Sensor?, genauigkeit: Int) = Unit
        }
        manager.getDefaultSensor(typ)?.let { manager.registerListener(hoerer, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { manager.unregisterListener(hoerer) }
    }
}

@Composable
private fun Fortschritt(teil: Float, text: String) = Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(
        { teil.coerceIn(0f, 1f) },
        Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.primary,
        strokeWidth = 14.dp,
        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    )
    Text(text, style = Ziffern.copy(fontSize = MaterialTheme.typography.displayLarge.fontSize))
}

@Composable
private fun Bewegen(
    titel: String,
    einheit: String,
    menge: Int,
    geschafft: () -> Unit,
    zurueck: () -> Unit,
    notausgang: (() -> Unit)?,
    zaehlen: (FloatArray, Long) -> Int,
) {
    var anzahl by remember { mutableIntStateOf(0) }
    Sensorwerte(Sensor.TYPE_ACCELEROMETER) { w, t ->
        if (anzahl < menge) {
            anzahl = zaehlen(w, t)
            if (anzahl >= menge) geschafft()
        }
    }
    Seite(titel, "Noch ${(menge - anzahl).coerceAtLeast(0)}$einheit", zurueck, notausgang) {
        Fortschritt(anzahl / menge.toFloat(), "$anzahl")
    }
}

/** Kugel durch Neigen im Kreis halten. Der Kreis wandert, damit Hinlegen auf den Nachttisch nicht reicht. */
@Composable
private fun Waage(sekunden: Int, geschafft: () -> Unit, zurueck: () -> Unit, notausgang: (() -> Unit)?) {
    var x by remember { mutableFloatStateOf(1f) }
    var y by remember { mutableFloatStateOf(1f) }
    var ruhig by remember { mutableFloatStateOf(0f) }
    var fertig by remember { mutableStateOf(false) }
    var ziel by remember { mutableStateOf(Offset(KREISWEG, 0f)) }
    val uhr = remember { longArrayOf(0) }
    Sensorwerte(Sensor.TYPE_ACCELEROMETER) { w, t ->
        val schritt = if (uhr[0] == 0L) 0f else ((t - uhr[0]) / 1000f).coerceIn(0f, 0.2f)
        uhr[0] = t
        x += (w[0] / 9.81f - x) * 0.15f
        y += (w[1] / 9.81f - y) * 0.15f
        val winkel = t % 1_000_000 / 1000f * 0.6f
        ziel = Offset(cos(winkel), sin(winkel)) * KREISWEG
        // Die Kugel rollt dorthin, wo das Handy tiefer liegt.
        val drin = w[2] > 0 && hypot(-x - ziel.x, y - ziel.y) < KREIS
        ruhig = if (drin) ruhig + schritt else (ruhig - schritt * 2).coerceAtLeast(0f)
        if (ruhig >= sekunden && !fertig) {
            fertig = true
            geschafft()
        }
    }
    val s = MaterialTheme.colorScheme
    val rest = (sekunden - ruhig).coerceAtLeast(0f)
    Seite("Balanciere die Kugel", "Halte sie noch ${ceil(rest).toInt()} Sekunden im Kreis", zurueck, notausgang) {
        Canvas(Modifier.size(260.dp)) {
            val radius = size.minDimension / 2
            drawCircle(s.onSurface.copy(alpha = 0.08f))
            drawCircle(s.primary, KREIS * radius * 2.6f, center + ziel * (radius * 2.6f), style = Stroke(3.dp.toPx()))
            drawArc(
                s.primary,
                -90f,
                360f * (ruhig / sekunden).coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(6.dp.toPx(), 6.dp.toPx()),
                size = Size(size.width - 12.dp.toPx(), size.height - 12.dp.toPx()),
                style = Stroke(12.dp.toPx()),
            )
            val weite = hypot(x, y).coerceAtLeast(0.001f)
            val auslenkung = min(weite * 2.6f, 0.8f) / weite * radius
            drawCircle(s.primaryContainer, 18.dp.toPx(), center + Offset(-x * auslenkung, y * auslenkung))
        }
    }
}

private const val KREISWEG = 0.15f
private const val KREIS = 0.10f

@Composable
private fun Licht(ziel: Int, geschafft: () -> Unit, zurueck: () -> Unit, notausgang: (() -> Unit)?) {
    var lux by remember { mutableFloatStateOf(0f) }
    var fertig by remember { mutableStateOf(false) }
    Sensorwerte(Sensor.TYPE_LIGHT) { w, _ -> lux = w[0] }
    val hell = lux >= ziel
    // Lichtsensoren melden sich nur bei Änderungen, deshalb läuft die Zeit hier getrennt.
    LaunchedEffect(hell) {
        if (hell && !fertig) {
            delay(2500)
            fertig = true
            geschafft()
        }
    }
    Seite(
        "Mach das Licht an",
        if (hell) "Hell genug, einen Moment noch" else "Oder zieh den Vorhang auf. Halte das Display zum Licht.",
        zurueck,
        notausgang,
    ) {
        Fortschritt(lux / ziel, "${(lux / ziel * 100).toInt().coerceAtMost(100)} %")
    }
}
