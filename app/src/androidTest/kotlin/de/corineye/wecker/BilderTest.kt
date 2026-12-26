package de.corineye.wecker

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Design
import de.corineye.wecker.daten.Einstellungen
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.KlingelDienst
import de.corineye.wecker.schluessel.Gelesen
import de.corineye.wecker.schluessel.Pruefwert
import de.corineye.wecker.system.Planer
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
                    Wecker(2, 6, 45, setOf(1, 3, 5), aktiv = false, name = "Laufen vor der Arbeit", schluesselId = kaffee.id),
                    Wecker(3, 9, 30, setOf(6, 7)),
                    Wecker(4, 13, 0, name = "Mittagsschlaf vorbei"),
                ),
            )
        }
        Planer.allesPlanen(context)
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
    }
}
