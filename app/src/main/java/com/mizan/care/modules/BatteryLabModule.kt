package com.mizan.care.modules

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.ShellExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class BatteryDrainerItem(
    val uid: String,
    val label: String,
    val mahEstimate: Float
)

data class BatteryLabReport(
    val levelPercent: Int = -1,
    val temperatureC: Float = -1f,
    val voltageMv: Int = -1,
    val currentMa: Int = 0,
    val powerWatts: Float = 0f,
    val charging: Boolean = false,
    val chargeSource: String = "بطارية",
    val healthLabel: String = "غير معروف",
    val topDrainers: List<BatteryDrainerItem> = emptyList()
)

object BatteryLabModule {

    /**
     * Pure Kotlin parser for `dumpsys batterystats --charged` estimated power lines.
     */
    fun parseTopDrainers(raw: String): List<BatteryDrainerItem> {
        if (raw.isBlank()) return emptyList()
        val pattern = Regex("""Uid\s+([a-zA-Z0-9_]+):\s+([0-9.]+)""")
        return pattern.findAll(raw)
            .mapNotNull { m ->
                val uid = m.groupValues[1]
                val mah = m.groupValues[2].toFloatOrNull() ?: return@mapNotNull null
                if (mah < 5f || uid == "0") return@mapNotNull null
                val label = when {
                    uid.startsWith("u0a") -> "تطبيق ($uid)"
                    uid == "1000" -> "نظام أندرويد (System)"
                    uid == "1041" -> "خدمة الصوت (Audio)"
                    else -> "خدمة نظام ($uid)"
                }
                BatteryDrainerItem(uid = uid, label = label, mahEstimate = mah)
            }
            .sortedByDescending { it.mahEstimate }
            .distinctBy { it.uid }
            .take(8)
            .toList()
    }

    suspend fun collect(context: Context): BatteryLabReport = withContext(Dispatchers.IO) {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = (intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val temp = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -10) ?: -10) / 10f
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val health = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        // Some OEMs return microamps (µA), others return milliamps (mA)
        val currentMa = if (abs(rawCurrent) > 10_000) rawCurrent / 1000 else rawCurrent
        val powerWatts = if (voltageMv > 0) (abs(currentMa) * voltageMv) / 1_000_000f else 0f

        val chargeSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "شاحن جداري (AC)"
            BatteryManager.BATTERY_PLUGGED_USB -> "منفذ USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "شحن لاسلكي"
            else -> "بطارية"
        }

        val healthLabel = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "جيدة"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "سخونة زائدة"
            BatteryManager.BATTERY_HEALTH_DEAD -> "تالفة"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "جهد مرتفع"
            else -> "غير معروف"
        }

        val drainers = if (PrivilegeManager.isShellAvailable()) {
            val res = ShellExecutor.run("dumpsys batterystats --charged | grep -m 40 'Uid '", 8L)
            if (res.ok) parseTopDrainers(res.stdout) else emptyList()
        } else {
            emptyList()
        }

        BatteryLabReport(
            levelPercent = if (level >= 0) (level * 100) / scale else -1,
            temperatureC = temp,
            voltageMv = voltageMv,
            currentMa = currentMa,
            powerWatts = powerWatts,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL,
            chargeSource = chargeSource,
            healthLabel = healthLabel,
            topDrainers = drainers
        )
    }
}
