package de.corineye.wecker.system

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.corineye.wecker.MainActivity
import de.corineye.wecker.R
import de.corineye.wecker.daten.Daten
import de.corineye.wecker.daten.Wecker
import de.corineye.wecker.klingeln.Ablauf
import de.corineye.wecker.klingeln.KlingelActivity
import java.util.Date

object Meldungen {
    const val KLINGELN_ID = 1
    const val KANAL_KLINGELN = "klingeln"
    private const val KANAL_INFO = "info"
    private const val SCHLUMMERN_ID = 2
    private const val KANAL_WACH = "wach"
    private const val WACH_ID = 3
    private const val VERPASST_AB = 10_000

    fun kanaeleAnlegen(context: Context) {
        val m = context.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(
            NotificationChannel(KANAL_KLINGELN, "Klingelnder Wecker", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Zeigt den Wecker beim Klingeln an. Bitte eingeschaltet lassen."
                // Ton und Vibration übernimmt der Klingeldienst selbst.
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        m.createNotificationChannel(
            NotificationChannel(KANAL_WACH, "Bist du wach?", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Fragt nach dem Ausschalten nach, wenn der Wecker das soll."
                // Zählt als Wecker und ist deshalb auch bei „Bitte nicht stören“ zu hören.
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        m.createNotificationChannel(
            NotificationChannel(KANAL_INFO, "Schlummern und Verpasst", NotificationManager.IMPORTANCE_LOW),
        )
    }

    fun uhrzeit(context: Context, zeit: Long): String = DateFormat.getTimeFormat(context).format(Date(zeit))

    /** [leise]: ohne Aufklappen, solange der Klingelbildschirm selbst zu sehen ist. */
    fun klingelt(context: Context, d: Daten, leise: Boolean): Notification {
        val k = d.klingelt.firstOrNull()
        val w = k?.let { d.wecker(it.weckerId) }
        val oeffnen = PendingIntent.getActivity(
            context,
            1,
            Intent(context, KlingelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val code = d.schluessel(w?.schluesselId)
        val b = NotificationCompat.Builder(context, if (leise) KANAL_INFO else KANAL_KLINGELN)
            .setSmallIcon(R.drawable.ic_wecker)
            .setContentTitle(w?.name?.ifBlank { null } ?: "Wecker")
            .setContentText(if (code != null) "Ausschalten mit: ${code.name}" else if (k?.nachfrage == true) "Du hast nicht geantwortet" else "Der Wecker klingelt")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (leise) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setLocalOnly(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(oeffnen)
        if (!leise) b.setFullScreenIntent(oeffnen, true)
        if (w != null) {
            // Ab Android 14 lässt sich auch diese Mitteilung wegwischen. Ohne das hier klingelte es dann unsichtbar weiter.
            b.setDeleteIntent(aktion(context, WeckerEmpfaenger.WEGGEWISCHT, w.id))
            if (Ablauf.darfSchlummern(d, k)) {
                b.addAction(0, "Schlummern", aktion(context, WeckerEmpfaenger.SCHLUMMERN, w.id))
            }
            if (Ablauf.frei(w)) {
                b.addAction(0, "Ausschalten", aktion(context, WeckerEmpfaenger.AUSSCHALTEN, w.id))
            } else {
                b.addAction(0, if (w.schluesselId != null) "Code scannen" else "Aufgabe lösen", oeffnen)
            }
        }
        return b.build()
    }

    fun schlummerAnzeigen(context: Context, d: Daten) {
        val m = NotificationManagerCompat.from(context)
        val naechster = d.schlummert.minByOrNull { it.bis }
        val w = naechster?.let { d.wecker(it.weckerId) }
        if (naechster == null || w == null) {
            m.cancel(SCHLUMMERN_ID)
            return
        }
        zeigen(
            context,
            SCHLUMMERN_ID,
            NotificationCompat.Builder(context, KANAL_INFO)
                .setSmallIcon(R.drawable.ic_wecker)
                .setContentTitle("Schlummert bis ${uhrzeit(context, naechster.bis)}")
                .setContentText(w.name.ifBlank { "Tippen, um den Wecker auszuschalten" })
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        2,
                        KlingelActivity.schlummernBeenden(context, w.id),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .build(),
        )
    }

    fun wachFrageAnzeigen(context: Context, d: Daten) {
        val frage = d.wachFragen.filter { it.bis != null }.minByOrNull { it.bis!! }
        if (frage == null) {
            NotificationManagerCompat.from(context).cancel(WACH_ID)
            return
        }
        val oeffnen = PendingIntent.getActivity(
            context,
            3,
            Intent(context, KlingelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        zeigen(
            context,
            WACH_ID,
            NotificationCompat.Builder(context, KANAL_WACH)
                .setSmallIcon(R.drawable.ic_wecker)
                .setContentTitle("Bist du wach?")
                .setContentText("Ohne Antwort klingelt es um ${uhrzeit(context, frage.bis!!)} wieder")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setLocalOnly(true)
                .setContentIntent(oeffnen)
                .setFullScreenIntent(oeffnen, true)
                .addAction(0, "Ich bin wach", aktion(context, WeckerEmpfaenger.WACH, frage.weckerId))
                .build(),
        )
    }

    fun verpasst(context: Context, w: Wecker, zeit: Long) = zeigen(
        context,
        VERPASST_AB + w.id,
        NotificationCompat.Builder(context, KANAL_INFO)
            .setSmallIcon(R.drawable.ic_wecker)
            .setContentTitle("Wecker um ${uhrzeit(context, zeit)} verpasst")
            .setContentText(w.name.ifBlank { "Das Handy war aus oder niemand hat reagiert" })
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build(),
    )

    private fun aktion(context: Context, was: String, id: Int) = PendingIntent.getBroadcast(
        context,
        id,
        Intent(context, WeckerEmpfaenger::class.java).setAction(was).putExtra(WeckerEmpfaenger.ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun zeigen(context: Context, id: Int, n: Notification) {
        val erlaubt = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (erlaubt) NotificationManagerCompat.from(context).notify(id, n)
    }
}
