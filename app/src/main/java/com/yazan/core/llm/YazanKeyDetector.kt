package com.yazan.core.llm

import com.yazan.core.config.YazanApiKeyEntry
import com.yazan.core.config.YazanProviderType
import com.yazan.core.config.YazanProxyConfig
import com.yazan.core.routing.SmartProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Automatically detects the AI provider from a pasted API key prefix
 * and fetches live available models from the provider's /models endpoint.
 */
object YazanKeyDetector {
    fun detectProvider(rawKey: String): YazanProviderType {
        val k = rawKey.trim()
        return when {
            k.startsWith("sk-or-v1-") || k.startsWith("sk-or-") -> YazanProviderType.OPENROUTER
            k.startsWith("gsk_") -> YazanProviderType.GROQ
            k.startsWith("AIza") -> YazanProviderType.GEMINI
            k.startsWith("sk-ant-") -> YazanProviderType.ANTHROPIC
            k.startsWith("sk-proj-") -> YazanProviderType.OPENAI
            k.startsWith("sk-") -> YazanProviderType.DEEPSEEK
            else -> YazanProviderType.OPENROUTER
        }
    }

    fun helpUrlFor(provider: YazanProviderType): String = when (provider) {
        YazanProviderType.DEEPSEEK -> "platform.deepseek.com/api_keys"
        YazanProviderType.OPENROUTER -> "openrouter.ai/keys"
        YazanProviderType.GROQ -> "console.groq.com/keys"
        YazanProviderType.GEMINI -> "aistudio.google.com/apikey"
        YazanProviderType.OPENAI -> "platform.openai.com/api-keys"
        YazanProviderType.ANTHROPIC -> "console.anthropic.com/settings/keys"
        YazanProviderType.QWEN -> "dashscope.console.aliyun.com"
        YazanProviderType.CUSTOM -> "OpenAI-Compatible Base URL"
    }

    suspend fun fetchLiveModels(
        entry: YazanApiKeyEntry,
        proxyConfig: YazanProxyConfig,
        limit: Int = 20,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (entry.provider == YazanProviderType.ANTHROPIC) {
                return@runCatching listOf(
                    "claude-sonnet-4-20250514",
                    "claude-3-7-sonnet-20250219",
                    "claude-3-5-haiku-20241022",
                )
            }
            val base = entry.baseUrl.trim().trimEnd('/').ifEmpty { entry.provider.defaultBaseUrl.trimEnd('/') }
            val endpoint = if (base.endsWith("/models")) base else "$base/models"
            val proxy = SmartProxy.resolveProxy(proxyConfig, entry.provider)
            val conn = (URL(endpoint).openConnection(proxy) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer ${entry.apiKey.trim()}")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("HTTP $code")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val data = JSONObject(body).optJSONArray("data") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until data.length()) {
                        val id = data.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                        if (id.isNotEmpty()) add(id)
                        if (size >= limit) break
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
    }
}
