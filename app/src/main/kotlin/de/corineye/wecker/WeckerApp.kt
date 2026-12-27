package de.corineye.wecker

import android.app.Application
import androidx.camera.camera2.Camera2Config
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraXConfig
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.ereignisse.Ereignisse
import de.corineye.wecker.ereignisse.VerlaufEmpfaenger
import de.corineye.wecker.system.Meldungen
import de.corineye.wecker.system.Schichten

class WeckerApp : Application(), CameraXConfig.Provider {
    override fun onCreate() {
        super.onCreate()
        Speicher.starten(this)
        Meldungen.kanaeleAnlegen(this)
        Ereignisse.anmelden(VerlaufEmpfaenger)
        // Falls die Kalender-App eine Änderung nicht melden konnte, wird der Plan bei jedem Start geholt.
        Schichten.holenDanach(this)
        // Hier meldet sich später die Home-Assistant-Anbindung an, siehe docs/ha-anbindung.md.
    }

    /** Nur die Rückkamera vorbereiten. So ist der Scanner morgens schneller bereit. */
    override fun getCameraXConfig(): CameraXConfig =
        CameraXConfig.Builder.fromConfig(Camera2Config.defaultConfig())
            .setAvailableCamerasLimiter(CameraSelector.DEFAULT_BACK_CAMERA)
            .build()
}
