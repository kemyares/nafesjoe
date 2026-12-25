package com.kemyares.nafis

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class NafisDetailedStatsWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            NafisWidgetProvider.refreshAll(context)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.kemyares.nafis.ACTION_WIDGET_REFRESH"

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NafisDetailedStatsWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun parseCount(summary: String, pattern: String): String {
            return Regex(pattern).find(summary)?.groupValues?.get(1) ?: "--"
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val prefs = context.getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
            val summary = prefs.getString("widget_summary", "").orEmpty()
            val updated = prefs.getString("widget_updated", "اضغط للتحديث").orEmpty()

            val style = prefs.getString("widget_style", "GLASS") ?: "GLASS"
            val bgRes = when (style) {
                "AMOLED" -> R.drawable.widget_bg_amoled
                "EMERALD" -> R.drawable.widget_bg_emerald
                "OCEAN" -> R.drawable.widget_bg_ocean
                "VIOLET" -> R.drawable.widget_bg_violet
                "SOLID" -> R.drawable.widget_bg
                else -> R.drawable.widget_bg_glass
            }

            val fontSize = prefs.getString("widget_font_size", "NORMAL") ?: "NORMAL"
            val numSp = when (fontSize) {
                "SMALL" -> 13f
                "LARGE" -> 20f
                else -> 16f
            }

            val views = RemoteViews(context.packageName, R.layout.widget_nafis_stats)
            views.setInt(R.id.widget_stats_root, "setBackgroundResource", bgRes)
            views.setTextViewTextSize(R.id.stat_total_val, android.util.TypedValue.COMPLEX_UNIT_SP, numSp)
            views.setTextViewTextSize(R.id.stat_ct_val, android.util.TypedValue.COMPLEX_UNIT_SP, numSp)
            views.setTextViewTextSize(R.id.stat_mr_val, android.util.TypedValue.COMPLEX_UNIT_SP, numSp)
            views.setTextViewTextSize(R.id.stat_cr_val, android.util.TypedValue.COMPLEX_UNIT_SP, numSp)
            views.setTextViewText(R.id.stat_total_val, parseCount(summary, """فحوصات:\s*(\d+)"""))
            views.setTextViewText(R.id.stat_ct_val, parseCount(summary, """CT:\s*(\d+)"""))
            views.setTextViewText(R.id.stat_mr_val, parseCount(summary, """MRI:\s*(\d+)"""))
            views.setTextViewText(R.id.stat_cr_val, parseCount(summary, """CR:\s*(\d+)"""))
            views.setTextViewText(R.id.widget_stats_updated, updated)

            val refreshIntent = Intent(context, NafisDetailedStatsWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                991,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_refresh, refreshPi)

            val appIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val appPi = PendingIntent.getActivity(
                context,
                990,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_stats_root, appPi)
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
