package com.kemyares.nafis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ShiftMonitorService : Service() {

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()
        startPolling()
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "nafis_live_shift"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "وضع الشيفت المباشر",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Nafis Monitor — وضع الشيفت شغال")
            .setContentText("يتم فحص الحالات الجديدة كل دقيقة")
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(999, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(999, notification)
        }
    }

    private fun startPolling() {
        serviceScope.launch {
            val prefs = getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
            while (isActive) {
                try {
                    val cookie = prefs.getString("session_cookie", "").orEmpty()
                    val notifyModality = prefs.getString("notify_modality", "ALL") ?: "ALL"
                    if (cookie.isNotBlank()) {
                        val repo = NafisRepository { cookie }
                        val cases = repo.fetchCases(status = 2, dateStr = repo.todayDateStr())
                        val seenIds = prefs.getStringSet("seen_order_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
                        val isFirstRun = !prefs.getBoolean("initialized", false)

                        for (c in cases) {
                            if (!seenIds.contains(c.orderId)) {
                                seenIds.add(c.orderId)
                                val matchesFilter = (notifyModality == "ALL" || c.modality == notifyModality)
                                if (!isFirstRun && matchesFilter) {
                                    NotificationHelper.showNewCaseNotification(applicationContext, c)
                                }
                            }
                        }

                        prefs.edit()
                            .putStringSet("seen_order_ids", seenIds)
                            .putBoolean("initialized", true)
                            .apply()
                    }
                } catch (_: Exception) {
                }
                delay(60_000L)
            }
        }
    }

    override fun onDestroy() {
        serviceJob.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
