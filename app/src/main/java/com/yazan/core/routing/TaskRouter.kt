package com.yazan.core.routing

import com.yazan.core.config.YazanApiKeyEntry
import com.yazan.core.config.YazanProviderType
import java.util.concurrent.ConcurrentHashMap

enum class YazanTaskType(val labelAr: String) {
    CODING("برمجة ومشاريع"),
    IMAGE_GEN("توليد صور"),
    VISION("رؤية الشاشة والتطبيقات"),
    AUDIO_STT("صوت وتفريغ لهجات"),
    RESEARCH("بحث وملفات طويلة"),
    QUICK("أمر سريع"),
}

class CircuitBreaker(private val defaultCooldownSeconds: Int = 60) {
    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val failureCounts = ConcurrentHashMap<String, Int>()

    fun isAvailable(keyId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val until = cooldownUntilMs[keyId] ?: return true
        return nowMs >= until
    }

    fun remainingCooldownSeconds(keyId: String, nowMs: Long = System.currentTimeMillis()): Long {
        val until = cooldownUntilMs[keyId] ?: return 0L
        return ((until - nowMs) / 1000L).coerceAtLeast(0L)
    }

    fun recordSuccess(keyId: String) {
        failureCounts.remove(keyId)
        cooldownUntilMs.remove(keyId)
    }

    fun recordFailure(keyId: String, httpStatus: Int, nowMs: Long = System.currentTimeMillis()) {
        val fails = (failureCounts[keyId] ?: 0) + 1
        failureCounts[keyId] = fails
        val baseSeconds = when (httpStatus) {
            429 -> defaultCooldownSeconds
            402, 403 -> defaultCooldownSeconds * 5
            in 500..599 -> 20
            else -> 30
        }
        val backoff = (baseSeconds * fails.coerceAtMost(4)).toLong() * 1000L
        cooldownUntilMs[keyId] = nowMs + backoff
    }
}

class KeyPoolManager(cooldownSeconds: Int = 60) {
    val circuitBreaker = CircuitBreaker(cooldownSeconds)

    fun orderedCandidates(
        allKeys: List<YazanApiKeyEntry>,
        taskType: YazanTaskType,
        smartRouting: Boolean,
    ): List<YazanApiKeyEntry> {
        val active = allKeys.filter { it.enabled && it.apiKey.isNotBlank() }
        val capabilityFiltered = when (taskType) {
            YazanTaskType.VISION -> active.filter { it.supportsVision }.ifEmpty { active }
            YazanTaskType.IMAGE_GEN -> active.filter { it.supportsImageGen }.ifEmpty { active }
            YazanTaskType.AUDIO_STT -> active.filter { it.supportsAudioStt }.ifEmpty { active }
            YazanTaskType.CODING, YazanTaskType.RESEARCH -> active.filter { it.supportsTools }.ifEmpty { active }
            YazanTaskType.QUICK -> active
        }
        val sorted = if (smartRouting) {
            capabilityFiltered.sortedBy { providerPriority(taskType, it.provider) }
        } else {
            capabilityFiltered
        }
        val available = sorted.filter { circuitBreaker.isAvailable(it.id) }
        return available.ifEmpty { sorted }
    }

    private fun providerPriority(taskType: YazanTaskType, provider: YazanProviderType): Int {
        val ranking = when (taskType) {
            YazanTaskType.CODING -> listOf(
                YazanProviderType.ANTHROPIC,
                YazanProviderType.OPENROUTER,
                YazanProviderType.DEEPSEEK,
                YazanProviderType.OPENAI,
                YazanProviderType.GEMINI,
                YazanProviderType.QWEN,
                YazanProviderType.GROQ,
                YazanProviderType.CUSTOM,
            )
            YazanTaskType.VISION -> listOf(
                YazanProviderType.GEMINI,
                YazanProviderType.OPENAI,
                YazanProviderType.ANTHROPIC,
                YazanProviderType.OPENROUTER,
                YazanProviderType.QWEN,
                YazanProviderType.CUSTOM,
            )
            YazanTaskType.AUDIO_STT -> listOf(
                YazanProviderType.GROQ,
                YazanProviderType.GEMINI,
                YazanProviderType.OPENAI,
                YazanProviderType.OPENROUTER,
                YazanProviderType.CUSTOM,
            )
            YazanTaskType.IMAGE_GEN -> listOf(
                YazanProviderType.GEMINI,
                YazanProviderType.OPENAI,
                YazanProviderType.OPENROUTER,
                YazanProviderType.CUSTOM,
            )
            YazanTaskType.RESEARCH -> listOf(
                YazanProviderType.GEMINI,
                YazanProviderType.OPENROUTER,
                YazanProviderType.DEEPSEEK,
                YazanProviderType.OPENAI,
                YazanProviderType.ANTHROPIC,
                YazanProviderType.CUSTOM,
            )
            YazanTaskType.QUICK -> listOf(
                YazanProviderType.GROQ,
                YazanProviderType.GEMINI,
                YazanProviderType.DEEPSEEK,
                YazanProviderType.OPENROUTER,
                YazanProviderType.QWEN,
                YazanProviderType.OPENAI,
                YazanProviderType.CUSTOM,
            )
        }
        val idx = ranking.indexOf(provider)
        return if (idx >= 0) idx else ranking.size
    }
}

object TaskRouter {
    fun classify(prompt: String, hasImage: Boolean = false, hasAudio: Boolean = false): YazanTaskType {
        val p = prompt.lowercase()
        if (hasAudio) return YazanTaskType.AUDIO_STT
        if (hasImage) return YazanTaskType.VISION
        return when {
            listOf("صورة", "ارسم", "شعار", "أيقونة", "generate image", "draw", "logo").any { p.contains(it) } ->
                YazanTaskType.IMAGE_GEN
            listOf("كود", "برمج", "مشروع", "موقع", "تطبيق", "خطأ", "bug", "code", "kotlin", "python", "gradle", "script").any { p.contains(it) } ->
                YazanTaskType.CODING
            listOf("شاشة", "زر", "اضغط", "فيديو", "capcut", "powerpoint", "سلايد", "screen", "tap").any { p.contains(it) } ->
                YazanTaskType.VISION
            listOf("ابحث", "لخّص", "لخص", "pdf", "كتاب", "ملزمة", "search", "summarize", "research").any { p.contains(it) } ->
                YazanTaskType.RESEARCH
            else -> YazanTaskType.QUICK
        }
    }
}
