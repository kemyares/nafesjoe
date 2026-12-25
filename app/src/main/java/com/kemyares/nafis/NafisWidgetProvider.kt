package com.kemyares.nafis

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class NafisWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NafisWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
            NafisQuickActionsWidgetProvider.refreshAll(context)
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val prefs = context.getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
            val summary = prefs.getString("widget_summary", "فحوصات: -- | CT: -- | MRI: -- | CR: --").orEmpty()
            val updated = prefs.getString("widget_updated", "اضغط لفتح التطبيق").orEmpty()

            val views = RemoteViews(context.packageName, R.layout.widget_nafis)
            views.setTextViewText(R.id.widget_counts, summary)
            views.setTextViewText(R.id.widget_updated, updated)

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                777,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
