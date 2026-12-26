package com.yazan.core.adb

/**
 * Generates the single self-bootstrap script executed over Wireless ADB (uid 2000)
 * immediately after initial pairing to grant Yazan all required permissions and
 * harden Samsung One UI background stability.
 */
object SelfBootstrap {
    fun buildCommands(packageName: String): List<String> = listOf(
        "pm grant $packageName android.permission.WRITE_SECURE_SETTINGS",
        "pm grant $packageName android.permission.RECORD_AUDIO",
        "pm grant $packageName android.permission.POST_NOTIFICATIONS",
        "pm grant $packageName android.permission.READ_EXTERNAL_STORAGE",
        "pm grant $packageName android.permission.WRITE_EXTERNAL_STORAGE",
        "appops set $packageName SYSTEM_ALERT_WINDOW allow",
        "appops set $packageName MANAGE_EXTERNAL_STORAGE allow",
        "appops set $packageName GET_USAGE_STATS allow",
        "dumpsys deviceidle whitelist +$packageName",
        // Disable Android/Samsung Phantom Process Killer so Ubuntu & background agent stay alive
        "device_config set_sync_disabled_for_tests persistent",
        "device_config put activity_manager max_phantom_processes 2147483647",
    )

    fun buildJoinedScript(packageName: String): String =
        buildCommands(packageName).joinToString(" ; ")
}
