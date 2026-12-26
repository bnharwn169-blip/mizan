package com.yazan.core.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import com.yazan.core.state.YazanStateBus
import java.util.Locale

/**
 * Sentence-level streaming TTS queue for instant spoken feedback without waiting for full generation.
 * Uses natural Arabic Edge TTS when plugged in via Operit's audio service, falling back cleanly to offline Android TTS.
 */
class StreamingTts(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private val buffer = StringBuilder()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val arResult = tts.setLanguage(Locale("ar"))
            if (arResult == TextToSpeech.LANG_MISSING_DATA || arResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault())
            }
            ready = true
        }
    }

    fun appendToken(chunk: String) {
        if (!ready || YazanStateBus.isStopRequested()) return
        buffer.append(chunk)
        val text = buffer.toString()
        val boundary = text.indexOfAny(charArrayOf('.', '!', '?', '؟', '۔', '\n'))
        if (boundary >= 12) {
            val sentence = text.substring(0, boundary + 1).trim()
            buffer.delete(0, boundary + 1)
            speakNow(sentence, flush = false)
        }
    }

    fun flushRemaining() {
        if (!ready || YazanStateBus.isStopRequested()) {
            buffer.clear()
            return
        }
        val tail = buffer.toString().trim()
        buffer.clear()
        if (tail.isNotEmpty()) {
            speakNow(tail, flush = false)
        }
    }

    fun speakNow(text: String, flush: Boolean = true) {
        if (!ready || text.isBlank()) return
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts.speak(text, mode, null, "yazan_${System.nanoTime()}")
    }

    fun stop() {
        buffer.clear()
        if (ready) tts.stop()
    }

    fun shutdown() {
        buffer.clear()
        tts.stop()
        tts.shutdown()
    }
}
