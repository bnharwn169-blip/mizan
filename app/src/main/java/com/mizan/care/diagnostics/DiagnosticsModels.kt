package com.mizan.care.diagnostics

data class BatterySnapshot(
    val levelPercent: Int = -1,
    val temperatureC: Float = -1f,
    val voltageMv: Int = -1,
    val charging: Boolean = false,
    val healthLabel: String = "غير معروف"
)

data class MemorySnapshot(
    val totalMb: Long = 0L,
    val availableMb: Long = 0L
) {
    val usedPercent: Int
        get() = if (totalMb <= 0L) 0 else (((totalMb - availableMb) * 100L) / totalMb).toInt().coerceIn(0, 100)
}

data class StorageSnapshot(
    val totalGb: Float = 0f,
    val freeGb: Float = 0f
) {
    val usedPercent: Int
        get() = if (totalGb <= 0f) 0 else (((totalGb - freeGb) * 100f) / totalGb).toInt().coerceIn(0, 100)
}

data class CrashItem(
    val packageName: String,
    val reason: String,
    val summary: String
)

data class DeviceDiagnostics(
    val model: String = "",
    val androidVersion: String = "",
    val currentLocale: String = "",
    val battery: BatterySnapshot = BatterySnapshot(),
    val memory: MemorySnapshot = MemorySnapshot(),
    val storage: StorageSnapshot = StorageSnapshot(),
    val networkOperator: String = "غير متوفر",
    val simState: String = "غير متوفر",
    val pingMs: Int = -1,
    val webViewInfo: String = "غير متاح",
    val animationScale: Float = 1.0f,
    val recentCrashes: List<CrashItem> = emptyList(),
    val healthScore: Int = 100,
    val issues: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)
