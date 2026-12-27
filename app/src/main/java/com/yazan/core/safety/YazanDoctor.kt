package com.yazan.core.safety

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.yazan.core.config.YazanConfig
import com.yazan.core.state.YazanStateBus

data class DoctorCheckItem(
    val titleAr: String,
    val ok: Boolean,
    val detailAr: String,
)

/**
 * One-tap / voice-invocable self-diagnostics ("يزن، افحص نفسك").
 */
object YazanDoctor {
    fun run(context: Context): List<DoctorCheckItem> {
        val settings = YazanConfig(context).load()
        val state = YazanStateBus.state.value

        val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val overlayOk = Settings.canDrawOverlays(context)
        val secureOk = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED
        val hasKey = settings.apiKeys.any { it.enabled && it.apiKey.isNotBlank() }
        val hasLocal = settings.localGgufFileUri.isNotBlank() || settings.localGgufHfUrl.isNotBlank()
        val speechAvail = android.speech.SpeechRecognizer.isRecognitionAvailable(context)

        return listOf(
            DoctorCheckItem("التعرف الصوتي المباشر", speechAvail, if (speechAvail) "SpeechRecognizer جاهز" else "غير متوفر — فعّل Google Speech"),
            DoctorCheckItem("Wireless ADB (mDNS)", state.adbConnected, if (state.adbConnected) state.adbEndpoint else "غير متصل (يحتاج Wi-Fi واقتران أول)"),
            DoctorCheckItem("AccessibilityService", state.accessibilityActive, if (state.accessibilityActive) "نشط" else "متوقف أو في الوضع الآمن"),
            DoctorCheckItem("الظهور فوق التطبيقات", overlayOk, if (overlayOk) "ممنوح" else "يحتاج إذن Overlay"),
            DoctorCheckItem("المايكروفون وكلمة الإيقاظ", micOk, if (micOk) "ممنوح • «${settings.wakeWord}»" else "يحتاج إذن المايكروفون"),
            DoctorCheckItem("WRITE_SECURE_SETTINGS", secureOk, if (secureOk) "ممنوح (Safe Mode تلقائي)" else "يُمنح تلقائياً عند أول ADB"),
            DoctorCheckItem("مفاتيح السحابة (Failover)", hasKey, if (hasKey) "${settings.apiKeys.count { it.enabled }} مفاتيح فعّالة" else "لم تُضف مفاتيح بعد"),
            DoctorCheckItem("نموذج محلي (اختياري)", hasLocal, if (hasLocal) "مختار من المستخدم" else "غير مطلوب (اختياري)"),
        )
    }
}
