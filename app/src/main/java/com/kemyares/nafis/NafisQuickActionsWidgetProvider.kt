package com.kemyares.nafis

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews

class NafisQuickActionsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NafisQuickActionsWidgetProvider::class.java))
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun pacsIntent(context: Context, reqCode: Int, url: String): PendingIntent {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            return PendingIntent.getActivity(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val prefs = context.getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
            val summary = prefs.getString("widget_summary", "فحوصات: -- | CT: -- | MRI: -- | CR: --").orEmpty()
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

            val views = RemoteViews(context.packageName, R.layout.widget_nafis_actions)
            views.setInt(R.id.widget_actions_root, "setBackgroundResource", bgRes)
            views.setTextViewText(R.id.widget_actions_counts, summary)
            views.setTextViewText(R.id.widget_actions_updated, updated)

            val appIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val appPi = PendingIntent.getActivity(
                context,
                880,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_actions_root, appPi)
            views.setOnClickPendingIntent(R.id.btn_w_nafis, appPi)
            views.setOnClickPendingIntent(
                R.id.btn_w_today,
                pacsIntent(context, 881, "https://pacs.omegascaneg.com/viewer/#/list?studydate=today")
            )
            views.setOnClickPendingIntent(
                R.id.btn_w_ct,
                pacsIntent(context, 882, "https://pacs.omegascaneg.com/viewer/#/list?studydate=today&modality=ct")
            )
            views.setOnClickPendingIntent(
                R.id.btn_w_mr,
                pacsIntent(context, 883, "https://pacs.omegascaneg.com/viewer/#/list?studydate=today&modality=mr")
            )
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
