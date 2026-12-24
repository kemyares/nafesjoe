package com.kemyares.nafis

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_MUTE = "com.kemyares.nafis.ACTION_MUTE"
        const val ACTION_STOP_SHIFT = "com.kemyares.nafis.ACTION_STOP_SHIFT"
        const val EXTRA_NOTIF_ID = "notif_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        when (intent.action) {
            ACTION_MUTE -> {
                prefs.edit()
                    .putBoolean("notifications_enabled", false)
                    .putBoolean("live_shift_enabled", false)
                    .apply()
                context.stopService(Intent(context, ShiftMonitorService::class.java))
                val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
                if (notifId != -1) manager.cancel(notifId)
                Toast.makeText(context, "تم كتم تنبيهات النفيس", Toast.LENGTH_SHORT).show()
            }

            ACTION_STOP_SHIFT -> {
                prefs.edit()
                    .putBoolean("live_shift_enabled", false)
                    .apply()
                context.stopService(Intent(context, ShiftMonitorService::class.java))
                Toast.makeText(context, "تم إيقاف وضع الشيفت المباشر", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
