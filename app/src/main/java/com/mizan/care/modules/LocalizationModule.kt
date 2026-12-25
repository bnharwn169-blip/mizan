package com.mizan.care.modules

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.RollbackStore
import com.mizan.care.core.ShellExecutor

data class LocalePreset(
    val tag: String,
    val label: String,
    val description: String
)

data class ModuleActionResult(
    val ok: Boolean,
    val message: String,
    val detail: String = ""
)

object LocalizationModule {

    val presets = listOf(
        LocalePreset("ar-YE", "العربية (اليمن)", "تنسيق وأرقام عربية متوافقة مع اليمن"),
        LocalePreset("ar-SA", "العربية (السعودية)", "الإعداد الأكثر شيوعاً في هواتف سامسونج وبيكسل"),
        LocalePreset("ar-EG", "العربية (مصر)", "مناسب لتطبيقات جوجل والمتجر"),
        LocalePreset("ar-AE", "العربية (الإمارات)", "تنسيق خليجي حديث"),
        LocalePreset("ar", "العربية (عامة)", "لغة عربية قياسية لجميع التطبيقات"),
        LocalePreset("en-US", "English (US)", "استعادة اللغة الإنجليزية الافتراضية")
    )

    suspend fun readCurrentSystemLocale(): String {
        if (!PrivilegeManager.isShellAvailable()) return ""
        val res = ShellExecutor.run("settings get system system_locales", 4L)
        return res.stdout.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
    }

    suspend fun grantChangeConfiguration(context: Context): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(
                ok = false,
                message = "يلزم تفعيل Shizuku لمنح صلاحية التعريب تلقائياً."
            )
        }
        val pkg = context.packageName
        val res = ShellExecutor.run("pm grant $pkg android.permission.CHANGE_CONFIGURATION", 10L)
        return if (res.ok) {
            ModuleActionResult(true, "تم منح صلاحية تغيير لغة النظام بنجاح.")
        } else {
            ModuleActionResult(
                false,
                "تعذر منح الصلاحية تلقائياً.",
                res.stderr.ifBlank { res.stdout }
            )
        }
    }

    suspend fun applySystemLocale(
        context: Context,
        localeTag: String,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(
                ok = false,
                message = "يلزم تفعيل Shizuku لتطبيق التعريب على النظام."
            )
        }

        val prevRes = ShellExecutor.run("settings get system system_locales", 5L)
        val previousLocale = prevRes.stdout.takeIf { it.isNotBlank() && it != "null" } ?: "en-US"

        grantChangeConfiguration(context)

        val setRes = ShellExecutor.run("settings put system system_locales $localeTag", 10L)
        if (!setRes.ok) {
            return ModuleActionResult(
                ok = false,
                message = "لم يسمح الروم بتعديل لغة النظام مباشرة.",
                detail = setRes.stderr.ifBlank { "استخدم خيار «تعريب جميع التطبيقات» بالأسفل كبديل فعّال." }
            )
        }

        rollbackStore.record(
            title = "تغيير لغة النظام إلى $localeTag (السابق: $previousLocale)",
            undoCommand = "settings put system system_locales $previousLocale",
            category = "locale"
        )

        return ModuleActionResult(
            ok = true,
            message = "تم تطبيق اللغة ($localeTag). أعد تشغيل الهاتف أو استخدم «تعريب جميع التطبيقات» للتطبيقات فوراً."
        )
    }

    /**
     * Forces Arabic (or selected locale) on every installed user app via Android 13+ Per-App Locale API.
     * Works even when the ROM itself stripped Arabic out of System Settings!
     */
    suspend fun applyLocaleToAllUserApps(
        context: Context,
        localeTag: String,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return ModuleActionResult(
                ok = false,
                message = "ميزة تعريب التطبيقات منفردةً تتطلب أندرويد 13 أو أحدث."
            )
        }
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(
                ok = false,
                message = "يلزم تفعيل Shizuku لتعريب جميع التطبيقات."
            )
        }

        val userApps = AppManagerModule.listInstalledApps(context)
            .filter { !it.isSystem && !it.isProtected && it.isEnabled }
            .map { it.packageName }

        if (userApps.isEmpty()) {
            return ModuleActionResult(false, "لم يتم العثور على تطبيقات مستخدم لتعريبها.")
        }

        var succeeded = 0
        val failedSamples = mutableListOf<String>()
        for (pkg in userApps) {
            val res = ShellExecutor.run("cmd locale set-app-locales $pkg --locales $localeTag", 5L)
            if (res.ok) {
                succeeded++
            } else if (failedSamples.size < 2) {
                failedSamples.add(pkg)
            }
        }

        if (succeeded > 0) {
            rollbackStore.record(
                title = "تعريب $succeeded تطبيق إلى $localeTag",
                undoCommand = userApps.joinToString(" && ") {
                    "cmd locale set-app-locales $it --locales \"\""
                },
                category = "locale"
            )
        }

        return ModuleActionResult(
            ok = succeeded > 0,
            message = if (succeeded > 0) {
                "تم تعريب $succeeded من أصل ${userApps.size} تطبيق إلى ($localeTag) حتى لو كانت العربية محذوفة من الروم."
            } else {
                "تعذر فرض اللغة على التطبيقات في هذا الروم."
            },
            detail = if (failedSamples.isNotEmpty()) "تطبيقات لم تقبل التغيير: ${failedSamples.joinToString(", ")}" else ""
        )
    }

    fun openLanguageSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_LOCALE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openAppInfoForLocale(context: Context, packageName: String): Boolean {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:$packageName"))
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
