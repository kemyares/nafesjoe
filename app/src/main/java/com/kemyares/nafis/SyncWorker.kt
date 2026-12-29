package com.kemyares.nafis

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)

        if (!prefs.getBoolean("notifications_enabled", true) || !NotificationHelper.isWithinShiftSchedule(applicationContext)) {
            return Result.success()
        }

        val cookie = prefs.getString("session_cookie", "").orEmpty()
        if (cookie.isBlank()) return Result.success()

        val notifyModality = prefs.getString("notify_modality", "ALL") ?: "ALL"

        return try {
            val repo = NafisRepository { cookie }
            val cases = repo.fetchCases(status = 2, dateStr = repo.todayDateStr())

            if (prefs.getBoolean("session_expired", false)) {
                prefs.edit().putBoolean("session_expired", false).apply()
            }

            if (cases.isEmpty()) return Result.success()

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

            val trimmedSeenIds = if (seenIds.size > 500) seenIds.toList().takeLast(500).toSet() else seenIds

            prefs.edit()
                .putStringSet("seen_order_ids", trimmedSeenIds)
                .putBoolean("initialized", true)
                .apply()

            Result.success()
        } catch (_: SessionExpiredException) {
            if (!prefs.getBoolean("session_expired", false)) {
                prefs.edit().putBoolean("session_expired", true).apply()
                NotificationHelper.showSessionExpiredNotification(applicationContext)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
