package de.corineye.wecker.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.SchluesselArt

/** Prüft, ob das Handy den Wecker klingeln und anzeigen lässt. */
data class Pruefung(
    val titel: String,
    val erklaerung: String,
    val ok: Boolean,
    /** Ohne das klingelt der Wecker nicht zuverlässig. */
    val wichtig: Boolean,
    val beheben: Behebung,
)

enum class Behebung { MITTEILUNGEN, KANAL, VOLLBILD, GENAU, AKKU, KAMERA, STILLE, NFC }

object Bereitschaft {
    fun pruefen(c: Context, d: Daten): List<Pruefung> = buildList {
        val nm = c.getSystemService(NotificationManager::class.java)
        val genutzt = d.wecker.filter { it.aktiv }.mapNotNull { d.schluessel(it.schluesselId)?.art }.toSet()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val ok = c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
            add(Pruefung("Pünktlich klingeln", "Android darf den Wecker auf die Minute genau auslösen.", ok, true, Behebung.GENAU))
        }
        val meldungen = NotificationManagerCompat.from(c).areNotificationsEnabled()
        add(
            Pruefung(
                "Benachrichtigungen",
                "Nötig, damit der Wecker beim Klingeln auf dem Bildschirm erscheint.",
                meldungen,
                true,
                Behebung.MITTEILUNGEN,
            ),
        )
        val kanal = nm.getNotificationChannel(Meldungen.KANAL_KLINGELN)
        if (meldungen && kanal != null && kanal.importance < NotificationManager.IMPORTANCE_HIGH) {
            add(
                Pruefung(
                    "Kategorie „Klingelnder Wecker“",
                    "Steht auf leise. Der Wecker erscheint dann nicht von selbst.",
                    false,
                    true,
                    Behebung.KANAL,
                ),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            add(
                Pruefung(
                    "Vollbild auf dem Sperrbildschirm",
                    "Der Wecker schaltet den Bildschirm ein und zeigt sich über der Sperre.",
                    nm.canUseFullScreenIntent(),
                    true,
                    Behebung.VOLLBILD,
                ),
            )
        }
        add(
            Pruefung(
                "Nicht stören",
                "Bei „Totale Stille“ lässt Android auch Wecker nicht klingeln.",
                nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_NONE,
                true,
                Behebung.STILLE,
            ),
        )
        if (SchluesselArt.CODE in genutzt) {
            add(
                Pruefung(
                    "Kamera",
                    "Nötig, um deinen Code zu scannen. Bitte „Bei Nutzung der App“ wählen, nicht „Nur dieses Mal“.",
                    ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
                    true,
                    Behebung.KAMERA,
                ),
            )
        }
        if (SchluesselArt.NFC in genutzt) {
            val adapter = android.nfc.NfcAdapter.getDefaultAdapter(c)
            add(Pruefung("NFC", "Nötig, um deinen NFC-Tag zu lesen.", adapter?.isEnabled == true, true, Behebung.NFC))
        }
        // Der Energiesparmodus selbst hält Wecker nicht auf. Samsung legt aber Apps schlafen, die man
        // einige Tage nicht öffnet, und dann bleibt auch ihr Wecker still.
        add(
            Pruefung(
                "Vom Akkusparen ausgenommen",
                "Sonst kann dein Handy die App schlafen legen, wenn du sie ein paar Tage nicht öffnest.",
                akkuFrei(c),
                true,
                Behebung.AKKU,
            ),
        )
    }

    private fun akkuFrei(c: Context) =
        ausgenommen(c) &&
            !(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && c.getSystemService(ActivityManager::class.java).isBackgroundRestricted)

    private fun ausgenommen(c: Context) =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    /** Öffnet die passende Seite in den Android-Einstellungen. */
    @SuppressLint("BatteryLife") // Ein Wecker darf nicht schlafen gelegt werden, das ist sein Zweck.
    fun einstellungenOeffnen(c: Context, b: Behebung) {
        val paket = "package:${c.packageName}".toUri()
        val app = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paket)
        val ziel = when (b) {
            Behebung.MITTEILUNGEN ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            Behebung.KANAL ->
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, Meldungen.KANAL_KLINGELN)
            Behebung.VOLLBILD -> abVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE, "android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", paket)
            Behebung.GENAU -> abVersion(Build.VERSION_CODES.S, "android.settings.REQUEST_SCHEDULE_EXACT_ALARM", paket)
            Behebung.STILLE -> Intent("android.settings.ZEN_MODE_SETTINGS")
            Behebung.NFC -> Intent(Settings.ACTION_NFC_SETTINGS)
            // Android fragt direkt nach, ein Tippen auf „Zulassen“ genügt.
            Behebung.AKKU -> if (ausgenommen(c)) app else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, paket)
            Behebung.KAMERA -> app
        } ?: app
        try {
            c.startActivity(ziel)
        } catch (_: ActivityNotFoundException) {
            c.startActivity(app)
        }
    }

    private fun abVersion(version: Int, aktion: String, paket: Uri) =
        if (Build.VERSION.SDK_INT >= version) Intent(aktion, paket) else null
}
