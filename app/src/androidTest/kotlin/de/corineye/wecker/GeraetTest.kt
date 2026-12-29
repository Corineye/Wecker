package de.corineye.wecker

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Einstellungen
import de.corineye.wecker.daten.EreignisArt
import de.corineye.wecker.daten.Gruppe
import de.corineye.wecker.daten.Huerde
import de.corineye.wecker.daten.SchichtArt
import de.corineye.wecker.daten.Schichtplan
import de.corineye.wecker.daten.SchluesselArt
import de.corineye.wecker.daten.Speicher
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.KlingelActivity
import de.corineye.wecker.klingeln.KlingelDienst
import de.corineye.wecker.schluessel.Gelesen
import de.corineye.wecker.schluessel.Pruefwert
import de.corineye.wecker.system.Meldungen
import de.corineye.wecker.system.Planer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.concurrent.thread

/** Lässt den Wecker auf einem echten Android klingeln, über den echten AlarmManager. */
@RunWith(AndroidJUnit4::class)
class GeraetTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val geraet = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val audio = context.getSystemService(AudioManager::class.java)

    @Before
    fun vorbereiten() {
        geraet.executeShellCommand("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        geraet.executeShellCommand("pm grant ${context.packageName} android.permission.CAMERA")
        leeren()
        geraet.wakeUp()
        geraet.executeShellCommand("wm dismiss-keyguard")
        geraet.pressHome()
    }

    @After
    fun leeren() {
        Speicher.aendern { Daten(einstellungen = Einstellungen()) }
        // Auch bei Android nichts zurücklassen, weder vom Bildertest noch von einem gescheiterten Test.
        (1..20).forEach {
            Planer.neuPlanen(context, it)
            Planer.schlummerAbmelden(context, it)
        }
        warten("Dienst endet") { !KlingelDienst.laeuft }
    }

    private fun warten(was: String, sekunden: Int = 15, bis: () -> Boolean) {
        val ende = System.currentTimeMillis() + sekunden * 1000
        while (!bis()) {
            assertTrue("Zeit abgelaufen: $was", System.currentTimeMillis() < ende)
            Thread.sleep(100)
        }
    }

    /** Stellt einen Wecker auf die nächste volle Minute, die noch mindestens 8 s entfernt ist. */
    private fun stellen(w: Wecker): Wecker {
        val t = LocalTime.now().plusSeconds(8).plusMinutes(1)
        val fertig = w.copy(stunde = t.hour, minute = t.minute)
        Speicher.aendern { it.copy(wecker = it.wecker + fertig) }
        Planer.allesPlanen(context)
        return fertig
    }

    private fun wecktonLaeuft() =
        audio.activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM }

    private fun foto(name: String) {
        geraet.executeShellCommand("mkdir -p /data/local/tmp/bilder")
        geraet.executeShellCommand("screencap -p /data/local/tmp/bilder/$name.png")
    }

    private fun tippen(was: BySelector) {
        repeat(3) {
            val o = geraet.wait(Until.findObject(was), 10_000)
            assertNotNull("Nicht gefunden: $was", o)
            try {
                return o.click()
            } catch (_: StaleObjectException) {
                // Die Seite hat sich zwischen Finden und Tippen neu aufgebaut.
            }
        }
        error("Lässt sich nicht antippen: $was")
    }

    private fun sehen(text: String, sekunden: Long = 10) =
        assertNotNull("„$text“ ist nicht zu sehen", geraet.wait(Until.findObject(By.textContains(text)), sekunden * 1000))

    @Test
    fun klingeltPuenktlichBeiDunklemBildschirm() {
        val vorher = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        val w = stellen(Wecker(1, name = "Frühschicht", aufgabe = "Blumen gießen", lautstaerke = 100))
        val naechster = context.getSystemService(AlarmManager::class.java).nextAlarmClock
        assertEquals(Speicher.jetzt.geplant[1], naechster?.triggerTime)
        geraet.sleep()

        warten("Wecker klingelt", 90) { KlingelDienst.laeuft }
        val verspaetung = System.currentTimeMillis() - naechster!!.triggerTime
        assertTrue("Verspätung $verspaetung ms", verspaetung in 0..5000)
        warten("Ton läuft") { wecktonLaeuft() }
        assertEquals(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), audio.getStreamVolume(AudioManager.STREAM_ALARM))
        warten("Bildschirm geht an") { geraet.isScreenOn }
        sehen("Frühschicht")
        foto("test-klingelt")
        assertFalse("Einmaliger Wecker bleibt an", Speicher.jetzt.wecker(w.id)!!.aktiv)

        // Zurück und Home beenden das Klingeln nicht.
        geraet.pressBack()
        geraet.pressHome()
        Thread.sleep(1000)
        assertTrue(wecktonLaeuft())

        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        // Nach der Home-Taste hält Android App-Starts aus dem Hintergrund bis zu 5 Sekunden zurück.
        warten("Klingelbildschirm ist wieder da", 15) { KlingelActivity.sichtbar.value }
        sehen("Frühschicht")
        val griff = geraet.wait(Until.findObject(By.desc("Ausschalten")), 5000)
        assertNotNull(griff)
        val b = griff.visibleBounds
        geraet.swipe(b.left + 60, b.centerY(), b.right - 10, b.centerY(), 25)
        sehen("Blumen gießen")
        foto("test-aufgabe")
        warten("Dienst endet") { !KlingelDienst.laeuft }
        assertFalse(wecktonLaeuft())
        assertEquals("Lautstärke nicht zurückgestellt", vorher, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        assertEquals(
            listOf(EreignisArt.AUSGESCHALTET, EreignisArt.KLINGELT),
            Speicher.jetzt.verlauf.map { it.art },
        )
    }

    @Test
    fun schlummernZaehltUndKlingeltWieder() {
        val w = Wecker(2, schlummerMinuten = 1, schlummerAnzahl = 1, tage = (1..7).toSet())
        Speicher.aendern { it.copy(wecker = listOf(w)) }
        Ablauf.faellig(context, 2, ausSchlummer = false)
        warten("klingelt") { wecktonLaeuft() }
        assertTrue(Ablauf.darfSchlummern(Speicher.jetzt, Speicher.jetzt.klingelt.first()))
        Ablauf.schlummern(context, 2)
        warten("still") { !wecktonLaeuft() }
        assertTrue("Wiederholter Wecker muss an bleiben", Speicher.jetzt.wecker(2)!!.aktiv)
        warten("klingelt nach dem Schlummern", 90) { wecktonLaeuft() }
        assertFalse("Nur einmal erlaubt", Ablauf.darfSchlummern(Speicher.jetzt, Speicher.jetzt.klingelt.first()))
        Ablauf.ausschalten(context, 2)
        warten("aus") { !wecktonLaeuft() }
        assertTrue(Speicher.jetzt.schlummert.isEmpty())
    }

    @Test
    fun codeWeckerNurMitCodeOderNotausgang() {
        val s = Pruefwert.anlegen("Zahnpasta im Bad", Gelesen(SchluesselArt.CODE, "4006381333931", "Strichcode"))
        Speicher.aendern { it.copy(schluessel = listOf(s), wecker = listOf(Wecker(3, schluesselId = s.id, schlummerMinuten = 0))) }
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(1500)
        Ablauf.faellig(context, 3, ausSchlummer = false)
        // Derselbe Name steht auch in der Liste dahinter, deshalb erst auf den Klingelbildschirm warten.
        warten("Klingelbildschirm ist da") { KlingelActivity.sichtbar.value }
        tippen(By.text("Zahnpasta im Bad"))
        sehen("scannen")
        Thread.sleep(6000)
        foto("test-scannen")
        assertTrue(wecktonLaeuft())
        tippen(By.text("Code nicht zur Hand?"))
        repeat(6) {
            val aufgabe = geraet.wait(Until.findObject(By.textContains(" + ")), 5000).text
            if (it == 0) foto("test-notausgang")
            val summe = aufgabe.split(" + ").sumOf(String::toInt)
            geraet.findObject(By.clazz("android.widget.EditText")).text = "$summe"
            tippen(By.text("Prüfen").enabled(true))
            Thread.sleep(400)
        }
        warten("Dienst endet") { !KlingelDienst.laeuft }
        assertTrue(Speicher.jetzt.klingelt.isEmpty())
    }

    /** Hält den Finger auf dem Knopf, bis [dabei] fertig ist und die Zeit abgelaufen ist. */
    private fun halten(dabei: () -> Unit) {
        val knopf = geraet.wait(Until.findObject(By.text("Halten macht leise")), 10_000)
        assertNotNull("Knopf zum Leisehalten fehlt", knopf)
        val p = knopf.visibleCenter
        val finger = thread { geraet.executeShellCommand("input swipe ${p.x} ${p.y} ${p.x} ${p.y} 6000") }
        dabei()
        finger.join()
    }

    @Test
    fun haltenMachtStummAberNichtAus() {
        val s = Pruefwert.anlegen("Zahnpasta im Bad", Gelesen(SchluesselArt.CODE, "4006381333931", "Strichcode"))
        Speicher.aendern {
            it.copy(schluessel = listOf(s), wecker = listOf(Wecker(10, schluesselId = s.id, ansteigend = false)))
        }
        Ablauf.faellig(context, 10, ausSchlummer = false)
        assertFalse("Mit Code kein Schlummern", Ablauf.darfSchlummern(Speicher.jetzt, Speicher.jetzt.klingelt.first()))
        klingelbildschirm()
        warten("klingelt laut") { wecktonLaeuft() && KlingelDienst.laut == 1f }
        sehen("Halten macht leise")
        foto("test-vor-halten")
        // Ein einziger Druck: Der Scanner geht auf, und der Finger liegt dabei weiter auf dem Knopf.
        halten {
            warten("stumm") { KlingelDienst.laut == 0f }
            sehen("scannen", 4)
            foto("test-halten-scannen")
            Thread.sleep(1000)
            assertEquals("Bleibt beim Wechsel zum Scanner stumm", 0f, KlingelDienst.laut, 0f)
        }
        warten("nach dem Loslassen wieder laut", 3) { KlingelDienst.laut == 1f }
        assertEquals(10, Speicher.jetzt.klingelt.single().weckerId)
        halten { warten("beim Scannen wieder stumm") { KlingelDienst.laut == 0f } }
        warten("beim Scannen wieder laut", 3) { KlingelDienst.laut == 1f }
        Ablauf.ausschalten(context, 10)
        warten("Dienst endet") { !KlingelDienst.laeuft }
    }

    /** Schnell, langsam, vom Rand aus, nur fast bis zum Ende: Ein normaler Wecker muss beim Schieben immer ausgehen. */
    @Test
    fun schiebenSchaltetImmerAus() {
        // Mit Wischgesten und breitem Rand, wie auf vielen Handys: Dort beginnt am linken Rand die Zurück-Geste.
        val vorher = geraet.executeShellCommand("settings get secure back_gesture_inset_scale_left").trim()
        if (Build.VERSION.SDK_INT >= 31) {
            geraet.executeShellCommand("cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural")
            geraet.executeShellCommand("settings put secure back_gesture_inset_scale_left 1.5")
        }
        Thread.sleep(4000)
        val fehler = mutableListOf<String>()
        for (schritte in listOf(4, 10, 25, 60, 150)) for (vomRand in listOf(false, true)) repeat(2) { mal ->
            Speicher.aendern { it.copy(wecker = listOf(Wecker(12, tage = (1..7).toSet()))) }
            Ablauf.faellig(context, 12, ausSchlummer = false)
            klingelbildschirm()
            warten("Klingelbildschirm ist da") { KlingelActivity.sichtbar.value }
            Thread.sleep(1000)
            val griff = geraet.wait(Until.findObject(By.desc("Ausschalten")), 10_000)
            assertNotNull("Regler fehlt", griff)
            val b = griff.visibleBounds
            val von = if (vomRand) b.left + 4 else b.left + 90
            geraet.swipe(von, b.centerY(), b.left + b.width() * 88 / 100, b.centerY(), schritte)
            val ende = System.currentTimeMillis() + 4000
            while (Speicher.jetzt.klingelt.isNotEmpty() && System.currentTimeMillis() < ende) Thread.sleep(50)
            if (Speicher.jetzt.klingelt.isNotEmpty()) fehler += "Schritte $schritte, vom Rand $vomRand, Versuch $mal"
            Ablauf.ausschalten(context, 12)
            warten("Dienst endet") { !KlingelDienst.laeuft }
            geraet.pressHome()
            Thread.sleep(700)
        }
        if (vorher == "null") {
            geraet.executeShellCommand("settings delete secure back_gesture_inset_scale_left")
        } else {
            geraet.executeShellCommand("settings put secure back_gesture_inset_scale_left $vorher")
        }
        assertEquals(emptyList<String>(), fehler)
    }

    @Test
    fun zweiNormaleWeckerNacheinanderWegschieben() {
        Speicher.aendern { it.copy(wecker = listOf(Wecker(13, name = "Erster"), Wecker(14, name = "Zweiter"))) }
        Ablauf.faellig(context, 13, ausSchlummer = false)
        Ablauf.faellig(context, 14, ausSchlummer = false)
        klingelbildschirm()
        warten("Klingelbildschirm ist da") { KlingelActivity.sichtbar.value }
        Thread.sleep(1000)
        sehen("Erster")
        wischen("Ausschalten")
        sehen("Zweiter")
        Thread.sleep(1500)
        wischen("Ausschalten")
        warten("Dienst endet") { !KlingelDienst.laeuft }
    }

    /** Bei benutztem Handy kommt der Wecker als Mitteilung oben. Wer sie zur Seite wischt, will ihn ausschalten. */
    @Test
    fun mitteilungWegwischen() {
        assumeTrue("Vorher lässt Android sie nicht wegwischen", Build.VERSION.SDK_INT >= 34)
        val s = Pruefwert.anlegen("Buch", Gelesen(SchluesselArt.CODE, "4006381333931", "Strichcode"))
        Speicher.aendern { it.copy(schluessel = listOf(s), wecker = listOf(Wecker(15, name = "Mittagsschlaf"), Wecker(16, name = "Mit Code", schluesselId = s.id))) }
        fun wegwischen(name: String) {
            val m = geraet.wait(Until.findObject(By.text(name)), 10_000)
            assertNotNull("Mitteilung fehlt: $name", m)
            Thread.sleep(800)
            val y = m.visibleCenter.y
            geraet.swipe(geraet.displayWidth / 4, y, geraet.displayWidth - 10, y, 12)
        }
        Ablauf.faellig(context, 15, ausSchlummer = false)
        warten("klingelt") { wecktonLaeuft() }
        foto("test-mitteilung")
        wegwischen("Mittagsschlaf")
        warten("Dienst endet") { !KlingelDienst.laeuft }

        Ablauf.faellig(context, 16, ausSchlummer = false)
        warten("klingelt") { wecktonLaeuft() }
        wegwischen("Mit Code")
        Thread.sleep(3000)
        assertTrue("Mit Code klingelt es weiter", wecktonLaeuft())
        val manager = context.getSystemService(NotificationManager::class.java)
        warten("Mitteilung ist wieder da") { manager.activeNotifications.any { it.id == Meldungen.KLINGELN_ID } }
    }

    @Test
    fun haltenOeffnetDieAufgabe() {
        Speicher.aendern { it.copy(wecker = listOf(Wecker(11, huerde = Huerde.RECHNEN, stufe = 1, ansteigend = false))) }
        Ablauf.faellig(context, 11, ausSchlummer = false)
        klingelbildschirm()
        warten("klingelt laut") { wecktonLaeuft() && KlingelDienst.laut == 1f }
        halten {
            sehen("Rechne dich wach", 4)
            Thread.sleep(1500)
            foto("test-halten-rechnen")
            assertEquals("Bleibt auch mit Tastatur stumm", 0f, KlingelDienst.laut, 0f)
        }
        warten("nach dem Loslassen wieder laut", 3) { KlingelDienst.laut == 1f }
        rechnen(3)
        warten("Dienst endet") { !KlingelDienst.laeuft }
    }

    /** Bei benutztem Handy zeigt Android nur eine Mitteilung. Das hier entspricht dem Antippen. */
    private fun klingelbildschirm() =
        context.startActivity(Intent(context, KlingelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /** Löst angezeigte Plus-Aufgaben. */
    private fun rechnen(anzahl: Int) = repeat(anzahl) {
        val aufgabe = geraet.wait(Until.findObject(By.textContains(" + ")), 5000).text
        geraet.findObject(By.clazz("android.widget.EditText")).text = "${aufgabe.split(" + ").sumOf(String::toInt)}"
        tippen(By.text("Prüfen").enabled(true))
        Thread.sleep(400)
    }

    private fun wischen(griff: String) {
        val o = geraet.wait(Until.findObject(By.desc(griff)), 10_000)
        assertNotNull("Nicht gefunden: $griff", o)
        val b = o.visibleBounds
        geraet.swipe(b.left + 60, b.centerY(), b.right - 10, b.centerY(), 25)
    }

    /** Die Wartezeit bis zur Frage überspringen. */
    private fun frageGleich() {
        Speicher.aendern { d -> d.copy(wachFragen = d.wachFragen.map { it.copy(fragtUm = System.currentTimeMillis() + 3000) }) }
        Planer.allesPlanen(context)
    }

    @Test
    fun aufgabeUndWachKontrolle() {
        val w = Wecker(6, tage = (1..7).toSet(), huerde = Huerde.RECHNEN, stufe = 1, wachNach = 5)
        Speicher.aendern { it.copy(wecker = listOf(w)) }
        Ablauf.faellig(context, 6, ausSchlummer = false)
        assertFalse("Die Mitteilung darf die Aufgabe nicht umgehen", Ablauf.frei(w))
        klingelbildschirm()
        warten("Klingelbildschirm ist da") { KlingelActivity.sichtbar.value }
        tippen(By.text("Rechnen"))
        assertTrue(wecktonLaeuft())
        rechnen(3)
        warten("Dienst endet") { !KlingelDienst.laeuft }
        val frage = Speicher.jetzt.wachFragen.single()
        assertTrue("Fragt nach 5 Minuten", frage.fragtUm - System.currentTimeMillis() in 280_000..300_000)

        // Handy weggelegt, Bildschirm aus: Die Frage kommt von selbst.
        geraet.pressHome()
        geraet.sleep()
        frageGleich()
        warten("gefragt", 30) { Speicher.jetzt.wachFragen.single().bis != null }
        warten("Bildschirm geht an") { geraet.isScreenOn }
        sehen("Bist du wach?")
        foto("test-bist-du-wach")
        wischen("Ich bin wach")
        warten("beantwortet") { Speicher.jetzt.wachFragen.isEmpty() }
        assertFalse(KlingelDienst.laeuft)
        // Android zeigt sonst weiter ein Weckersymbol für die abgelaufene Frage.
        warten("Frage abgemeldet") {
            context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime == Speicher.jetzt.geplant[6]
        }
        assertEquals(EreignisArt.WACH, Speicher.jetzt.verlauf.first().art)
    }

    @Test
    fun ohneAntwortKlingeltEsWieder() {
        Speicher.aendern { it.copy(wecker = listOf(Wecker(7, tage = (1..7).toSet(), wachNach = 3))) }
        Ablauf.faellig(context, 7, ausSchlummer = false)
        warten("klingelt") { wecktonLaeuft() }
        Ablauf.ausschalten(context, 7)
        warten("Dienst endet") { !KlingelDienst.laeuft }
        frageGleich()
        warten("gefragt", 30) { Speicher.jetzt.wachFragen.single().bis != null }
        Speicher.aendern { d -> d.copy(wachFragen = d.wachFragen.map { it.copy(bis = System.currentTimeMillis() + 3000) }) }
        Planer.allesPlanen(context)
        warten("klingelt wieder", 30) { Speicher.jetzt.klingelt.isNotEmpty() && KlingelDienst.laeuft }
        warten("Weckton", 30) { wecktonLaeuft() }
        val k = Speicher.jetzt.klingelt.single()
        assertTrue(k.nachfrage)
        assertFalse("Jetzt kein Schlummern mehr", Ablauf.darfSchlummern(Speicher.jetzt, k))
        Ablauf.ausschalten(context, 7)
        warten("Dienst endet") { !KlingelDienst.laeuft }
        assertEquals("Fragt danach erneut", 7, Speicher.jetzt.wachFragen.single().weckerId)
    }

    @Test
    fun kategorieUndSchichtWerdenBeiAndroidAngemeldet() {
        val morgen = LocalDate.now().plusDays(1)
        val plan = Schichtplan(arten = listOf(SchichtArt("f", "Früh", 360, 840)), tage = mapOf("$morgen" to "f"))
        val manager = context.getSystemService(AlarmManager::class.java)
        Speicher.aendern {
            it.copy(schichtplan = plan, gruppen = listOf(Gruppe("a", "Arbeit")), wecker = listOf(Wecker(8, 4, 30, schichtId = "f", gruppeId = "a")))
        }
        Planer.allesPlanen(context)
        val soll = morgen.atTime(4, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(soll, manager.nextAlarmClock?.triggerTime)
        Speicher.aendern { it.gruppeGeschaltet("a", an = false) }
        Planer.allesPlanen(context)
        warten("Kategorie aus, nichts angemeldet") { manager.nextAlarmClock == null }
        Speicher.aendern { it.gruppeGeschaltet("a", an = true) }
        Planer.allesPlanen(context)
        warten("wieder angemeldet") { manager.nextAlarmClock?.triggerTime == soll }
        // Schicht im Kalender gestrichen: Es bleibt still.
        Speicher.aendern { it.copy(schichtplan = plan.copy(tage = emptyMap())) }
        Planer.allesPlanen(context)
        warten("frei, nichts angemeldet") { manager.nextAlarmClock == null }
    }

    @Test
    fun zweiWeckerNacheinander() {
        Speicher.aendern { it.copy(wecker = listOf(Wecker(4, ton = "content://gibt/es/nicht"), Wecker(5, vibration = false))) }
        Ablauf.faellig(context, 4, ausSchlummer = false)
        // Der fehlende Ton wird durch einen eingebauten ersetzt.
        warten("Ersatzton") { wecktonLaeuft() }
        Ablauf.faellig(context, 5, ausSchlummer = false)
        Ablauf.ausschalten(context, 4)
        Thread.sleep(1000)
        assertEquals(5, Speicher.jetzt.klingelt.single().weckerId)
        assertTrue(wecktonLaeuft())
        Ablauf.ausschalten(context, 5)
        warten("Dienst endet") { !KlingelDienst.laeuft }
    }
}
