package com.yazan.core.config

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

enum class YazanThemeMode { DARK, LIGHT, SYSTEM }

enum class YazanProviderType(
    val displayName: String,
    val defaultBaseUrl: String,
    val needsProxyInYemen: Boolean,
) {
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1", false),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com/v1", false),
    GROQ("Groq", "https://api.groq.com/openai/v1", false),
    QWEN("Qwen (DashScope)", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", false),
    GEMINI("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", true),
    OPENAI("OpenAI", "https://api.openai.com/v1", true),
    ANTHROPIC("Anthropic (Claude)", "https://api.anthropic.com/v1", true),
    CUSTOM("مخصص (OpenAI-Compatible)", "", false),
}

data class YazanApiKeyEntry(
    val id: String,
    val provider: YazanProviderType,
    val label: String,
    val apiKey: String,
    val baseUrl: String = provider.defaultBaseUrl,
    val preferredModel: String = "",
    val supportsVision: Boolean = true,
    val supportsTools: Boolean = true,
    val supportsImageGen: Boolean = false,
    val supportsAudioStt: Boolean = false,
    val enabled: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("provider", provider.name)
        put("label", label)
        put("apiKey", apiKey)
        put("baseUrl", baseUrl)
        put("preferredModel", preferredModel)
        put("supportsVision", supportsVision)
        put("supportsTools", supportsTools)
        put("supportsImageGen", supportsImageGen)
        put("supportsAudioStt", supportsAudioStt)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): YazanApiKeyEntry {
            val provider = runCatching {
                YazanProviderType.valueOf(obj.optString("provider", YazanProviderType.OPENROUTER.name))
            }.getOrDefault(YazanProviderType.OPENROUTER)
            return YazanApiKeyEntry(
                id = obj.optString("id"),
                provider = provider,
                label = obj.optString("label", provider.displayName),
                apiKey = obj.optString("apiKey"),
                baseUrl = obj.optString("baseUrl", provider.defaultBaseUrl),
                preferredModel = obj.optString("preferredModel"),
                supportsVision = obj.optBoolean("supportsVision", true),
                supportsTools = obj.optBoolean("supportsTools", true),
                supportsImageGen = obj.optBoolean("supportsImageGen", false),
                supportsAudioStt = obj.optBoolean("supportsAudioStt", false),
                enabled = obj.optBoolean("enabled", true),
            )
        }
    }
}

data class YazanProxyConfig(
    val enabled: Boolean = false,
    val smartRoutingOnlyBlocked: Boolean = true,
    val protocol: String = "HTTP", // HTTP or SOCKS5
    val host: String = "",
    val port: Int = 1080,
    val username: String = "",
    val password: String = "",
)

data class YazanSettings(
    val themeMode: YazanThemeMode = YazanThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val wakeWord: String = "يزن",
    val bubbleDefaultVisible: Boolean = true,
    val maxAgentSteps: Int = 20,
    val smartTaskRouting: Boolean = true,
    val autoFailoverOn429: Boolean = true,
    val cooldownSeconds: Int = 60,
    val autoUnloadLocalMinutes: Int = 3,
    val localGgufFileUri: String = "",
    val localGgufHfUrl: String = "",
    val defaultDubBufferSeconds: Float = 4.0f,
    val defaultOriginalAudioPercent: Int = 15,
    val telegramBotToken: String = "",
    val telegramAllowedChatId: String = "",
    val githubUpdateRepo: String = "bnharwn169-blip/mizan",
    val proxy: YazanProxyConfig = YazanProxyConfig(),
    val apiKeys: List<YazanApiKeyEntry> = emptyList(),
)

/**
 * Persistent settings store for Yazan. No daily token/cost cap by user choice;
 * only maxAgentSteps prevents runaway loops. Local GGUF is 100% user-chosen.
 */
