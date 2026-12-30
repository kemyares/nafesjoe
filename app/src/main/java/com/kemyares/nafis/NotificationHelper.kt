package com.kemyares.nafis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

object NotificationHelper {
    // Versioned channel IDs (v2) so Android applies custom sounds immediately on existing installs
    private const val CHANNEL_NORMAL = "nafis_new_cases_v2"
    private const val CHANNEL_EMERGENCY = "nafis_emergency_cases_v2"
    private const val CHANNEL_CONTRAST = "nafis_contrast_cases_v2"
    private const val CHANNEL_SESSION = "nafis_session_alert_v2"
    private const val CHANNEL_SUMMARY = "nafis_shift_summary_v1"

    const val SESSION_NOTIF_ID = 998
    const val SUMMARY_NOTIF_ID = 997

    private fun piFlags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun rawSoundUri(context: Context, resId: Int): Uri {
        return Uri.parse("android.resource://${context.packageName}/$resId")
    }

    private fun loadLargeIcon(context: Context): Bitmap? {
        return try {
            BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
        } catch (_: Exception) {
            null
        }
    }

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

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val normalAudioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarmAudioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val normalChannel = NotificationChannel(
            CHANNEL_NORMAL,
            "حالات النفيس الجديدة (نغمة مميزة)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات الحالات العادية بنغمة نفيس المميزة"
            enableLights(true)
            lightColor = Color.parseColor("#00B4D8")
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 100, 220)
            setSound(rawSoundUri(context, R.raw.nafis_chime_normal), normalAudioAttr)
        }

        val emergencyChannel = NotificationChannel(
            CHANNEL_EMERGENCY,
            "حالات الطوارئ (إنذار مميز)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيه فوري لحالات الطوارئ والاستعجال"
            enableLights(true)
            lightColor = Color.parseColor("#EF4444")
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 120, 400, 120, 600)
            setSound(rawSoundUri(context, R.raw.nafis_chime_emergency), alarmAudioAttr)
        }

        val contrastChannel = NotificationChannel(
            CHANNEL_CONTRAST,
            "حالات الصبغة (نغمة مميزة)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات حالات الفحوصات بالصبغة"
            enableLights(true)
            lightColor = Color.parseColor("#8B5CF6")
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 150, 300)
            setSound(rawSoundUri(context, R.raw.nafis_chime_contrast), normalAudioAttr)
        }

        val sessionChannel = NotificationChannel(
            CHANNEL_SESSION,
            "تنبيهات الجلسة",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيه عند انتهاء جلسة تسجيل الدخول"
            enableLights(true)
            lightColor = Color.parseColor("#F59E0B")
        }

        val summaryChannel = NotificationChannel(
            CHANNEL_SUMMARY,
            "ملخص نهاية الشيفت",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "ملخص عدد الحالات بعد إيقاف مراقبة الشيفت"
            enableLights(true)
            lightColor = Color.parseColor("#10B981")
        }

        manager.createNotificationChannel(normalChannel)
        manager.createNotificationChannel(emergencyChannel)
        manager.createNotificationChannel(contrastChannel)
        manager.createNotificationChannel(sessionChannel)
        manager.createNotificationChannel(summaryChannel)
    }

    fun showNewCaseNotification(context: Context, case: RadiationCase) {
        if (!isWithinShiftSchedule(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channelId: String
        val accentColor: Int
        val soundResId: Int
        when {
            case.isEmergency -> {
                channelId = CHANNEL_EMERGENCY
                accentColor = Color.parseColor("#EF4444")
                soundResId = R.raw.nafis_chime_emergency
            }
            case.isContrast -> {
                channelId = CHANNEL_CONTRAST
                accentColor = Color.parseColor("#8B5CF6")
                soundResId = R.raw.nafis_chime_contrast
            }
            else -> {
                channelId = CHANNEL_NORMAL
                accentColor = Color.parseColor("#00B4D8")
                soundResId = R.raw.nafis_chime_normal
            }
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
            .setColor(accentColor)
            .setSubText("Nafis Monitor")
            .setContentTitle("حالة جديدة $tagText - ${case.patientId}")
            .setContentText("${case.patientName}\n${case.examName}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${case.patientName}\n${case.examName}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (case.isEmergency) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_MESSAGE)
            .setSound(rawSoundUri(context, soundResId))
            .setContentIntent(openAppPi)
            .addAction(0, "فتح PACS", openPacsPi)
            .addAction(0, "كتم", mutePi)
            .setAutoCancel(true)

        loadLargeIcon(context)?.let { builder.setLargeIcon(it) }

        if (case.isEmergency) {
            builder.setVibrate(longArrayOf(0, 400, 120, 400, 120, 600))
        } else if (case.isContrast) {
            builder.setVibrate(longArrayOf(0, 250, 150, 300))
        } else {
            builder.setVibrate(longArrayOf(0, 180, 100, 220))
        }

        manager.notify(notifId, builder.build())
    }

    fun showSessionExpiredNotification(context: Context) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val loginIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_login", true)
        }
        val loginPi = PendingIntent.getActivity(context, SESSION_NOTIF_ID, loginIntent, piFlags())

        val builder = NotificationCompat.Builder(context, CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_notif_nafis)
            .setColor(Color.parseColor("#F59E0B"))
            .setSubText("Nafis Monitor")
            .setContentTitle("انتهت جلسة النفيس")
            .setContentText("اضغط هنا لإعادة تسجيل الدخول واستمرار متابعة الحالات")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(loginPi)
            .setAutoCancel(true)

        loadLargeIcon(context)?.let { builder.setLargeIcon(it) }
        manager.notify(SESSION_NOTIF_ID, builder.build())
    }

    fun showShiftSummaryNotification(
        context: Context,
        totalNewCases: Int,
        emergencyCases: Int,
        durationMinutes: Long
    ) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(context, SUMMARY_NOTIF_ID, openAppIntent, piFlags())

        val hours = durationMinutes / 60
        val mins = durationMinutes % 60
        val durationText = if (hours > 0) "${hours}س ${mins}د" else "${mins} دقيقة"
        val summaryText = "المدة: $durationText • حالات جديدة: $totalNewCases • طوارئ: $emergencyCases"

        val builder = NotificationCompat.Builder(context, CHANNEL_SUMMARY)
            .setSmallIcon(R.drawable.ic_notif_nafis)
            .setColor(Color.parseColor("#10B981"))
            .setSubText("Nafis Monitor")
            .setContentTitle("ملخص الشيفت")
            .setContentText(summaryText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openAppPi)
            .setAutoCancel(true)

        loadLargeIcon(context)?.let { builder.setLargeIcon(it) }
        manager.notify(SUMMARY_NOTIF_ID, builder.build())
    }
}
