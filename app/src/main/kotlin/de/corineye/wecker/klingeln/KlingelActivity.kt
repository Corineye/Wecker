package de.corineye.wecker.klingeln

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.ui.WeckerThema
import kotlinx.coroutines.flow.MutableStateFlow

/** Liegt beim Klingeln über dem Sperrbildschirm. */
class KlingelActivity : ComponentActivity() {
    /** Schlummernder Wecker, der vorzeitig ausgeschaltet werden soll. */
    private var ausSchlummer by mutableIntStateOf(-1)
    private var fertig by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ausSchlummer = intent.getIntExtra(SCHLUMMER_ID, -1)
        fertig = savedInstanceState?.getInt(FERTIG, -1)?.takeIf { it >= 0 }
        setContent {
            val daten by Speicher.daten.collectAsStateWithLifecycle()
            WeckerThema(daten.einstellungen) {
                KlingelAnzeige(
                    daten = daten,
                    ausSchlummer = ausSchlummer,
                    fertig = fertig,
                    schlummern = { id -> Ablauf.schlummern(this, id) },
                    ausschalten = { id ->
                        fertig = id
                        Ablauf.ausschalten(this, id)
                    },
                    wach = { id -> Ablauf.wach(this, id) },
                    entsperren = ::entsperren,
                    // Direkt nach dem Öffnen kann die Anzeige noch den alten Stand haben. Klingelt es oder steht
                    // eine Frage an, darf sie sich deshalb nicht selbst schließen.
                    schliessen = {
                        val d = Speicher.jetzt
                        if (d.klingelt.isEmpty() && d.wachFragen.none { it.bis != null }) finish()
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        sichtbar.value = true
    }

    override fun onResume() {
        super.onResume()
        if (Speicher.jetzt.klingelt.isNotEmpty() && !KlingelDienst.laeuft) KlingelDienst.starten(this)
    }

    override fun onStop() {
        super.onStop()
        Leise.loslassen()
        sichtbar.value = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        fertig = null
        ausSchlummer = intent.getIntExtra(SCHLUMMER_ID, -1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(FERTIG, fertig ?: -1)
    }

    /** Beim Klingeln machen die Lautstärketasten den Wecker nicht leiser. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?) = lautstaerkeSperren(keyCode) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent?) = lautstaerkeSperren(keyCode) || super.onKeyUp(keyCode, event)

    private fun lautstaerkeSperren(taste: Int) =
        (taste == KeyEvent.KEYCODE_VOLUME_DOWN || taste == KeyEvent.KEYCODE_VOLUME_UP) && Speicher.jetzt.klingelt.isNotEmpty()

    private fun entsperren(danach: () -> Unit) {
        val sperre = getSystemService(KeyguardManager::class.java)
        if (!sperre.isKeyguardLocked) return danach()
        sperre.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = danach()
            },
        )
    }

    companion object {
        /** Ist der Klingelbildschirm zu sehen, soll keine Mitteilung darüber aufklappen. */
        val sichtbar = MutableStateFlow(false)

        private const val SCHLUMMER_ID = "schlummer_id"
        private const val FERTIG = "fertig"

        fun schlummernBeenden(context: Context, id: Int): Intent =
            Intent(context, KlingelActivity::class.java)
                .putExtra(SCHLUMMER_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
