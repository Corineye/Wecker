package de.corineye.wecker

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.withTranslation
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Design
import de.corineye.wecker.daten.Einstellungen
import de.corineye.wecker.daten.Gruppe
import de.corineye.wecker.daten.Huerde
import de.corineye.wecker.daten.SchichtArt
import de.corineye.wecker.daten.Schichtplan
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Symbol
import de.corineye.wecker.daten.Termin
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.KlingelActivity
import de.corineye.wecker.klingeln.KlingelDienst
import de.corineye.wecker.klingeln.titel
import de.corineye.wecker.schluessel.Gelesen
import de.corineye.wecker.schluessel.Pruefwert
import de.corineye.wecker.system.Planer
import de.corineye.wecker.widget.NaechsterWidget
import de.corineye.wecker.widget.auslassen
import java.io.File
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** Geht jede Seite auf mehreren Handygrößen durch und fotografiert sie. */
@RunWith(AndroidJUnit4::class)
class BilderTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val geraet = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    private data class Form(val name: String, val groesse: String, val dichte: Int, val schrift: String, val dunkel: Boolean, val farben: Boolean)

    private fun shell(s: String) = geraet.executeShellCommand(s)

    private fun foto(name: String) {
        Thread.sleep(900)
        shell("screencap -p /data/local/tmp/bilder/$name.png")
    }

    private fun tippen(was: androidx.test.uiautomator.BySelector) {
        repeat(3) {
            val o = geraet.wait(Until.findObject(was), 8000)
            assertNotNull("Nicht gefunden: $was", o)
            try {
                return o.click()
            } catch (_: StaleObjectException) {
                // Die Seite hat sich zwischen Finden und Tippen neu aufgebaut.
            }
        }
        error("Lässt sich nicht antippen: $was")
    }

    @After
    fun zuruecksetzen() {
        Speicher.aendern { Daten() }
        Planer.allesPlanen(context)
        shell("wm size reset")
        shell("wm density reset")
        shell("settings put system font_scale 1.0")
        shell("cmd uimode night no")
    }

    private fun demo(f: Form) {
        val zahnpasta = Pruefwert.anlegen("Zahnpasta im Bad", Gelesen(SchluesselArt.CODE, "1", "Strichcode"))
        val kaffee = Pruefwert.anlegen("Kaffeemaschine", Gelesen(SchluesselArt.NFC, "2", "NFC-Tag"))
        Speicher.aendern {
            Daten(
                einstellungen = Einstellungen(Design.SYSTEM, f.farben),
                schluessel = listOf(zahnpasta, kaffee),
                wecker = listOf(
                    Wecker(1, 5, 15, setOf(1, 2, 3, 4, 5), name = "Frühschicht", schluesselId = zahnpasta.id, aufgabe = "Medikamente nehmen, dann Kaffee kochen"),
                    Wecker(2, 6, 45, setOf(1, 3, 5), aktiv = false, name = "Laufen vor der Arbeit", schluesselId = kaffee.id, huerde = Huerde.GEHEN, gruppeId = "sport"),
                    Wecker(3, 9, 30, setOf(6, 7), gruppeId = "we"),
                    Wecker(5, 4, 30, schichtId = "f", name = "Früh", huerde = Huerde.RECHNEN, gruppeId = "schicht"),
                    Wecker(6, 12, 30, schichtId = "s", name = "Spät", gruppeId = "schicht"),
                    Wecker(4, 13, 0, name = "Mittagsschlaf vorbei"),
                ),
                gruppen = listOf(
                    Gruppe("schicht", "Schicht", Symbol.SCHICHT),
                    Gruppe("we", "Wochenende", Symbol.WOCHENENDE),
                    Gruppe("sport", "Sport", Symbol.SPORT),
                ),
                schichtplan = Schichtplan(
                    person = "Corin",
                    geholt = System.currentTimeMillis(),
                    arten = listOf(
                        SchichtArt("f", "Früh", 360, 840, "#ff9f0a"),
                        SchichtArt("s", "Spät", 840, 1320, "#5e5ce6"),
                        SchichtArt("u", "Urlaub", farbe = "#34c759"),
                    ),
                    tage = (1L..20L).associate { "${LocalDate.now().plusDays(it)}" to if (it % 7 < 2) "u" else if (it / 7 % 2 == 0L) "f" else "s" },
                ),
            )
        }
        Planer.allesPlanen(context)
    }

    private fun aufgabenBilder() = Huerde.entries.filter { it != Huerde.KEINE }.forEach { h ->
        Speicher.aendern { d -> d.copy(wecker = d.wecker.filter { it.id != 9 } + Wecker(9, name = "Test", huerde = h)) }
        Ablauf.probe(context, 9)
        context.startActivity(Intent(context, KlingelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        tippen(By.text(h.titel))
        Thread.sleep(700)
        foto("aufgabe-${h.name.lowercase()}")
        Ablauf.ausschalten(context, 9)
        while (KlingelDienst.laeuft) Thread.sleep(100)
        while (KlingelActivity.sichtbar.value) Thread.sleep(100)
        Thread.sleep(700)
        Speicher.aendern { d -> d.copy(wecker = d.wecker.filter { it.id != 9 }) }
    }

    /** Zeichnet das Widget so, wie es ein Startbildschirm tut, in drei Größen und mit beiden Knöpfen. */
    private fun widgetBild(name: String) {
        val jetzt = System.currentTimeMillis()
        val d = Speicher.jetzt
        val (w, zeit) = Termin.naechsterRegulaer(d, jetzt)!!
        val faelle = listOf(
            Triple(d, 270, 74),
            Triple(d.auslassen(w.id, zeit, jetzt), 270, 74),
            Triple(d.auslassen(w.id, zeit, jetzt), 180, 70),
            Triple(d, 330, 150),
            Triple(Daten(), 270, 74),
        )
        val dichte = context.resources.displayMetrics.density
        val bild = Bitmap.createBitmap((350 * dichte).toInt(), (560 * dichte).toInt(), Bitmap.Config.ARGB_8888)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val flaeche = Canvas(bild)
            flaeche.drawColor(Color.rgb(96, 125, 139))
            var y = 10 * dichte
            faelle.forEach { (daten, breite, hoehe) ->
                val v = NaechsterWidget.bauen(context, daten, jetzt).apply(context, FrameLayout(context))
                val b = (breite * dichte).toInt()
                val h = (hoehe * dichte).toInt()
                repeat(2) {
                    v.measure(View.MeasureSpec.makeMeasureSpec(b, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                    v.layout(0, 0, b, h)
                }
                flaeche.withTranslation(10 * dichte, y) { v.draw(this) }
                y += h + 12 * dichte
            }
        }
        val datei = File(context.getExternalFilesDir(null), "$name.png")
        datei.outputStream().use { bild.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shell("cp ${datei.path} /data/local/tmp/bilder/$name.png")
    }

    @Test
    fun alleSeiten() {
        shell("mkdir -p /data/local/tmp/bilder")
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("pm grant ${context.packageName} android.permission.CAMERA")
        geraet.wakeUp()
        shell("wm dismiss-keyguard")
        listOf(
            Form("s24-hell", "1080x2340", 450, "1.0", dunkel = false, farben = false),
            Form("s24-dunkel", "1080x2340", 450, "1.0", dunkel = true, farben = false),
            Form("s24-farben", "1080x2340", 450, "1.0", dunkel = true, farben = true),
            Form("klein-grosseschrift", "720x1280", 320, "1.5", dunkel = false, farben = false),
            Form("quer", "2340x1080", 450, "1.0", dunkel = true, farben = false),
            Form("tablet", "1600x2560", 320, "1.0", dunkel = false, farben = false),
        ).forEach { f ->
            shell("wm size ${f.groesse}")
            shell("wm density ${f.dichte}")
            shell("settings put system font_scale ${f.schrift}")
            shell("cmd uimode night ${if (f.dunkel) "yes" else "no"}")
            demo(f)
            Thread.sleep(1500)
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
            tippen(By.text("Optionen"))
            foto("${f.name}-6-optionen")
            tippen(By.text("Wecker"))
            Thread.sleep(500)
            foto("${f.name}-1-start")

            tippen(By.textContains("05:15"))
            foto("${f.name}-2-bearbeiten")
            tippen(By.desc("Minute"))
            foto("${f.name}-3-uhr")
            geraet.pressBack()
            Thread.sleep(400)
            geraet.pressBack()
            Thread.sleep(400)

            Ablauf.probe(context, 1)
            geraet.wait(Until.findObject(By.text("Zahnpasta im Bad")), 8000)
            Thread.sleep(700)
            foto("${f.name}-4-klingelt-code")
            Ablauf.ausschalten(context, 1)
            Thread.sleep(700)
            Ablauf.probe(context, 4)
            geraet.wait(Until.findObject(By.desc("Ausschalten")), 8000)
            Thread.sleep(700)
            foto("${f.name}-5-klingelt")
            Ablauf.ausschalten(context, 4)
            while (KlingelDienst.laeuft) Thread.sleep(100)
        }
        Speicher.aendern { Daten(einstellungen = Einstellungen(handyFarben = false)) }
        shell("wm size 1080x2340")
        shell("wm density 450")
        shell("settings put system font_scale 1.0")
        shell("cmd uimode night no")
        Thread.sleep(1500)
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        geraet.wait(Until.findObject(By.text("Noch kein Wecker")), 8000)
        foto("leer")
        demo(Form("", "", 0, "", dunkel = false, farben = false))
        Thread.sleep(500)
        tippen(By.text("Codes"))
        foto("codes")
        tippen(By.text("Optionen"))
        tippen(By.text("Zuverlässigkeit prüfen"))
        foto("zuverlaessigkeit")
        geraet.pressBack()
        tippen(By.text("Wecker"))
        geraet.swipe(540, 1700, 540, 900, 30)
        foto("gerollt")
        geraet.swipe(540, 1700, 540, 500, 30)
        tippen(By.text("Sport"))
        foto("kategorie")
        geraet.pressBack()
        repeat(3) { geraet.swipe(540, 900, 540, 1900, 20) }
        tippen(By.textContains("05:15"))
        tippen(By.text("Ausschalten"))
        foto("womit-ausschalten")
        geraet.pressBack()
        geraet.swipe(540, 1700, 540, 700, 30)
        foto("bearbeiten-unten")
        geraet.swipe(540, 900, 540, 1700, 30)
        tippen(By.text("Ausschalten"))
        tippen(By.text("Strichcode oder QR-Code scannen"))
        Thread.sleep(4000)
        foto("neuer-code")

        demo(Form("", "", 0, "", dunkel = false, farben = false))
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        widgetBild("widget-hell")
        tippen(By.text("Optionen"))
        tippen(By.text("Schichtwecker"))
        foto("schichten")
        tippen(By.text("Wecker für Urlaub"))
        foto("schicht-neu")
        geraet.swipe(540, 1700, 540, 700, 30)
        tippen(By.text("Aufgabe zum Ausschalten"))
        foto("aufgabe-wahl")
        geraet.pressBack()
        tippen(By.text("Kategorie"))
        foto("kategorie-wahl")
        geraet.pressBack()
        aufgabenBilder()
        shell("cmd uimode night yes")
        Thread.sleep(1500)
        widgetBild("widget-dunkel")
    }
}
