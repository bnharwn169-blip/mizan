package com.yazan.core.llm

import com.yazan.core.config.YazanApiKeyEntry
import com.yazan.core.config.YazanProviderType
import com.yazan.core.config.YazanProxyConfig
import com.yazan.core.routing.SmartProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class YazanLlmMessage(
    val role: String, // "system", "user", "assistant", "tool"
    val content: String,
    val toolCallId: String? = null,
    val toolName: String? = null,
)

data class YazanToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

data class YazanLlmResult(
    val text: String,
    val toolCalls: List<YazanToolCall> = emptyList(),
    val providerUsed: String = "",
    val modelUsed: String = "",
)

class YazanHttpException(val statusCode: Int, message: String) : Exception(message)

/**
 * Direct, battle-tested HTTP/SSE client for Yazan.
 * Works immediately with DeepSeek, OpenRouter, Groq, Qwen, Gemini, OpenAI, Anthropic,
 * and any custom OpenAI-compatible endpoint — without relying on Operit's separate config store.
 */
object YazanCloudClient {
    fun defaultModelFor(provider: YazanProviderType): String = when (provider) {
        YazanProviderType.DEEPSEEK -> "deepseek-chat"
        YazanProviderType.OPENROUTER -> "deepseek/deepseek-chat"
        YazanProviderType.GROQ -> "llama-3.3-70b-versatile"
        YazanProviderType.QWEN -> "qwen-plus"
        YazanProviderType.GEMINI -> "gemini-2.5-flash"
        YazanProviderType.OPENAI -> "gpt-4.1-mini"
        YazanProviderType.ANTHROPIC -> "claude-sonnet-4-20250514"
        YazanProviderType.CUSTOM -> "gpt-4o-mini"
    }

