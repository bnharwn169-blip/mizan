package com.mizan.care.modules

import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.RollbackStore
import com.mizan.care.core.ShellExecutor

object OptimizationModule {

    suspend fun clearAllCaches(): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لمسح كاش جميع التطبيقات.")
        }
        val res = ShellExecutor.run("pm trim-caches 100G", 25L)
        return if (res.ok) {
            ModuleActionResult(true, "تم مسح الكاش المؤقت لجميع التطبيقات غير النشطة بنجاح.")
        } else {
            ModuleActionResult(false, "تعذر مسح الكاش الكامل.", res.stderr.ifBlank { res.stdout })
        }
    }

    suspend fun runArtOptimization(): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لتحسين وتجميع التطبيقات (ART).")
        }
        val res = ShellExecutor.run("cmd package bg-dexopt-job", 120L)
        return if (res.ok) {
            ModuleActionResult(true, "اكتمل تحسين أداء التطبيقات (ART bg-dexopt-job) بنجاح.")
        } else {
            val fallback = ShellExecutor.run("cmd package compile -m speed-profile -a", 120L)
            if (fallback.ok) {
                ModuleActionResult(true, "تم تسريع ملفات تشغيل التطبيقات (speed-profile) بنجاح.")
            } else {
                ModuleActionResult(false, "تعذر إكمال تحسين التطبيقات.", res.stderr.ifBlank { fallback.stderr })
            }
        }
    }

    suspend fun killBackgroundProcesses(): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لإيقاف العمليات العالقة في الخلفية.")
        }
        val res = ShellExecutor.run("am kill-all", 10L)
        return if (res.ok) {
            ModuleActionResult(true, "تم إيقاف العمليات المؤقتة العالقة في الخلفية.")
        } else {
            ModuleActionResult(false, "تعذر إيقاف العمليات.", res.stderr)
        }
    }

    suspend fun setAnimationScale(scale: String, rollbackStore: RollbackStore): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لتعديل سرعة الرسوميات.")
        }
        val prev = ShellExecutor.run("settings get global window_animation_scale", 4L).stdout
            .takeIf { it.isNotBlank() && it != "null" } ?: "1.0"

        val cmd = "settings put global window_animation_scale $scale && " +
            "settings put global transition_animation_scale $scale && " +
            "settings put global animator_duration_scale $scale"
        val res = ShellExecutor.run(cmd, 8L)
        if (!res.ok) {
            return ModuleActionResult(false, "تعذر تعديل سرعة الرسوميات.", res.stderr)
        }

        val undoCmd = "settings put global window_animation_scale $prev && " +
            "settings put global transition_animation_scale $prev && " +
            "settings put global animator_duration_scale $prev"
        rollbackStore.record(
            title = "ضبط سرعة الرسوميات إلى ${scale}x (السابق: ${prev}x)",
            undoCommand = undoCmd,
            category = "performance"
        )
        return ModuleActionResult(true, "تم ضبط سرعة الرسوميات إلى ${scale}x بنجاح.")
    }

    suspend fun resetDisplayOverrides(): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لإعادة ضبط أبعاد الشاشة.")
        }
        val res = ShellExecutor.run("wm size reset && wm density reset", 8L)
        return if (res.ok) {
            ModuleActionResult(true, "تمت إعادة ضبط دقة الشاشة وكثافتها إلى الافتراضي.")
        } else {
            ModuleActionResult(false, "تعذر إعادة الضبط.", res.stderr)
        }
    }

    suspend fun forceStopPackage(packageName: String): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لإيقاف التطبيق.")
        }
        val res = ShellExecutor.run("am force-stop $packageName", 8L)
        return if (res.ok) {
            ModuleActionResult(true, "تم إيقاف $packageName.")
        } else {
            ModuleActionResult(false, "تعذر إيقاف $packageName.", res.stderr)
        }
    }

    suspend fun restrictBackgroundBattery(
        packageName: String,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لتقييد استهلاك البطارية.")
        }
        val res = ShellExecutor.run("am set-standby-bucket $packageName restricted", 8L)
        if (!res.ok) {
            return ModuleActionResult(false, "تعذر تقييد $packageName.", res.stderr)
        }
        rollbackStore.record(
            title = "تقييد استهلاك البطارية في الخلفية لـ $packageName",
            undoCommand = "am set-standby-bucket $packageName active",
            category = "battery"
        )
        return ModuleActionResult(true, "تم تقييد نشاط $packageName في الخلفية.")
    }
}
