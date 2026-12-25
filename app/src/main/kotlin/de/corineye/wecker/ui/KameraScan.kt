package de.corineye.wecker.ui

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.corineye.wecker.schluessel.CodeLeser
import de.corineye.wecker.schluessel.Gelesen
import de.corineye.wecker.system.Behebung
import de.corineye.wecker.system.Bereitschaft
import java.util.concurrent.Executors

/** Kamerabild mit Code-Erkennung. Kümmert sich auch um die Kamera-Erlaubnis. */
@Composable
fun KameraScan(modifier: Modifier = Modifier, gelesen: (Gelesen) -> Unit) {
    val context = LocalContext.current
    fun erlaubt() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var darf by remember { mutableStateOf(erlaubt()) }
    var abgelehnt by remember { mutableStateOf(false) }
    val fragen = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        darf = it
        abgelehnt = !it
    }
    LaunchedEffect(Unit) { if (!darf) fragen.launch(Manifest.permission.CAMERA) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { darf = erlaubt() }

    if (darf) {
        Kamerabild(modifier, gelesen)
    } else {
        Column(
            modifier.fillMaxSize().padding(32.dp),
            Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Text(
                "Zum Scannen braucht die App die Kamera. Bilder werden nur auf dem Handy ausgewertet und nie gespeichert.",
                textAlign = TextAlign.Center,
            )
            Button(onClick = {
                if (abgelehnt) Bereitschaft.einstellungenOeffnen(context, Behebung.KAMERA)
                else fragen.launch(Manifest.permission.CAMERA)
            }) { Text(if (abgelehnt) "Einstellungen öffnen" else "Kamera erlauben") }
        }
    }
}

@Composable
private fun Kamerabild(modifier: Modifier, gelesen: (Gelesen) -> Unit) {
    val context = LocalContext.current
    val besitzer = LocalLifecycleOwner.current
    val aktuell by rememberUpdatedState(gelesen)
    var kamera by remember { mutableStateOf<Camera?>(null) }
    var licht by remember { mutableStateOf(false) }
    var fehler by remember { mutableStateOf(false) }
    val vorschau = remember {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }

    DisposableEffect(besitzer) {
        val haupt = ContextCompat.getMainExecutor(context)
        val arbeiter = Executors.newSingleThreadExecutor()
        val leser = CodeLeser()
        var puffer = ByteArray(0)
        var anbieter: ProcessCameraProvider? = null
        var beendet = false

        val analyse = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(
                ResolutionSelector.Builder().setResolutionStrategy(
                    ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                ).build(),
            )
            .build()
        analyse.setAnalyzer(arbeiter) { bild ->
            bild.use {
                val ebene = it.planes[0]
                val daten = ebene.buffer
                // Der letzten Zeile fehlt oft das Auffüllen, deshalb fester Puffer in voller Größe.
                val groesse = ebene.rowStride * it.height
                if (puffer.size != groesse) puffer = ByteArray(groesse)
                daten.get(puffer, 0, minOf(daten.remaining(), groesse))
                leser.lesen(puffer, ebene.rowStride, it.width, it.height)?.let { g ->
                    haupt.execute { if (!beendet) aktuell(g) }
                }
            }
        }
        val zukunft = ProcessCameraProvider.getInstance(context)
        zukunft.addListener({
            if (beendet) return@addListener
            try {
                val p = zukunft.get()
                anbieter = p
                val wahl = if (p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }
                val bild = Preview.Builder().build().apply { surfaceProvider = vorschau.surfaceProvider }
                p.unbindAll()
                kamera = p.bindToLifecycle(besitzer, wahl, bild, analyse)
            } catch (e: Exception) {
                Log.e("Wecker", "Kamera lässt sich nicht öffnen", e)
                fehler = true
            }
        }, haupt)
        onDispose {
            beendet = true
            anbieter?.unbindAll()
            analyse.clearAnalyzer()
            arbeiter.shutdown()
        }
    }

    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (fehler) {
            Text("Die Kamera lässt sich gerade nicht öffnen.", Modifier.padding(32.dp), color = Color.White, textAlign = TextAlign.Center)
            return@Box
        }
        AndroidView({ vorschau }, Modifier.fillMaxSize())
        Box(
            Modifier
                .padding(32.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .aspectRatio(1.5f, matchHeightConstraintsFirst = false)
                .border(3.dp, Color.White, RoundedCornerShape(20.dp)),
        )
        if (kamera?.cameraInfo?.hasFlashUnit() == true) {
            FilledTonalIconToggleButton(
                checked = licht,
                onCheckedChange = {
                    licht = it
                    kamera?.cameraControl?.enableTorch(it)
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) {
                Icon(
                    if (licht) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
                    if (licht) "Licht ausschalten" else "Licht einschalten",
                )
            }
        }
    }
}
