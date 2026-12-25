package com.mizan.care.service

import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.mizan.care.MizanApp
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.modules.ModesModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Notification-shade Quick Settings Tile to cycle Mizan usage modes with one tap:
 * Normal -> Gaming -> Ultra Battery -> Normal.
 */
class MizanModeTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val cycleOrder = listOf("normal", "gaming", "battery_ultra")

    override fun onStartListening() {
        super.onStartListening()
        updateTileLabel()
    }

    override fun onClick() {
        super.onClick()
        PrivilegeManager.refresh()
        if (!PrivilegeManager.isShellAvailable()) {
            Toast.makeText(this, "فعّل Shizuku أولاً لتبديل أوضاع ميزان", Toast.LENGTH_SHORT).show()
            return
        }

        val prefs = getSharedPreferences("mizan_state", Context.MODE_PRIVATE)
        val current = prefs.getString("active_mode", "normal") ?: "normal"
        val nextIndex = (cycleOrder.indexOf(current) + 1) % cycleOrder.size
        val nextId = cycleOrder[nextIndex]
        val nextPreset = ModesModule.presets.firstOrNull { it.id == nextId } ?: return

        val app = application as MizanApp
        scope.launch {
            val res = ModesModule.activateMode(nextPreset, app.rollbackStore)
            if (res.ok) {
                prefs.edit().putString("active_mode", nextId).apply()
                updateTileLabel()
            }
            Toast.makeText(this@MizanModeTileService, res.message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateTileLabel() {
        val tile = qsTile ?: return
        val prefs = getSharedPreferences("mizan_state", Context.MODE_PRIVATE)
        val current = prefs.getString("active_mode", "normal") ?: "normal"
        val preset = ModesModule.presets.firstOrNull { it.id == current }
        tile.label = when (current) {
            "gaming" -> "ميزان: ألعاب"
            "battery_ultra" -> "ميزان: توفير"
            else -> preset?.let { "ميزان: ${it.title.substringBefore(" ")}" } ?: "ميزان"
        }
        tile.state = if (current == "normal") Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
