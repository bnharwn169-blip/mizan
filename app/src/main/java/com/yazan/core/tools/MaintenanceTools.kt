package com.yazan.core.tools

/**
 * Lightweight, zero-bloat maintenance commands derived from Mizan lessons.
 * Invoked lazily on demand via Wireless ADB (uid 2000) without copying heavy UI.
 */
object MaintenanceTools {
    const val TRIM_CACHES = "pm trim-caches 2000M"
    const val CRASH_LOGS = "logcat -b crash -d -t 80"
    const val MEMORY_SUMMARY = "dumpsys meminfo | head -n 25"
    const val BATTERY_SUMMARY = "dumpsys battery"
    const val TOP_PROCESSES = "top -n 1 -b -m 10"

    fun disableBloatwareCommand(packageName: String): String =
        "pm disable-user --user 0 $packageName"

    fun restorePackageCommand(packageName: String): String =
        "pm enable $packageName"

    fun revokeAppOpCommand(packageName: String, op: String): String =
        "appops set $packageName $op ignore"

    fun findLatestDownloadCommand(extension: String = "pdf"): String =
        "ls -t /sdcard/Download/*.$extension 2>/dev/null | head -n 1"

    fun optimizeDexCommand(packageName: String): String =
        "cmd package compile -m speed-profile -f $packageName"
}
