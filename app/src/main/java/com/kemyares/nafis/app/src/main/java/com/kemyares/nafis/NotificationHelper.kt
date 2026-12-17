package com.kemyares.nafis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

object NotificationHelper {
    private const val CHANNEL_ID = "nafis_new_cases"

    fun showNewCaseNotification(context: Context, case: RadiationCase) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "حالات النفيس الجديدة",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تنبيهات فورية عند تسجيل حالة أشعة جديدة على النفيس"
            }
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("حالة جديدة [${case.modality}] - ${case.patientId}")
            .setContentText("${case.patientName}\n${case.examName}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${case.patientName}\n${case.examName}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(case.orderId.toIntOrNull() ?: case.hashCode(), notification)
    }
}