    suspend fun chatStream(
        entry: YazanApiKeyEntry,
        proxyConfig: YazanProxyConfig,
        messages: List<YazanLlmMessage>,
        tools: JSONArray? = null,
        onChunk: suspend (String) -> Unit,
    ): YazanLlmResult = withContext(Dispatchers.IO) {
        val model = entry.preferredModel.trim().ifEmpty { defaultModelFor(entry.provider) }
        val baseUrl = entry.baseUrl.trim().trimEnd('/').ifEmpty { entry.provider.defaultBaseUrl.trimEnd('/') }
        if (baseUrl.isBlank()) {
            throw YazanHttpException(400, "رابط Base URL فارغ لمزود ${entry.provider.displayName}")
        }
        if (entry.apiKey.isBlank()) {
            throw YazanHttpException(401, "مفتاح API فارغ لمزود ${entry.provider.displayName}")
        }

        if (entry.provider == YazanProviderType.ANTHROPIC) {
            return@withContext callAnthropic(entry, baseUrl, model, proxyConfig, messages, onChunk)
        }

        val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val proxy = SmartProxy.resolveProxy(proxyConfig, entry.provider)
        val conn = (URL(endpoint).openConnection(proxy) as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "text/event-stream, application/json")
            setRequestProperty("Authorization", "Bearer ${entry.apiKey.trim()}")
            if (entry.provider == YazanProviderType.OPENROUTER) {
                setRequestProperty("HTTP-Referer", "https://github.com/bnharwn169-blip/mizan")
                setRequestProperty("X-Title", "Yazan Android Agent")
            }
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("stream", true)
            put("messages", JSONArray().apply {
                messages.forEach { msg ->
                    put(JSONObject().apply {
                        put("role", msg.role)
                        put("content", msg.content)
                        if (msg.role == "tool" && !msg.toolCallId.isNullOrBlank()) {
                            put("tool_call_id", msg.toolCallId)
                        }
                    })
                }
            })
            if (tools != null && tools.length() > 0 && entry.supportsTools) {
                put("tools", tools)
                put("tool_choice", "auto")
            }
        }

        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
                throw YazanHttpException(code, formatHttpError(entry.provider.displayName, code, errBody))
            }

            val contentType = conn.contentType?.lowercase().orEmpty()
            val fullText = StringBuilder()
            val toolCallBuilders = linkedMapOf<Int, Triple<StringBuilder, StringBuilder, StringBuilder>>()

            if (contentType.contains("text/event-stream")) {
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("data:")) continue
                        val data = trimmed.removePrefix("data:").trim()
                        if (data == "[DONE]") break
                        val json = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        val choices = json.optJSONArray("choices") ?: continue
                        val choice = choices.optJSONObject(0) ?: continue
                        val delta = choice.optJSONObject("delta") ?: choice.optJSONObject("message") ?: continue

                        val content = delta.optString("content", "")
                        if (content.isNotEmpty() && content != "null") {
                            fullText.append(content)
                            onChunk(content)
                        } else {
                            // DeepSeek Reasoner / thinking models stream reasoning_content before final answer
                            val reasoning = delta.optString("reasoning_content", "")
                            if (reasoning.isNotEmpty() && reasoning != "null" && fullText.isEmpty()) {
                                // Keep connection active; final content follows cleanly
                            }
                        }

                        val tcArray = delta.optJSONArray("tool_calls")
                        if (tcArray != null) {
                            for (i in 0 until tcArray.length()) {
                                val tc = tcArray.optJSONObject(i) ?: continue
                                val idx = tc.optInt("index", i)
                                val entryBuilder = toolCallBuilders.getOrPut(idx) {
                                    Triple(StringBuilder(), StringBuilder(), StringBuilder())
                                }
                                tc.optString("id").takeIf { it.isNotEmpty() }?.let { entryBuilder.first.append(it) }
                                val fn = tc.optJSONObject("function")
                                fn?.optString("name")?.takeIf { it.isNotEmpty() }?.let { entryBuilder.second.append(it) }
                                fn?.optString("arguments")?.takeIf { it.isNotEmpty() }?.let { entryBuilder.third.append(it) }
                            }
                        }
                    }
                }
            } else {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                val msg = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                val content = msg?.optString("content", "").orEmpty()
                if (content.isNotEmpty() && content != "null") {
                    fullText.append(content)
                    onChunk(content)
                }
                val tcArray = msg?.optJSONArray("tool_calls")
                if (tcArray != null) {
                    for (i in 0 until tcArray.length()) {
                        val tc = tcArray.optJSONObject(i) ?: continue
                        val fn = tc.optJSONObject("function") ?: continue
                        toolCallBuilders[i] = Triple(
                            StringBuilder(tc.optString("id", "call_$i")),
                            StringBuilder(fn.optString("name", "")),
                            StringBuilder(fn.optString("arguments", "{}")),
                        )
                    }
                }
            }

            val parsedCalls = toolCallBuilders.values.mapIndexedNotNull { idx, (idB, nameB, argsB) ->
                val name = nameB.toString().trim()
                if (name.isEmpty()) null
                else YazanToolCall(
                    id = idB.toString().ifBlank { "call_$idx" },
                    name = name,
                    argumentsJson = argsB.toString().ifBlank { "{}" },
                )
            }

            YazanLlmResult(
                text = fullText.toString(),
                toolCalls = parsedCalls,
                providerUsed = entry.provider.displayName,
                modelUsed = model,
            )
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun callAnthropic(
        entry: YazanApiKeyEntry,
        baseUrl: String,
        model: String,
        proxyConfig: YazanProxyConfig,
        messages: List<YazanLlmMessage>,
        onChunk: suspend (String) -> Unit,
    ): YazanLlmResult {
        val endpoint = if (baseUrl.endsWith("/messages")) baseUrl else "$baseUrl/messages"
        val proxy = SmartProxy.resolveProxy(proxyConfig, entry.provider)
        val conn = (URL(endpoint).openConnection(proxy) as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-api-key", entry.apiKey.trim())
            setRequestProperty("anthropic-version", "2023-06-01")
        }

        val systemText = messages.filter { it.role == "system" }.joinToString("\n") { it.content }
        val nonSystem = JSONArray().apply {
            messages.filter { it.role == "user" || it.role == "assistant" }.forEach { msg ->
                put(JSONObject().apply {
                    put("role", msg.role)
                    put("content", msg.content)
                })
            }
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", 2048)
            if (systemText.isNotBlank()) put("system", systemText)
            put("messages", nonSystem)
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
                it.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
                throw YazanHttpException(code, formatHttpError("Anthropic", code, errBody))
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val contentArr = json.optJSONArray("content") ?: JSONArray()
            val text = buildString {
                for (i in 0 until contentArr.length()) {
                    val block = contentArr.optJSONObject(i) ?: continue
                    if (block.optString("type") == "text") {
                        append(block.optString("text"))
                    }
                }
            }
            if (text.isNotEmpty()) onChunk(text)
            YazanLlmResult(text = text, providerUsed = "Anthropic", modelUsed = model)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun testKey(
        entry: YazanApiKeyEntry,
        proxyConfig: YazanProxyConfig,
    ): Result<String> = runCatching {
        val result = chatStream(
            entry = entry,
            proxyConfig = proxyConfig,
            messages = listOf(YazanLlmMessage("user", "قل: OK")),
            tools = null,
            onChunk = {},
        )
        "✓ يعمل (${result.providerUsed} • ${result.modelUsed})"
    }

    private fun formatHttpError(provider: String, code: Int, body: String): String {
        val detail = runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: body.take(180)
        }.getOrDefault(body.take(180))

        val hint = when (code) {
            401 -> "مفتاح API غير صحيح"
            402 -> "الرصيد منتهٍ (Insufficient Balance)"
            403 -> "ممنوع أو محجوب جغرافياً — جرّب البروكسي"
            404 -> "اسم النموذج أو الرابط غير صحيح"
            429 -> "تم تجاوز الحد المؤقت (Rate Limit)"
            else -> "خطأ HTTP $code"
        }
        return "$provider ($code): $hint${if (detail.isNotBlank()) " — $detail" else ""}"
    }
}
