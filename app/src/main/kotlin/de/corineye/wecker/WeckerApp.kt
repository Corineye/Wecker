package de.corineye.wecker

import android.app.Application
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.ereignisse.Ereignisse
import de.corineye.wecker.ereignisse.VerlaufEmpfaenger
import de.corineye.wecker.system.Meldungen

class WeckerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Speicher.starten(this)
        Meldungen.kanaeleAnlegen(this)
        Ereignisse.anmelden(VerlaufEmpfaenger)
        // Hier meldet sich später die Home-Assistant-Anbindung an, siehe docs/ha-anbindung.md.
    }
}
