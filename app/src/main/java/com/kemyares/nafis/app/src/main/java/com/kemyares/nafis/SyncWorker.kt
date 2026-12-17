package com.kemyares.nafis

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
        val cookie = prefs.getString("session_cookie", "").orEmpty()
        if (cookie.isBlank()) return Result.success()

        return try {
            val repo = NafisRepository { cookie }
            // مراقبة الحالات الجديدة (غير مؤكدة = 2)
            val cases = repo.fetchCases(status = 2, daysAgo = 0)
            if (cases.isEmpty()) return Result.success()

            val seenIds = prefs.getStringSet("seen_order_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
            val isFirstRun = !prefs.getBoolean("initialized", false)

            for (c in cases) {
                if (!seenIds.contains(c.orderId)) {
                    seenIds.add(c.orderId)
                    if (!isFirstRun) {
                        NotificationHelper.showNewCaseNotification(applicationContext, c)
                    }
                }
            }

            prefs.edit()
                .putStringSet("seen_order_ids", seenIds)
                .putBoolean("initialized", true)
                .apply()

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
