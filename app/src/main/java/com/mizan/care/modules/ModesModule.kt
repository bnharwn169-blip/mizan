package com.mizan.care.modules

import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.RollbackStore
import com.mizan.care.core.ShellExecutor

data class UsageModePreset(
    val id: String,
    val title: String,
    val summary: String,
    val actions: List<String>,
    val commands: List<String>
)

/**
 * One-tap smart usage modes replacing manual Android Routines via Shizuku UID 2000.
 */
object ModesModule {

    val presets = listOf(
        UsageModePreset(
            id = "gaming",
            title = "وضع الألعاب (Gaming)",
            summary = "أقصى سلاسة واستقرار وتفريغ للرام ومنع الإشعارات المزعجة.",
            actions = listOf(
                "سرعة الرسوميات 0.0x (استجابة فورية)",
                "تفريغ الرام والعمليات المؤقتة",
                "تفعيل عدم الإزعاج لمنع التنبيهات العائمة",
                "رفع معدل التحديث لأعلى قيمة مدعومة"
            ),
            commands = listOf(
                "am kill-all",
                "settings put global window_animation_scale 0.0",
                "settings put global transition_animation_scale 0.0",
                "settings put global animator_duration_scale 0.0",
                "settings put global zen_mode 1",
                "settings put system peak_refresh_rate 120.0",
                "settings put system min_refresh_rate 120.0"
            )
        ),
        UsageModePreset(
            id = "battery_ultra",
            title = "توفير الطاقة العميق",
            summary = "يطيل عمر البطارية في السفر أو عند انخفاض الشحن.",
            actions = listOf(
                "تفعيل وضع توفير الطاقة (Battery Saver)",
                "خفض معدل التحديث إلى 60Hz",
                "مهلة إطفاء الشاشة 30 ثانية",
                "إيقاف العمليات العالقة في الخلفية"
            ),
            commands = listOf(
                "settings put global low_power 1",
                "settings put system peak_refresh_rate 60.0",
                "settings put system min_refresh_rate 60.0",
                "settings put system screen_off_timeout 30000",
                "am kill-all"
            )
        ),
        UsageModePreset(
            id = "sleep",
            title = "وضع النوم (Sleep)",
            summary = "يهدئ الشاشة والأصوات ويحول العرض إلى رمادي لتقليل إجهاد العين.",
            actions = listOf(
                "تفعيل عدم الإزعاج (المنبهات فقط)",
                "تحويل الشاشة للأبيض والأسود (Grayscale)",
                "خفض مهلة الشاشة إلى 15 ثانية"
            ),
            commands = listOf(
                "settings put global zen_mode 3",
                "settings put secure accessibility_display_daltonizer_enabled 1",
                "settings put secure accessibility_display_daltonizer 0",
                "settings put system screen_off_timeout 15000"
            )
        ),
        UsageModePreset(
            id = "work_focus",
            title = "وضع العمل والتركيز",
            summary = "يمنع التشتت مع سرعة تصفح عالية واستقرار الشاشة.",
            actions = listOf(
                "تفعيل عدم الإزعاج للأولوية فقط",
                "سرعة الرسوميات 0.5x للسرعة",
                "مهلة الشاشة دقيقتين",
                "تفعيل Cloudflare DNS السريع"
            ),
            commands = listOf(
                "settings put global zen_mode 1",
                "settings put global window_animation_scale 0.5",
                "settings put global transition_animation_scale 0.5",
                "settings put global animator_duration_scale 0.5",
                "settings put system screen_off_timeout 120000",
                "settings put global private_dns_mode hostname",
                "settings put global private_dns_specifier 1dot1dot1dot1.cloudflare-dns.com"
            )
        ),
        UsageModePreset(
            id = "driving",
            title = "وضع القيادة والسفر",
            summary = "رؤية واضحة وشاشة نشطة بدون انقطاع أثناء الملاحة.",
            actions = listOf(
                "إبقاء الشاشة نشطة 5 دقائق",
                "إطفاء Wi-Fi لمنع البحث عن شبكات عشوائية",
                "تفعيل بيانات الهاتف",
                "DNS سريع للخرائط والملاحة"
            ),
            commands = listOf(
                "settings put system screen_off_timeout 300000",
                "svc wifi disable",
                "svc data enable",
                "settings put global private_dns_mode hostname",
                "settings put global private_dns_specifier 1dot1dot1dot1.cloudflare-dns.com"
            )
        ),
        UsageModePreset(
            id = "cinema",
            title = "وضع السينما والمشاهدة",
            summary = "مشاهدة متواصلة بدون انطفاء شاشة أو إشعارات مزعجة.",
            actions = listOf(
                "تفعيل عدم الإزعاج",
                "مهلة الشاشة 10 دقائق",
                "تفريغ الكاش المؤقت للذاكرة"
            ),
            commands = listOf(
                "settings put global zen_mode 1",
                "settings put system screen_off_timeout 600000",
                "am kill-all"
            )
        ),
        UsageModePreset(
            id = "privacy",
            title = "درع الخصوصية ومنع الإعلانات",
            summary = "حظر المتتبعات والإعلانات على مستوى النظام.",
            actions = listOf(
                "تفعيل AdGuard Private DNS على مستوى الهاتف",
                "إيقاف مشاركة تشخيصات النظام"
            ),
            commands = listOf(
                "settings put global private_dns_mode hostname",
                "settings put global private_dns_specifier dns.adguard-dns.com",
                "settings put global send_action_app_error 0"
            )
        ),
        UsageModePreset(
            id = "normal",
            title = "الوضع المتوازن (استعادة الطبيعي)",
            summary = "يعيد جميع الأوضاع (الشاشة، الألوان، عدم الإزعاج، الطاقة، السرعة) للوضع القياسي.",
            actions = listOf(
                "إيقاف عدم الإزعاج ووضع توفير الطاقة",
                "إلغاء الأبيض والأسود وإعادة الألوان",
                "إعادة سرعة الرسوميات 1.0x ومهلة الشاشة دقيقة",
                "إعادة DNS للوضع التلقائي"
            ),
            commands = listOf(
                "settings put global zen_mode 0",
                "settings put global low_power 0",
                "settings put secure accessibility_display_daltonizer_enabled 0",
                "settings put global window_animation_scale 1.0",
                "settings put global transition_animation_scale 1.0",
                "settings put global animator_duration_scale 1.0",
                "settings put system screen_off_timeout 60000",
                "settings put global private_dns_mode opportunistic",
                "svc wifi enable"
            )
        )
    )

    suspend fun activateMode(
        mode: UsageModePreset,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لتشغيل أوضاع الاستخدام.")
        }

        var succeeded = 0
        var lastError = ""
        for (cmd in mode.commands) {
            val res = ShellExecutor.run(cmd, 8L)
            if (res.ok) {
                succeeded++
            } else {
                lastError = res.stderr.ifBlank { res.stdout }
            }
        }

        if (succeeded > 0 && mode.id != "normal") {
            val restoreCmd = presets.first { it.id == "normal" }.commands.joinToString(" ; ")
            rollbackStore.record(
                title = "تفعيل ${mode.title}",
                undoCommand = restoreCmd,
                category = "modes"
            )
        }

        return ModuleActionResult(
            ok = succeeded > 0,
            message = if (succeeded > 0) {
                "تم تفعيل ${mode.title} ($succeeded/${mode.commands.size} إعدادات)."
            } else {
                "تعذر تفعيل ${mode.title}."
            },
            detail = if (succeeded < mode.commands.size && lastError.isNotBlank()) lastError else ""
        )
    }
}
