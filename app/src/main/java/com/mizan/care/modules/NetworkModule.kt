package com.mizan.care.modules

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.mizan.care.core.PrivilegeManager
import com.mizan.care.core.RollbackStore
import com.mizan.care.core.ShellExecutor
import kotlinx.coroutines.delay

data class ApnPreset(
    val country: String,
    val carrier: String,
    val name: String,
    val apn: String,
    val notes: String
)

data class DnsPreset(
    val id: String,
    val label: String,
    val mode: String,
    val specifier: String,
    val description: String
)

object NetworkModule {

    val apnPresets = listOf(
        ApnPreset("اليمن", "يمن موبايل (Yemen Mobile)", "Yemen Mobile", "ym", "المصادقة: PAP/CHAP حسب الشريحة"),
        ApnPreset("اليمن", "سبأفون (SabaFon)", "SabaFon Internet", "internet", "النوع: default,supl"),
        ApnPreset("اليمن", "يو (YOU)", "YOU Internet", "you", "تحقق من تفعيل البيانات والتجوال عند الحاجة"),
        ApnPreset("اليمن", "واي (Y Telecom)", "Y Internet", "internet", "النوع: default"),
        ApnPreset("السعودية", "STC", "JawalNet", "jawalnet.com.sa", "النوع: default,supl"),
        ApnPreset("السعودية", "Mobily", "Mobily Internet", "web2", "النوع: default"),
        ApnPreset("السعودية", "Zain KSA", "Zain", "zain", "النوع: default"),
        ApnPreset("مصر", "Vodafone EG", "Vodafone Internet", "internet.vodafone.net", "النوع: default"),
        ApnPreset("مصر", "Orange EG", "Orange Internet", "mobinilweb", "النوع: default"),
        ApnPreset("مصر", "Etisalat e&", "Etisalat", "etisalat", "النوع: default"),
        ApnPreset("الإمارات", "e& / Etisalat", "Etisalat Data", "etisalat.ae", "النوع: default"),
        ApnPreset("الإمارات", "du", "du Internet", "du", "النوع: default")
    )

    val dnsPresets = listOf(
        DnsPreset("auto", "تلقائي (النظام)", "opportunistic", "", "الوضع الافتراضي للأندرويد"),
        DnsPreset("cloudflare", "Cloudflare السريع", "hostname", "1dot1dot1dot1.cloudflare-dns.com", "أقل زمن استجابة وتصفح أسرع"),
        DnsPreset("adguard", "AdGuard مانع الإعلانات", "hostname", "dns.adguard-dns.com", "يقلل الإعلانات والمتتبعات في التطبيقات"),
        DnsPreset("google", "Google DNS", "hostname", "dns.google", "مستقر وموثوق"),
        DnsPreset("off", "إيقاف DNS الخاص", "off", "", "مفيد إذا كان الواي فاي العام يحجب الاتصال")
    )

    suspend fun refreshCellularRadio(): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(
                ok = false,
                message = "يلزم تفعيل Shizuku لإنعاش الشبكة والراديو تلقائياً."
            )
        }
        val offRes = ShellExecutor.run("cmd connectivity airplane-mode enable", 8L)
        delay(2200)
        val onRes = ShellExecutor.run("cmd connectivity airplane-mode disable", 8L)
        return if (offRes.ok && onRes.ok) {
            ModuleActionResult(true, "تم إنعاش شريحة الاتصال والراديو بنجاح.")
        } else {
            // Fallback: toggle mobile data
            ShellExecutor.run("svc data disable", 5L)
            delay(1500)
            val dataOn = ShellExecutor.run("svc data enable", 5L)
            if (dataOn.ok) {
                ModuleActionResult(true, "تم إعادة تشغيل بيانات الهاتف بنجاح.")
            } else {
                ModuleActionResult(false, "تعذر إعادة ضبط الشبكة تلقائياً.", onRes.stderr)
            }
        }
    }

    suspend fun restartWifi(): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لإعادة تشغيل الواي فاي برمجياً.")
        }
        ShellExecutor.run("svc wifi disable", 5L)
        delay(1200)
        val res = ShellExecutor.run("svc wifi enable", 5L)
        return if (res.ok) {
            ModuleActionResult(true, "تمت إعادة تشغيل الواي فاي بنجاح.")
        } else {
            ModuleActionResult(false, "تعذر إعادة تشغيل الواي فاي.", res.stderr)
        }
    }

    suspend fun applyPrivateDns(
        preset: DnsPreset,
        rollbackStore: RollbackStore
    ): ModuleActionResult {
        if (!PrivilegeManager.isShellAvailable()) {
            return ModuleActionResult(false, "يلزم تفعيل Shizuku لضبط Private DNS.")
        }
        val prevMode = ShellExecutor.run("settings get global private_dns_mode", 4L).stdout
            .takeIf { it.isNotBlank() && it != "null" } ?: "opportunistic"
        val prevSpec = ShellExecutor.run("settings get global private_dns_specifier", 4L).stdout
            .takeIf { it.isNotBlank() && it != "null" }.orEmpty()

        val cmd = if (preset.mode == "hostname" && preset.specifier.isNotBlank()) {
            "settings put global private_dns_mode hostname && settings put global private_dns_specifier ${preset.specifier}"
        } else {
            "settings put global private_dns_mode ${preset.mode}"
        }
        val res = ShellExecutor.run(cmd, 8L)
        if (!res.ok) {
            return ModuleActionResult(false, "تعذر تغيير DNS الخاص.", res.stderr)
        }

        val undoCmd = if (prevSpec.isNotBlank()) {
            "settings put global private_dns_mode $prevMode && settings put global private_dns_specifier $prevSpec"
        } else {
            "settings put global private_dns_mode $prevMode"
        }
        rollbackStore.record(
            title = "ضبط DNS الخاص إلى ${preset.label}",
            undoCommand = undoCmd,
            category = "network"
        )
        return ModuleActionResult(true, "تم تطبيق ${preset.label} بنجاح.")
    }

    suspend fun testConnectivity(): ModuleActionResult {
        val pingRes = ShellExecutor.run("ping -c 3 -W 2 1.1.1.1", 10L)
        if (!pingRes.ok) {
            return ModuleActionResult(
                ok = false,
                message = "فشل الوصول للإنترنت عبر Ping.",
                detail = pingRes.stderr.ifBlank { pingRes.stdout }
            )
        }
        val loss = Regex("(\\d+)% packet loss").find(pingRes.stdout)?.groupValues?.getOrNull(1) ?: "0"
        val avg = Regex("= [\\d.]+/([\\d.]+)/").find(pingRes.stdout)?.groupValues?.getOrNull(1) ?: "?"
        return ModuleActionResult(
            ok = true,
            message = "الاتصال سليم — المتوسط: ${avg}ms | الفقدان: $loss%",
            detail = pingRes.stdout
        )
    }

    fun openApnSettings(context: Context): Boolean {
        return try {
            context.startActivity(
                Intent(Settings.ACTION_APN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (_: Throwable) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun openHiddenRadioInfo(context: Context): Boolean {
        val candidates = listOf(
            ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo"),
            ComponentName("com.android.settings", "com.android.settings.RadioInfo")
        )
        for (comp in candidates) {
            try {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    component = comp
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return true
            } catch (_: Throwable) {
                // Try next OEM component
            }
        }
        return false
    }

    fun copyApnToClipboard(context: Context, preset: ApnPreset) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("APN", preset.apn))
    }
}
