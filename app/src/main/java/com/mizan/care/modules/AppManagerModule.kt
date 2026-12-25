package com.mizan.care.modules

import android.content.Context
import android.content.pm.ApplicationInfo
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.RollbackStore
import com.mizan.care.core.ShellExecutor

data class AppEntry(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val isEnabled: Boolean,
    val isProtected: Boolean
)

object AppManagerModule {

    private val PROTECTED_PREFIXES = listOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.providers.",
        "com.samsung.android.honeyboard",
        "com.android.inputmethod",
        "moe.shizuku.privileged.api",
        "com.mizan.care"
    )

    fun isProtectedPackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg == "android") return true
        return PROTECTED_PREFIXES.any { pkg == it || pkg.startsWith("$it.") || pkg.startsWith(it) && it.endsWith(".") }
    }

    fun listInstalledApps(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(0)
        return apps.mapNotNull { info ->
            try {
                val label = pm.getApplicationLabel(info)?.toString()?.ifBlank { info.packageName }
                    ?: info.packageName
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                AppEntry(
                    packageName = info.packageName,
                    label = label,
                    isSystem = isSystem,
                    isEnabled = info.enabled,
                    isProtected = isProtectedPackage(info.packageName)
                )
            } catch (_: Throwable) {
                null
            }
        }.sortedWith(compareBy<AppEntry> { it.isProtected }.thenBy { it.label.lowercase() })
    }

    suspend fun disableForUser(
        app: AppEntry,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (app.isProtected) {
            return ModuleActionResult(false, "هذا التطبيق أساسي للنظام ومحمي من التعطيل.")
        }
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لتعطيل التطبيقات.")
        }
        val res = ShellExecutor.run("pm disable-user --user 0 ${app.packageName}", 10L)
        if (!res.ok) {
            return ModuleActionResult(false, "تعذر تعطيل ${app.label}.", res.stderr.ifBlank { res.stdout })
        }
        rollbackStore.record(
            title = "تعطيل تطبيق ${app.label} (${app.packageName})",
            undoCommand = "pm enable ${app.packageName}",
            category = "apps"
        )
        return ModuleActionResult(true, "تم تعطيل ${app.label} بأمان ويمكن استعادته في أي وقت.")
    }

    suspend fun enableForUser(packageName: String): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لإعادة تفعيل التطبيق.")
        }
        val res = ShellExecutor.run("pm enable $packageName", 10L)
        return if (res.ok) {
            ModuleActionResult(true, "تمت إعادة تفعيل $packageName بنجاح.")
        } else {
            val restore = ShellExecutor.run("cmd package install-existing $packageName", 10L)
            if (restore.ok) {
                ModuleActionResult(true, "تمت استعادة $packageName بنجاح.")
            } else {
                ModuleActionResult(false, "تعذر استعادة $packageName.", res.stderr)
            }
        }
    }

    suspend fun uninstallForUser(
        app: AppEntry,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (app.isProtected) {
            return ModuleActionResult(false, "هذا التطبيق أساسي للنظام ومحمي من الإزالة.")
        }
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لإزالة تطبيقات النظام للمستخدم.")
        }
        val res = ShellExecutor.run("pm uninstall -k --user 0 ${app.packageName}", 12L)
        if (!res.ok) {
            return ModuleActionResult(false, "تعذرت إزالة ${app.label}.", res.stderr.ifBlank { res.stdout })
        }
        rollbackStore.record(
            title = "إزالة ${app.label} للمستخدم (${app.packageName})",
            undoCommand = "cmd package install-existing ${app.packageName}",
            category = "apps"
        )
        return ModuleActionResult(true, "تمت إزالة ${app.label} للمستخدم الحالي مع حفظ خيار الاستعادة.")
    }
}
