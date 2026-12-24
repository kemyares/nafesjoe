package com.kemyares.nafis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat

object NotificationHelper {
    private const val CHANNEL_NORMAL = "nafis_new_cases"
    private const val CHANNEL_URGENT = "nafis_urgent_cases"
    private const val CHANNEL_SESSION = "nafis_session_alert"
    const val SESSION_NOTIF_ID = 998

    private fun piFlags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun showNewCaseNotification(context: Context, case: RadiationCase) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val isUrgent = case.isEmergency || case.isContrast
        val channelId = if (isUrgent) CHANNEL_URGENT else CHANNEL_NORMAL

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val normalChannel = NotificationChannel(
                CHANNEL_NORMAL,
                "حالات النفيس الجديدة",
                NotificationManager.IMPORTANCE_HIGH
            )
            val urgentChannel = NotificationChannel(
                CHANNEL_URGENT,
                "حالات الطوارئ والصبغة (تنبيه مميز)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 150, 350, 150, 500)
            }
            manager.createNotificationChannel(normalChannel)
            manager.createNotificationChannel(urgentChannel)
        }

        val notifId = case.orderId.toIntOrNull() ?: case.hashCode()
        val reqBase = ((notifId and 0x7FFFFFFF) % 500000) * 10

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(context, reqBase + 1, openAppIntent, piFlags())

        val pacsUrl = "https://pacs.omegascaneg.com/viewer/#/viewer?patientid=${Uri.encode(case.patientId)}"
        val openPacsPi = PendingIntent.getActivity(
            context,
            reqBase + 2,
            Intent(Intent.ACTION_VIEW, Uri.parse(pacsUrl)),
            piFlags()
        )

        val muteIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MUTE
            putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val mutePi = PendingIntent.getBroadcast(context, reqBase + 3, muteIntent, piFlags())

        val tagText = buildString {
            append("[${case.modality}]")
            if (case.isEmergency) append(" 🚨 طوارئ")
            else if (case.isContrast) append(" 💉 صبغة")
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("حالة جديدة $tagText - ${case.patientId}")
            .setContentText("${case.patientName}\n${case.examName}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${case.patientName}\n${case.examName}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppPi)
            .addAction(0, "فتح PACS", openPacsPi)
            .addAction(0, "كتم", mutePi)
            .setAutoCancel(true)

        if (isUrgent) {
            builder.setVibrate(longArrayOf(0, 350, 150, 350, 150, 500))
        }

        manager.notify(notifId, builder.build())
    }

    fun showSessionExpiredNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_SESSION, "تنبيهات الجلسة", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val loginIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_login", true)
        }
        val loginPi = PendingIntent.getActivity(context, SESSION_NOTIF_ID, loginIntent, piFlags())

        val notification = NotificationCompat.Builder(context, CHANNEL_SESSION)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("انتهت جلسة النفيس")
            .setContentText("اضغط هنا لإعادة تسجيل الدخول واستمرار متابعة الحالات")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(loginPi)
            .setAutoCancel(true)
            .build()

        manager.notify(SESSION_NOTIF_ID, notification)
    }
}
