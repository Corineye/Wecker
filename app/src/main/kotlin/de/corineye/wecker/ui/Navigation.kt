package de.corineye.wecker.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.KlingelActivity
import de.corineye.wecker.system.Planer
import kotlinx.coroutines.launch

private fun NavController.zu(ziel: String) = navigate(ziel) { launchSingleTop = true }

/** Doppeltes Tippen auf „Zurück“ darf nicht auch noch die Startseite schließen. */
private fun NavController.zurueck() {
    if (currentDestination?.route != "start") popBackStack()
}

@Composable
fun WeckerNavigation(daten: Daten, neuerWecker: Boolean, neuerWeckerGeoeffnet: () -> Unit) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val hinweise = remember { SnackbarHostState() }
    val bereich = rememberCoroutineScope()

    fun melden(text: String) {
        bereich.launch {
            hinweise.currentSnackbarData?.dismiss()
            hinweise.showSnackbar(text)
        }
    }

    fun klingeltIn(w: Wecker) {
        val jetzt = System.currentTimeMillis()
        melden("Klingelt in ${Termin.dauerText(jetzt, Termin.naechster(w, jetzt))}")
    }

    LaunchedEffect(neuerWecker) {
        if (neuerWecker) {
            nav.zu("bearbeiten/0")
            neuerWeckerGeoeffnet()
        }
    }

    NavHost(
        nav,
        startDestination = "start",
        modifier = Modifier.background(MaterialTheme.colorScheme.surface),
        enterTransition = { slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(200)) },
        exitTransition = { fadeOut(tween(120)) },
        popEnterTransition = { fadeIn(tween(200)) },
        popExitTransition = { slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(160)) },
    ) {
        composable("start") {
            StartSeite(
                daten,
                hinweise,
                neu = { nav.zu("bearbeiten/0") },
                oeffnen = { w ->
                    // Während des Schlummerns sind Änderungen gesperrt, sonst ließe sich der Code umgehen.
                    if (daten.schlummert.any { it.weckerId == w.id }) {
                        context.startActivity(KlingelActivity.schlummernBeenden(context, w.id))
                    } else {
                        nav.zu("bearbeiten/${w.id}")
                    }
                },
                schalten = { w, an ->
                    val neu = w.copy(aktiv = an, ueberspringenBis = 0)
                    Speicher.aendern { d -> d.mitWecker(w.id) { neu } }
                    Planer.neuPlanen(context, w.id)
                    if (an) klingeltIn(neu)
                },
                einstellungen = { nav.zu("einstellungen") },
                pruefen = { nav.zu("zuverlaessig") },
            )
        }
        composable("bearbeiten/{id}", listOf(navArgument("id") { type = NavType.IntType })) { eintrag ->
            val id = eintrag.arguments?.getInt("id") ?: 0
            BearbeitenSeite(
                daten,
                id,
                zurueck = { nav.zurueck() },
                speichern = { w, probe ->
                    val d = Speicher.aendern { d ->
                        if (w.id == 0) d.copy(wecker = d.wecker + w.copy(id = d.naechsteId())) else d.mitWecker(w.id) { w }
                    }
                    val gespeichert = if (w.id == 0) d.wecker.last() else w
                    Planer.neuPlanen(context, gespeichert.id)
                    nav.zurueck()
                    if (probe) Ablauf.probe(context, gespeichert.id) else if (gespeichert.aktiv) klingeltIn(gespeichert)
                },
                loeschen = { w ->
                    Speicher.aendern { d -> d.copy(wecker = d.wecker.filter { it.id != w.id }) }
                    Planer.neuPlanen(context, w.id)
                    nav.zurueck()
                    bereich.launch {
                        hinweise.currentSnackbarData?.dismiss()
                        val r = hinweise.showSnackbar("Wecker gelöscht", "Rückgängig", duration = SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) {
                            Speicher.aendern { d ->
                                // Die Nummer kann inzwischen neu vergeben sein.
                                val frei = if (d.wecker(w.id) == null) w else w.copy(id = d.naechsteId())
                                d.copy(wecker = d.wecker + frei)
                            }
                            Planer.allesPlanen(context)
                        }
                    }
                },
            )
        }
        composable("einstellungen") {
            EinstellungenSeite(
                daten,
                zurueck = { nav.zurueck() },
                oeffnen = { nav.zu(it) },
            )
        }
        composable("zuverlaessig") { ZuverlaessigSeite(daten) { nav.zurueck() } }
        composable("schluessel") { SchluesselSeite(daten) { nav.zurueck() } }
        composable("verlauf") { VerlaufSeite(daten) { nav.zurueck() } }
    }
}
