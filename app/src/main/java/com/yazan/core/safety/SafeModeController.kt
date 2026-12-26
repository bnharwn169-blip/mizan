package com.yazan.core.safety

import android.content.Context
import android.provider.Settings
import com.yazan.core.state.YazanStateBus

/**
 * Temporarily pauses Accessibility & Wireless ADB exposure for banking or anti-cheat apps,
 * using WRITE_SECURE_SETTINGS (auto-granted via SelfBootstrap) to restore seamlessly.
 */
object SafeModeController {
    private var savedAccessibilityServices: String? = null

    fun toggle(context: Context): Boolean {
        val next = !YazanStateBus.state.value.safeModeEnabled
        setEnabled(context, next)
        return next
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val resolver = context.contentResolver
        val canWriteSecure = runCatching {
            val current = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            if (enabled) {
                savedAccessibilityServices = current
                Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
                Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
            } else {
                val restore = savedAccessibilityServices.orEmpty()
                if (restore.isNotBlank()) {
                    Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, restore)
                    Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                }
            }
            true
        }.getOrDefault(false)

        YazanStateBus.setSafeMode(enabled)
        if (!canWriteSecure) {
            YazanStateBus.emitToast(
                if (enabled) "تم تفعيل الوضع الآمن (أوقف Accessibility يدوياً إذا لزم)"
                else "تم إيقاف الوضع الآمن"
            )
        } else {
            YazanStateBus.emitToast(if (enabled) "الوضع الآمن مفعّل" else "تم استعادة صلاحيات يزن")
        }
    }
}
