package com.mizan.care.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.ShellExecutor
import java.util.Locale

object DiagnosticsEngine {

    suspend fun collect(context: Context): DeviceDiagnostics {
        val battery = readBattery(context)
        val memory = readMemory(context)
        val storage = readStorage()
        val ping = DiagnosticsParsers.parsePingMs(ShellExecutor.run("ping -c 1 -W 2 1.1.1.1", 5L).stdout)

        val operator = ShellExecutor.run("getprop gsm.operator.alpha", 4L).stdout
            .ifBlank { "غير متوفر" }
        val simState = ShellExecutor.run("getprop gsm.sim.state", 4L).stdout
            .ifBlank { "غير متوفر" }

        val webViewInfo = if (PrivilegeManager.isShellAvailable()) {
            val rawWv = ShellExecutor.run("dumpsys webviewupdate | head -n 8", 5L).stdout
            Regex("Current WebView package.*: (.+)").find(rawWv)?.groupValues?.getOrNull(1)
                ?: rawWv.lineSequence().firstOrNull { it.isNotBlank() }?.take(60)
                ?: "متوفر"
        } else {
            "يتطلب Shizuku"
        }

        val animScale = if (PrivilegeManager.isShellAvailable()) {
            ShellExecutor.run("settings get global window_animation_scale", 4L).stdout
                .toFloatOrNull() ?: 1.0f
        } else {
            1.0f
        }

        val crashes = if (PrivilegeManager.isShellAvailable()) {
            val exitRaw = ShellExecutor.run("dumpsys activity exit-info | head -n 250", 8L).stdout
            DiagnosticsParsers.parseExitInfo(exitRaw)
        } else {
            emptyList()
        }

        val (score, issues) = DiagnosticsParsers.computeHealthScore(
            battery = battery,
            memory = memory,
            storage = storage,
            crashCount = crashes.size,
            pingMs = ping
        )

        return DeviceDiagnostics(
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            currentLocale = Locale.getDefault().toLanguageTag(),
            battery = battery,
            memory = memory,
            storage = storage,
            networkOperator = operator,
            simState = simState,
            pingMs = ping,
            webViewInfo = webViewInfo,
            animationScale = animScale,
            recentCrashes = crashes,
            healthScore = score,
            issues = issues
        )
    }

    private suspend fun readBattery(context: Context): BatterySnapshot {
        if (PrivilegeManager.isShellAvailable()) {
            val raw = ShellExecutor.run("dumpsys battery", 5L).stdout
            val parsed = DiagnosticsParsers.parseBattery(raw)
            if (parsed.levelPercent >= 0) return parsed
        }
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (intent == null) return BatterySnapshot()
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -10) / 10f
        val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)
        val healthText = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "جيدة"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "سخونة زائدة"
            BatteryManager.BATTERY_HEALTH_DEAD -> "تالفة"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "جهد مرتفع"
            else -> "غير معروف"
        }
        return BatterySnapshot(
            levelPercent = if (level >= 0) (level * 100) / scale else -1,
            temperatureC = temp,
            voltageMv = voltage,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL,
            healthLabel = healthText
        )
    }

    private fun readMemory(context: Context): MemorySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return MemorySnapshot(
            totalMb = info.totalMem / (1024L * 1024L),
            availableMb = info.availMem / (1024L * 1024L)
        )
    }

    private fun readStorage(): StorageSnapshot {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val avail = stat.availableBlocksLong * stat.blockSizeLong
            StorageSnapshot(
                totalGb = total / (1024f * 1024f * 1024f),
                freeGb = avail / (1024f * 1024f * 1024f)
            )
        } catch (_: Throwable) {
            StorageSnapshot()
        }
    }
}
