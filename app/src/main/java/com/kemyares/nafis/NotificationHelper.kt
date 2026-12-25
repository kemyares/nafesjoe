package com.kemyares.nafis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat

import android.media.AudioAttributes
import android.media.RingtoneManager
import java.util.Calendar

object NotificationHelper {
    private const val CHANNEL_NORMAL = "nafis_new_cases"
    private const val CHANNEL_EMERGENCY = "nafis_emergency_cases"
    private const val CHANNEL_CONTRAST = "nafis_contrast_cases"
    private const val CHANNEL_SESSION = "nafis_session_alert"
    const val SESSION_NOTIF_ID = 998

    private fun piFlags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun isWithinShiftSchedule(context: Context): Boolean {
        val prefs = context.getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("shift_schedule_enabled", false)) return true
        val startHour = prefs.getInt("shift_start_hour", 8)
        val endHour = prefs.getInt("shift_end_hour", 20)
        val curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (startHour <= endHour) {
            curHour in startHour until endHour
        } else {
            curHour >= startHour || curHour < endHour
        }
    }

    fun showNewCaseNotification(context: Context, case: RadiationCase) {
        if (!isWithinShiftSchedule(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = when {
            case.isEmergency -> CHANNEL_EMERGENCY
            case.isContrast -> CHANNEL_CONTRAST
            else -> CHANNEL_NORMAL
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttr = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val normalChannel = NotificationChannel(
                CHANNEL_NORMAL,
                "حالات النفيس الجديدة",
                NotificationManager.IMPORTANCE_HIGH
            )
            val emergencyChannel = NotificationChannel(
                CHANNEL_EMERGENCY,
                "حالات الطوارئ (صوت إنذار مميز)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 120, 400, 120, 600)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), audioAttr)
            }
            val contrastChannel = NotificationChannel(
                CHANNEL_CONTRAST,
                "حالات الصبغة (صوت مميز)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 300)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE), audioAttr)
            }
            manager.createNotificationChannel(normalChannel)
            manager.createNotificationChannel(emergencyChannel)
            manager.createNotificationChannel(contrastChannel)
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
            .setSmallIcon(R.drawable.ic_notif_nafis)
            .setContentTitle("حالة جديدة $tagText - ${case.patientId}")
            .setContentText("${case.patientName}\n${case.examName}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${case.patientName}\n${case.examName}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppPi)
            .addAction(0, "فتح PACS", openPacsPi)
            .addAction(0, "كتم", mutePi)
            .setAutoCancel(true)

        if (case.isEmergency) {
            builder.setVibrate(longArrayOf(0, 400, 120, 400, 120, 600))
        } else if (case.isContrast) {
            builder.setVibrate(longArrayOf(0, 250, 150, 300))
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
            .setSmallIcon(R.drawable.ic_notif_nafis)
            .setContentTitle("انتهت جلسة النفيس")
            .setContentText("اضغط هنا لإعادة تسجيل الدخول واستمرار متابعة الحالات")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(loginPi)
            .setAutoCancel(true)
            .build()

        manager.notify(SESSION_NOTIF_ID, notification)
    }
}
