package de.corineye.wecker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.KlingelActivity
import de.corineye.wecker.system.Planer
import de.corineye.wecker.ui.WeckerNavigation
import de.corineye.wecker.ui.WeckerThema
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var neuerWecker by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) neuerWecker = intent.action == NEUER_WECKER
        setContent {
            val daten by Speicher.daten.collectAsStateWithLifecycle()
            WeckerThema(daten.einstellungen) {
                WeckerNavigation(daten, neuerWecker) { neuerWecker = false }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                // Wer die App beim Klingeln öffnet, landet beim Ausschalten.
                Speicher.daten.map { it.klingelt.isNotEmpty() }.distinctUntilChanged().collect { klingelt ->
                    if (klingelt) startActivity(Intent(this@MainActivity, KlingelActivity::class.java))
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Sicherheitsnetz, falls Android die Termine oder den Dienst verloren hat.
        Ablauf.nachNeustart(this)
        Planer.allesPlanen(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == NEUER_WECKER) neuerWecker = true
    }

    companion object {
        const val NEUER_WECKER = "de.corineye.wecker.NEU"
    }
}
