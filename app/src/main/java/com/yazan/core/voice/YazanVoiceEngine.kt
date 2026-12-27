package com.yazan.core.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.yazan.core.state.YazanPhase
import com.yazan.core.state.YazanStateBus

data class VoiceDiagnostics(
    val micPermissionGranted: Boolean,
    val inlineRecognizerAvailable: Boolean,
    val summaryAr: String,
)

/**
 * Self-contained inline Arabic/English SpeechRecognizer engine with clear Arabic diagnostics
 * and automatic fallback signal when a device lacks built-in Google speech services.
 */
class YazanVoiceEngine(
    context: Context,
    private val onTranscript: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit,
    private val onFallbackIntentNeeded: () -> Unit,
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var listening = false

    fun diagnose(): VoiceDiagnostics {
        val mic = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val avail = SpeechRecognizer.isRecognitionAvailable(appContext)
        val summary = when {
            !mic -> "إذن المايكروفون غير ممنوح"
            !avail -> "خدمة التعرف الصوتي غير متوفرة — فعّل Google Speech أو استخدم نافذة الصوت البديلة"
            else -> "✓ المايكروفون والتعرف الصوتي جاهزان"
        }
        return VoiceDiagnostics(mic, avail, summary)
    }

    fun startListening(languageTag: String = "ar") {
        if (listening) {
            stopListening()
            return
        }
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onErrorMessage("امنح إذن المايكروفون أولاً")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onFallbackIntentNeeded()
            return
        }

        ensureRecognizer()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }
        runCatching {
            listening = true
            YazanStateBus.setPhase(YazanPhase.LISTENING, "أستمع الآن...")
            recognizer?.startListening(intent)
        }.onFailure {
            listening = false
            YazanStateBus.setPhase(YazanPhase.IDLE)
            onFallbackIntentNeeded()
        }
    }

    fun stopListening() {
        listening = false
        runCatching { recognizer?.stopListening() }
        if (YazanStateBus.state.value.phase == YazanPhase.LISTENING) {
            YazanStateBus.setPhase(YazanPhase.IDLE)
        }
    }

    fun destroy() {
        listening = false
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun ensureRecognizer() {
        if (recognizer != null) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    YazanStateBus.setPhase(YazanPhase.LISTENING, "تحدّث الآن...")
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    listening = false
                    YazanStateBus.setPhase(YazanPhase.THINKING, "معالجة الصوت...")
                }

                override fun onError(error: Int) {
                    listening = false
                    YazanStateBus.setPhase(YazanPhase.IDLE)
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "تعذّر تسجيل الصوت من المايكروفون"
                        SpeechRecognizer.ERROR_CLIENT -> "تم إلغاء الاستماع"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "إذن المايكروفون غير ممنوح"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "التعرف الصوتي يحتاج إنترنت (أو تنزيل حزمة العربية أوفلاين من إعدادات Google)"
                        SpeechRecognizer.ERROR_NO_MATCH -> "لم أفهم الكلام — قرّب الهاتف وحاول مجدداً"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "المعرّف الصوتي مشغول — أعد المحاولة بعد لحظة"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "لم أسمع صوتاً — اضغط المايكروفون وتحدّث"
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                            "حزمة اللغة العربية غير منزّلة — جارٍ فتح الطريقة البديلة"
                        else -> "خطأ في التعرف الصوتي ($error)"
                    }
                    if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                    ) {
                        onFallbackIntentNeeded()
                    } else {
                        onErrorMessage(msg)
                    }
                }

                override fun onResults(results: Bundle?) {
                    listening = false
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!text.isNullOrBlank()) {
                        onTranscript(text)
                    } else {
                        YazanStateBus.setPhase(YazanPhase.IDLE)
                        onErrorMessage("لم يتم التقاط نص واضح")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }
}
