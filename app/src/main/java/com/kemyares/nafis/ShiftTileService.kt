package com.kemyares.nafis

import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Quick Settings Tile لتشغيل أو إيقاف وضع مراقبة الشيفت المباشر من شريط الإشعارات مباشرة.
 */
@RequiresApi(Build.VERSION_CODES.N)
class ShiftTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val prefs = getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean("live_shift_enabled", false)
        val nextState = !isEnabled

        prefs.edit().putBoolean("live_shift_enabled", nextState).apply()
        val intent = Intent(this, ShiftMonitorService::class.java)
        if (nextState) {
            ContextCompat.startForegroundService(this, intent)
        } else {
            stopService(intent)
        }
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val prefs = getSharedPreferences("nafis_prefs", Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean("live_shift_enabled", false)

        tile.state = if (isEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "شيفت النفيس"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (isEnabled) "شغال" else "متوقف"
        }
        tile.updateTile()
    }
}
