package com.kemyares.nafis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class ExamCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastCount = prefs.getInt(KEY_LAST_UNCONFIRMED_COUNT, -1)

            // TODO: اربط الدالة دي بدالة جلب الفحوصات غير المؤكدة الحالية في مشروعك
            val currentCount = fetchCurrentUnconfirmedCount(applicationContext)

            if (lastCount != -1 && currentCount > lastCount) {
                val diff = currentCount - lastCount
                sendNewExamNotification(diff, currentCount)
            }

            prefs.edit().putInt(KEY_LAST_UNCONFIRMED_COUNT, currentCount).apply()
            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }

    /**
     * استبدل محتوى الدالة دي بنداء الـ API أو الـ Repository بتاع نفيس
     * اللي بيرجع عدد الفحوصات غير المؤكدة لليوم.
     */
    private suspend fun fetchCurrentUnconfirmedCount(context: Context): Int {
        // مثال: return NafisRepository(context).getTodayUnconfirmedExams().size
        return 0
    }

    private fun sendNewExamNotification(newCount: Int, totalCount: Int) {
        val manager =
            applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "تنبيهات الفحوصات الجديدة",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "إشعار بصوت خفيف عند دخول فحص غير مؤكد جديد"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }

        val launchIntent =
            applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                applicationContext,
                0,
                it.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val title = if (newCount == 1) "دخل فحص جديد غير مؤكد" else "دخلت $newCount فحوصات جديدة غير مؤكدة"
        val body = "إجمالي الفحوصات غير المؤكدة حالياً: $totalCount"

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val WORK_NAME = "nafis_exam_background_check"
        private const val CHANNEL_ID = "nafis_new_exam_channel"
        private const val NOTIFICATION_ID = 2026
        private const val PREFS_NAME = "nafis_monitor_prefs"
        private const val KEY_LAST_UNCONFIRMED_COUNT = "last_unconfirmed_count"

        /**
         * استدعِ الدالة دي مرة واحدة داخل onCreate() في MainActivity.
         */
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<ExamCheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
