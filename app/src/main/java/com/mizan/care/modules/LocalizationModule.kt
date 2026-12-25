package com.mizan.care.modules

import android.content.Context
import android.content.Intent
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

        // Save previous locale for rollback
        val prevRes = ShellExecutor.run("settings get system system_locales", 5L)
        val previousLocale = prevRes.stdout.takeIf { it.isNotBlank() && it != "null" } ?: "en-US"

        grantChangeConfiguration(context)

        val setRes = ShellExecutor.run("settings put system system_locales $localeTag", 10L)
        if (!setRes.ok) {
            return ModuleActionResult(
                ok = false,
                message = "لم يسمح الروم بتعديل لغة النظام مباشرة.",
                detail = setRes.stderr.ifBlank { "قد تكون حزمة اللغة العربية غير مضمّنة في هذا الروم." }
            )
        }

        rollbackStore.record(
            title = "تغيير لغة النظام إلى $localeTag (السابق: $previousLocale)",
            undoCommand = "settings put system system_locales $previousLocale",
            category = "locale"
        )

        return ModuleActionResult(
            ok = true,
            message = "تم تطبيق اللغة ($localeTag). أعد تشغيل الهاتف لتحديث جميع التطبيقات والواجهات."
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
}
