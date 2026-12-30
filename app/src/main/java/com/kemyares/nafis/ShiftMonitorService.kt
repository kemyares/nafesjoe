package com.kemyares.nafis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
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
    private var pollingJob: Job? = null

    private var shiftStartTimeMs: Long = 0L
    private var shiftNewCasesCount: Int = 0
    private var shiftEmergencyCount: Int = 0
    private var summaryShown: Boolean = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (shiftStartTimeMs == 0L) {
            shiftStartTimeMs = System.currentTimeMillis()
            shiftNewCasesCount = 0
            shiftEmergencyCount = 0
            summaryShown = false
            getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("live_shift_enabled", true)
                .putLong("shift_started_at", shiftStartTimeMs)
                .apply()
        }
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

        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(this, 9991, openAppIntent, piFlags)

        val stopIntent = Intent(this, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_STOP_SHIFT
        }
        val stopPi = PendingIntent.getBroadcast(this, 9992, stopIntent, piFlags)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notif_nafis)
            .setColor(Color.parseColor("#00B4D8"))
            .setSubText("Nafis Monitor")
            .setContentTitle("وضع الشيفت شغال")
            .setContentText("يتم فحص الحالات الجديدة كل دقيقة • الجديدة: $shiftNewCasesCount")
            .setContentIntent(openAppPi)
            .addAction(0, "إيقاف", stopPi)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(999, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(999, notification)
        }
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob = serviceScope.launch {
            val prefs = getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
            while (isActive) {
                try {
                    val cookie = prefs.getString("session_cookie", "").orEmpty()
                    val notifyModality = prefs.getString("notify_modality", "ALL") ?: "ALL"
                    val notifEnabled = prefs.getBoolean("notifications_enabled", true)

                    if (cookie.isNotBlank()) {
                        val repo = NafisRepository { cookie }
                        val cases = repo.fetchCases(status = 2, dateStr = repo.todayDateStr())

                        if (prefs.getBoolean("session_expired", false)) {
                            prefs.edit().putBoolean("session_expired", false).apply()
                        }

                        val seenIds = prefs.getStringSet("seen_order_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
                        val isFirstRun = !prefs.getBoolean("initialized", false)
                        var addedThisCycle = 0

                        for (c in cases) {
                            if (!seenIds.contains(c.orderId)) {
                                seenIds.add(c.orderId)
                                val matchesFilter = (notifyModality == "ALL" || c.modality == notifyModality)
                                if (!isFirstRun && notifEnabled && matchesFilter) {
                                    NotificationHelper.showNewCaseNotification(applicationContext, c)
                                    shiftNewCasesCount++
                                    if (c.isEmergency) shiftEmergencyCount++
                                    addedThisCycle++
                                }
                            }
                        }

                        val trimmedSeenIds = if (seenIds.size > 500) seenIds.toList().takeLast(500).toSet() else seenIds

                        prefs.edit()
                            .putStringSet("seen_order_ids", trimmedSeenIds)
                            .putBoolean("initialized", true)
                            .apply()

                        if (addedThisCycle > 0) {
                            startForegroundNotification()
                        }
                    }
                } catch (_: SessionExpiredException) {
                    prefs.edit()
                        .putBoolean("session_expired", true)
                        .putBoolean("live_shift_enabled", false)
                        .apply()
                    NotificationHelper.showSessionExpiredNotification(applicationContext)
                    stopSelf()
                    return@launch
                } catch (_: Exception) {
                }
                delay(60_000L)
            }
        }
    }

    private fun showSummaryIfNeeded() {
        if (summaryShown || shiftStartTimeMs == 0L) return
        summaryShown = true
        val durationMin = ((System.currentTimeMillis() - shiftStartTimeMs) / 60_000L).coerceAtLeast(1L)
        NotificationHelper.showShiftSummaryNotification(
            applicationContext,
            totalNewCases = shiftNewCasesCount,
            emergencyCases = shiftEmergencyCount,
            durationMinutes = durationMin
        )
        getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("live_shift_enabled", false)
            .apply()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        showSummaryIfNeeded()
        stopSelf()
    }

    override fun onDestroy() {
        showSummaryIfNeeded()
        serviceJob.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