class YazanConfig(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): YazanSettings {
        val raw = prefs.getString(KEY_JSON, null) ?: return YazanSettings()
        return runCatching { decodeSettings(JSONObject(raw)) }.getOrDefault(YazanSettings())
    }

    fun save(settings: YazanSettings) {
        prefs.edit().putString(KEY_JSON, encodeSettings(settings).toString()).apply()
    }

    fun exportJson(): String = encodeSettings(load()).toString(2)

    fun importJson(jsonString: String): Boolean {
        return runCatching {
            val parsed = decodeSettings(JSONObject(jsonString))
            save(parsed)
        }.isSuccess
    }

    fun encodeSettings(s: YazanSettings): JSONObject = JSONObject().apply {
        put("themeMode", s.themeMode.name)
        put("dynamicColor", s.dynamicColor)
        put("wakeWord", s.wakeWord)
        put("bubbleDefaultVisible", s.bubbleDefaultVisible)
        put("maxAgentSteps", s.maxAgentSteps)
        put("smartTaskRouting", s.smartTaskRouting)
        put("autoFailoverOn429", s.autoFailoverOn429)
        put("cooldownSeconds", s.cooldownSeconds)
        put("autoUnloadLocalMinutes", s.autoUnloadLocalMinutes)
        put("localGgufFileUri", s.localGgufFileUri)
        put("localGgufHfUrl", s.localGgufHfUrl)
        put("defaultDubBufferSeconds", s.defaultDubBufferSeconds.toDouble())
        put("defaultOriginalAudioPercent", s.defaultOriginalAudioPercent)
        put("telegramBotToken", s.telegramBotToken)
        put("telegramAllowedChatId", s.telegramAllowedChatId)
        put("githubUpdateRepo", s.githubUpdateRepo)
        put("proxy", JSONObject().apply {
            put("enabled", s.proxy.enabled)
            put("smartRoutingOnlyBlocked", s.proxy.smartRoutingOnlyBlocked)
            put("protocol", s.proxy.protocol)
            put("host", s.proxy.host)
            put("port", s.proxy.port)
            put("username", s.proxy.username)
            put("password", s.proxy.password)
        })
        put("apiKeys", JSONArray().apply {
            s.apiKeys.forEach { put(it.toJson()) }
        })
    }

    fun decodeSettings(obj: JSONObject): YazanSettings {
        val proxyObj = obj.optJSONObject("proxy") ?: JSONObject()
        val keysArr = obj.optJSONArray("apiKeys") ?: JSONArray()
        val keys = buildList {
            for (i in 0 until keysArr.length()) {
                val item = keysArr.optJSONObject(i) ?: continue
                add(YazanApiKeyEntry.fromJson(item))
            }
        }
        return YazanSettings(
            themeMode = runCatching {
                YazanThemeMode.valueOf(obj.optString("themeMode", YazanThemeMode.DARK.name))
            }.getOrDefault(YazanThemeMode.DARK),
            dynamicColor = obj.optBoolean("dynamicColor", false),
            wakeWord = obj.optString("wakeWord", "يزن"),
            bubbleDefaultVisible = obj.optBoolean("bubbleDefaultVisible", true),
            maxAgentSteps = obj.optInt("maxAgentSteps", 20).coerceIn(3, 100),
            smartTaskRouting = obj.optBoolean("smartTaskRouting", true),
            autoFailoverOn429 = obj.optBoolean("autoFailoverOn429", true),
            cooldownSeconds = obj.optInt("cooldownSeconds", 60).coerceIn(5, 600),
            autoUnloadLocalMinutes = obj.optInt("autoUnloadLocalMinutes", 3).coerceIn(1, 60),
            localGgufFileUri = obj.optString("localGgufFileUri", ""),
            localGgufHfUrl = obj.optString("localGgufHfUrl", ""),
            defaultDubBufferSeconds = obj.optDouble("defaultDubBufferSeconds", 4.0).toFloat().coerceIn(2f, 8f),
            defaultOriginalAudioPercent = obj.optInt("defaultOriginalAudioPercent", 15).coerceIn(0, 100),
            telegramBotToken = obj.optString("telegramBotToken", ""),
            telegramAllowedChatId = obj.optString("telegramAllowedChatId", ""),
            githubUpdateRepo = obj.optString("githubUpdateRepo", "bnharwn169-blip/mizan"),
            proxy = YazanProxyConfig(
                enabled = proxyObj.optBoolean("enabled", false),
                smartRoutingOnlyBlocked = proxyObj.optBoolean("smartRoutingOnlyBlocked", true),
                protocol = proxyObj.optString("protocol", "HTTP"),
                host = proxyObj.optString("host", ""),
                port = proxyObj.optInt("port", 1080),
                username = proxyObj.optString("username", ""),
                password = proxyObj.optString("password", ""),
            ),
            apiKeys = keys,
        )
    }

    companion object {
        private const val PREFS_NAME = "yazan_core_config"
        private const val KEY_JSON = "settings_json"

        const val HERMES_SYSTEM_PROMPT = """
أنت يزن (Yazan) — وكيل ذكاء اصطناعي هجومي وتنفيذي مستقل على أندرويد (بأسلوب Hermes Agent).
القواعد:
- نفّذ الأوامر مباشرة بدون حشو أو مقدمات أو تردد.
- اكتب أكواداً وأوامر كاملة وجاهزة للتنفيذ بدون placeholders.
- اختر الأداة الأنسب فقط (Lazy Tool Loading)، وأعطِ الأولوية لـ Android Intents ثم Wireless ADB ثم Accessibility/Vision.
- في المهام متعددة الخطوات اتبع: Plan -> Observe -> Act -> Verify.
- رد بنفس لغة المستخدم (العربية افتراضياً) مع وضع الأكواد/الأوامر بوضوح LTR.
- للعمليات الحساسة فقط (حذف ملفات، إرسال رسالة فعلية، تعطيل تطبيق نظام) اطلب تأكيداً بجملة واحدة قصيرة قبل التنفيذ.
"""
    }
}
