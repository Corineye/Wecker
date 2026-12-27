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
import de.corineye.wecker.daten.SchluesselArt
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

    fun klingeltIn(id: Int) {
        val d = Speicher.jetzt
        val w = d.wecker(id) ?: return
        val jetzt = System.currentTimeMillis()
        val zeit = Termin.naechster(w, jetzt, d.schichtplan)
        melden(if (zeit == null) "Klingelt, sobald die Schicht im Plan steht" else "Klingelt in ${Termin.dauerText(jetzt, zeit)}")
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
            HauptSeite(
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
                    Speicher.aendern { it.geschaltet(w.id, an) }
                    Planer.neuPlanen(context, w.id)
                    if (an) klingeltIn(w.id)
                },
                gruppeSchalten = { g, an ->
                    Speicher.aendern { it.gruppeGeschaltet(g.id, an) }
                    Planer.allesPlanen(context)
                    val anzahl = Speicher.jetzt.let { d -> d.wecker.count { it.gruppeId == g.id && d.istAn(it) } }
                    melden(
                        when {
                            !an -> "${g.name}: alle Wecker aus"
                            anzahl == 1 -> "${g.name}: 1 Wecker an"
                            else -> "${g.name}: $anzahl Wecker an"
                        },
                    )
                },
                seite = { nav.zu(it) },
            )
        }
        composable(
            "bearbeiten/{id}?schicht={schicht}",
            listOf(
                navArgument("id") { type = NavType.IntType },
                navArgument("schicht") {
                    type = NavType.StringType
                    nullable = true
                },
            ),
        ) { eintrag ->
            val id = eintrag.arguments?.getInt("id") ?: 0
            BearbeitenSeite(
                daten,
                id,
                schicht = eintrag.arguments?.getString("schicht"),
                zurueck = { nav.zurueck() },
                speichern = { w, probe ->
                    val d = Speicher.aendern { d ->
                        if (w.id == 0) d.copy(wecker = d.wecker + w.copy(id = d.naechsteId())) else d.mitWecker(w.id) { w }
                    }
                    val gespeichert = if (w.id == 0) d.wecker.last() else w
                    // „Speichern“ stellt den Wecker, auch wenn seine Kategorie gerade aus ist.
                    Speicher.aendern { alt ->
                        val an = if (gespeichert.aktiv && !alt.istAn(gespeichert)) {
                            alt.geschaltet(gespeichert.id, an = true).mitWecker(gespeichert.id) { gespeichert }
                        } else {
                            alt
                        }
                        an.ohneLeereGruppen()
                    }
                    Planer.neuPlanen(context, gespeichert.id)
                    nav.zurueck()
                    if (probe) Ablauf.probe(context, gespeichert.id) else if (gespeichert.aktiv) klingeltIn(gespeichert.id)
                },
                loeschen = { w ->
                    val gruppe = daten.gruppe(w.gruppeId)
                    Speicher.aendern { d -> d.copy(wecker = d.wecker.filter { it.id != w.id }).ohneLeereGruppen() }
                    Planer.neuPlanen(context, w.id)
                    nav.zurueck()
                    bereich.launch {
                        hinweise.currentSnackbarData?.dismiss()
                        val r = hinweise.showSnackbar("Wecker gelöscht", "Rückgängig", duration = SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) {
                            Speicher.aendern { d ->
                                // Die Nummer kann inzwischen neu vergeben sein.
                                val frei = if (d.wecker(w.id) == null) w else w.copy(id = d.naechsteId())
                                d.copy(
                                    wecker = d.wecker + frei,
                                    gruppen = if (gruppe != null && d.gruppe(gruppe.id) == null) d.gruppen + gruppe else d.gruppen,
                                )
                            }
                            Planer.allesPlanen(context)
                        }
                    }
                },
            )
        }
        composable("neu/{art}") { eintrag ->
            val art = SchluesselArt.valueOf(eintrag.arguments?.getString("art") ?: SchluesselArt.CODE.name)
            SchluesselNeu(art, daten, abbrechen = { nav.zurueck() }, fertig = { nav.zurueck() })
        }
        composable("schichten") { SchichtenSeite(daten, { nav.zu(it) }) { nav.zurueck() } }
        composable("zuverlaessig") { ZuverlaessigSeite(daten) { nav.zurueck() } }
        composable("verlauf") { VerlaufSeite(daten) { nav.zurueck() } }
    }
}
