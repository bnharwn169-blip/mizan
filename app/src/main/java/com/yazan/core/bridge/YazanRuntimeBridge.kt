package com.yazan.core.bridge

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.ai.assistance.operit.api.chat.llmprovider.LlamaProvider
import com.ai.assistance.operit.core.chat.hooks.PromptTurn
import com.ai.assistance.operit.core.chat.hooks.PromptTurnKind
import com.ai.assistance.operit.core.tools.system.AndroidShellExecutor
import com.ai.assistance.operit.core.tools.system.shell.ShellExecutorFactory
import com.ai.assistance.operit.data.preferences.WakeWordPreferences
import com.ai.assistance.operit.services.FloatingChatService
import com.yazan.core.adb.MdnsAutoReconnect
import com.yazan.core.adb.SelfBootstrap
import com.yazan.core.adb.YazanPermissions
import com.yazan.core.config.YazanApiKeyEntry
import com.yazan.core.config.YazanConfig
import com.yazan.core.config.YazanSettings
import com.yazan.core.llm.LocalGgufImporter
import com.yazan.core.llm.YazanCloudClient
import com.yazan.core.llm.YazanHttpException
import com.yazan.core.llm.YazanKeyDetector
import com.yazan.core.llm.YazanLlmMessage
import com.yazan.core.routing.KeyPoolManager
import com.yazan.core.routing.TaskRouter
import com.yazan.core.safety.DryRunConfirm
import com.yazan.core.safety.SafeModeController
import com.yazan.core.safety.YazanDoctor
import com.yazan.core.state.YazanChatMessage
import com.yazan.core.state.YazanEvent
import com.yazan.core.state.YazanPhase
import com.yazan.core.state.YazanStateBus
import com.yazan.core.tools.ClipboardTool
import com.yazan.core.tools.MaintenanceTools
import com.yazan.core.tools.YazanToolExecutor
import com.yazan.core.voice.StreamingTts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Full, live runtime bridge for Yazan v1.1.0:
 * - Real HTTP/SSE cloud chat + tool-calling + automatic key failover (works immediately with DeepSeek, OpenRouter, Groq, Gemini, OpenAI, Claude, Qwen, Custom)
 * - Real local .gguf copy & LlamaProvider inference with automatic idle unloading
 * - Real permission checks, Shizuku/ADB Shell execution, Self-Bootstrap, and system FloatingChatService overlay
 */
class YazanRuntimeBridge(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val config = YazanConfig(appContext)
    private val keyPoolManager = KeyPoolManager(config.load().cooldownSeconds)
    private val tts = StreamingTts(appContext)
    private val wakePrefs = WakeWordPreferences(appContext)
    private val mdns = MdnsAutoReconnect(appContext) { host, port ->
        YazanStateBus.setAdbStatus(connected = true, endpoint = "$host:$port")
    }

    private var activeJob: Job? = null
    private var idleUnloadJob: Job? = null
    private var eventCollectorJob: Job? = null
    @Volatile private var activeLlamaProvider: LlamaProvider? = null
    @Volatile private var activeLlamaModelName: String? = null
    @Volatile private var pendingCommandAfterConfirm: String? = null
    @Volatile private var speakNextReply = false

    fun start() {
        AndroidShellExecutor.setContext(appContext)
        mdns.start()

        val settings = config.load()
        YazanStateBus.setBubbleVisible(settings.bubbleDefaultVisible)
        YazanStateBus.setWakeWordListening(true)
        refreshLiveStatuses()

        scope.launch {
            runCatching {
                wakePrefs.saveWakePhrase(settings.wakeWord.ifBlank { "يزن" })
                wakePrefs.saveAlwaysListeningEnabled(true)
            }
        }

        eventCollectorJob?.cancel()
        eventCollectorJob = scope.launch {
            YazanStateBus.events.collect { event ->
                when (event) {
                    is YazanEvent.EmergencyStop -> {
                        activeJob?.cancel()
                        activeJob = null
                        tts.stop()
                        runCatching { activeLlamaProvider?.cancelStreaming() }
                        YazanStateBus.emitToast("تم إيقاف المهمة فوراً")
                    }
                    is YazanEvent.VoiceCommand -> executeCommand(event.text)
                    is YazanEvent.SpeakDigest -> withContext(Dispatchers.Main) {
                        tts.speakNow(event.summary, flush = true)
                    }
                    is YazanEvent.HideBubble -> tts.stop()
                    else -> Unit
                }
            }
        }
    }

    fun refreshLiveStatuses() {
        val snap = YazanPermissions.snapshot(appContext)
        YazanStateBus.setAccessibilityActive(snap.accessibilityGranted)
        val settings = config.load()
        val label = when {
            settings.apiKeys.any { it.enabled && it.apiKey.isNotBlank() } -> {
                val first = settings.apiKeys.first { it.enabled && it.apiKey.isNotBlank() }
                first.provider.displayName
            }
            LocalGgufImporter.listInstalledModels().isNotEmpty() -> "محلي (GGUF)"
            else -> "أضف مفتاح API"
        }
        YazanStateBus.setActiveProvider(label)
    }

    fun restartMdnsScan() {
        mdns.stop()
        mdns.start()
        YazanStateBus.emitToast("جارٍ البحث عن منفذ Wireless Debugging...")
    }

    fun startSystemFloatingOverlay() {
        if (!YazanPermissions.snapshot(appContext).overlayGranted) {
            YazanStateBus.emitToast("امنح إذن الظهور فوق التطبيقات أولاً")
            YazanPermissions.openOverlaySettings(appContext)
            return
        }
        runCatching {
            val intent = Intent(appContext, FloatingChatService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
            YazanStateBus.emitToast("تم تشغيل الفقاعة العائمة فوق كل التطبيقات")
        }.onFailure {
            YazanStateBus.emitToast("تعذّر تشغيل الخدمة العائمة: ${it.message}")
        }
    }

    fun importLocalGguf(uri: Uri) {
        scope.launch {
            YazanStateBus.setPhase(YazanPhase.RUNNING, "استيراد نموذج GGUF")
            val result = LocalGgufImporter.importGguf(appContext, uri)
            result.onSuccess { imported ->
                val updated = config.load().copy(localGgufFileUri = imported.absolutePath)
                config.save(updated)
                refreshLiveStatuses()
                YazanStateBus.setPhase(YazanPhase.IDLE)
                postAssistantMessage(
                    text = "تم تثبيت النموذج المحلي بنجاح:\n${imported.fileName} (${imported.sizeBytes / (1024 * 1024)} MB)\nالمسار: ${imported.absolutePath}",
                    meta = "GGUF جاهز",
                )
            }.onFailure { err ->
                YazanStateBus.setPhase(YazanPhase.ERROR)
                postAssistantMessage(
                    text = "فشل استيراد النموذج المحلي: ${err.message}",
                    meta = "خطأ استيراد",
                    isError = true,
                )
            }
        }
    }

    fun testApiKey(entry: YazanApiKeyEntry, onResult: (String) -> Unit) {
        scope.launch {
            val res = YazanCloudClient.testKey(entry, config.load().proxy)
            val msg = res.getOrElse { "✗ ${it.message ?: "فشل الاتصال"}" }
            withContext(Dispatchers.Main) { onResult(msg) }
        }
    }

    /**
     * 1-tap connect: reads clipboard key, auto-detects provider from prefix,
     * tests live against the provider API, saves on success, and reports exact result.
     */
    fun quickConnectFromClipboard(onResult: (String, Boolean) -> Unit) {
        val raw = ClipboardTool.readText(appContext)?.trim().orEmpty()
        if (raw.length < 10) {
            onResult("انسخ مفتاح API أولاً ثم اضغط لصق وربط تلقائي", false)
            return
        }
        val detected = YazanKeyDetector.detectProvider(raw)
        val entry = YazanApiKeyEntry(
            id = UUID.randomUUID().toString(),
            provider = detected,
            label = "ربط سريع (${detected.displayName})",
            apiKey = raw,
            baseUrl = detected.defaultBaseUrl,
            preferredModel = YazanCloudClient.defaultModelFor(detected),
            supportsAudioStt = detected == com.yazan.core.config.YazanProviderType.GROQ || detected == com.yazan.core.config.YazanProviderType.GEMINI,
            supportsImageGen = detected == com.yazan.core.config.YazanProviderType.GEMINI || detected == com.yazan.core.config.YazanProviderType.OPENAI,
        )
        scope.launch {
            val res = YazanCloudClient.testKey(entry, config.load().proxy)
            res.onSuccess { okMsg ->
                val current = config.load()
                val updated = current.copy(apiKeys = listOf(entry) + current.apiKeys.filterNot { it.apiKey == raw })
                config.save(updated)
                refreshLiveStatuses()
                withContext(Dispatchers.Main) { onResult(okMsg, true) }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    onResult("تم التعرف على ${detected.displayName} لكن فشل الاختبار: ${err.message}", false)
                }
            }
        }
    }

    fun fetchModelsForKey(entry: YazanApiKeyEntry, onResult: (List<String>, String?) -> Unit) {
        scope.launch {
            val res = YazanKeyDetector.fetchLiveModels(entry, config.load().proxy)
            withContext(Dispatchers.Main) {
                res.onSuccess { list -> onResult(list, null) }
                    .onFailure { err -> onResult(emptyList(), err.message) }
            }
        }
    }

    fun executeVoiceCommand(spokenText: String) {
        speakNextReply = true
        executeCommand(spokenText)
    }

    fun speakText(text: String) {
        tts.speakNow(text.take(1200), flush = true)
    }

    fun stopSpeaking() {
        tts.stop()
    }

    fun updateSettings(transform: (YazanSettings) -> YazanSettings): YazanSettings {
        val updated = transform(config.load())
        config.save(updated)
        refreshLiveStatuses()
        scope.launch {
            runCatching { wakePrefs.saveWakePhrase(updated.wakeWord.ifBlank { "يزن" }) }
        }
        return updated
    }

    fun runSelfBootstrap() {
        activeJob?.cancel()
        YazanStateBus.clearStopFlag()
        YazanStateBus.setPhase(YazanPhase.RUNNING, "تهيئة الأذونات تلقائياً")
        activeJob = scope.launch {
            val (executor, perm) = ShellExecutorFactory.getHighestAvailableExecutor(appContext)
            if (!executor.isAvailable() || !perm.granted) {
                YazanStateBus.setPhase(YazanPhase.IDLE)
                postAssistantMessage(
                    text = "لم أجد صلاحية Shizuku أو Wireless ADB فعّالة بعد (${executor.getPermissionLevel()}: ${perm.reason}).\nافتح خيارات المطور ← التصحيح اللاسلكي أو فعّل Shizuku من مساحة العمل الكاملة، ثم اضغط منح الأذونات مرة أخرى.",
                    meta = "يحتاج صلاحية",
                    isError = true,
                )
                return@launch
            }
            val script = SelfBootstrap.buildJoinedScript(appContext.packageName)
            val res = executor.executeCommand(script)
            refreshLiveStatuses()
            YazanStateBus.setPhase(YazanPhase.IDLE)
            if (res.success) {
                postAssistantMessage("تم منح جميع الأذونات التلقائية وتعطيل Phantom Process Killer بنجاح عبر ${executor.getPermissionLevel()}.", meta = "Self-Bootstrap ✓")
            } else {
                postAssistantMessage("تنفّذ جزئياً أو فشل:\n${res.stderr.ifBlank { res.stdout }}", meta = "تنبيه", isError = true)
            }
        }
    }

    fun executeCommand(rawPrompt: String, forceLocal: Boolean = false) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return

        // Confirmation reply for sensitive command
        pendingCommandAfterConfirm?.let { pending ->
            val lower = prompt.lowercase()
            if (lower == "نعم" || lower == "موافق" || lower == "yes" || lower == "ok") {
                pendingCommandAfterConfirm = null
                postUserMessage(prompt)
                runShellDirect(pending)
                return
            } else if (lower == "لا" || lower == "إلغاء" || lower == "no" || lower == "cancel") {
                pendingCommandAfterConfirm = null
                postUserMessage(prompt)
                postAssistantMessage("تم إلغاء العملية الحساسة.", meta = "أمان")
                return
            }
        }

        if (YazanStateBus.handleSpokenControl(prompt)) return

        postUserMessage(prompt)
        val lower = prompt.lowercase()

        // Fast zero-token local handlers
        when {
            lower.contains("افحص نفسك") || lower == "doctor" || lower.contains("تشخيص يزن") -> {
                val items = YazanDoctor.run(appContext)
                val okCount = items.count { it.ok }
                val report = buildString {
                    appendLine("نتيجة الفحص: $okCount / ${items.size} جاهز")
                    items.forEach { appendLine("${if (it.ok) "✓" else "!"} ${it.titleAr}: ${it.detailAr}") }
                }.trim()
                postAssistantMessage(report, meta = "Doctor")
                return
            }
            lower.contains("وضع آمن") || lower.contains("safe mode") -> {
                val enabled = SafeModeController.toggle(appContext)
                postAssistantMessage(if (enabled) "تم تفعيل الوضع الآمن." else "تم إيقاف الوضع الآمن واستعادة الصلاحيات.", meta = "Safe Mode")
                return
            }
            lower.contains("نظّف الكاش") || lower.contains("نظف الكاش") || lower.contains("trim cache") -> {
                runShellDirect(MaintenanceTools.TRIM_CACHES, "تم تنظيف الكاش المؤقت.")
                return
            }
            lower.contains("انهيار") || lower.contains("crash") || lower.contains("logcat") -> {
                runShellDirect(MaintenanceTools.CRASH_LOGS, "آخر سجلات الانهيارات:")
                return
            }
            lower.contains("بطارية") || lower.contains("battery") -> {
                runShellDirect(MaintenanceTools.BATTERY_SUMMARY, "ملخص البطارية:")
                return
            }
            lower.contains("رام") || lower.contains("ذاكرة الجهاز") || lower.contains("meminfo") -> {
                runShellDirect(MaintenanceTools.MEMORY_SUMMARY, "ملخص الذاكرة:")
                return
            }
            lower.contains("اقرأ الشاشة") || lower.contains("ماذا على الشاشة") || lower == "read screen" -> {
                val svc = com.yazan.core.accessibility.YazanAccessibilityService.instance
                if (svc == null) {
                    postAssistantMessage("فعّل خدمة «يزن» في إعدادات إمكانية الوصول (Accessibility) لأقرأ الشاشة مباشرة.", meta = "Accessibility", isError = true)
                } else {
                    val summary = svc.dumpScreenSummary()
                    postAssistantMessage(summary, meta = "قراءة الشاشة")
                }
                return
            }
        }

        if (lower.startsWith("shell:") || lower.startsWith("adb:")) {
            val rawCmd = prompt.substringAfter(":").trim()
            val confirm = DryRunConfirm.inspectShellCommand(rawCmd)
            if (confirm != null) {
                pendingCommandAfterConfirm = rawCmd
                postAssistantMessage(confirm.summaryAr, meta = "تأكيد أمان")
                return
            }
            runShellDirect(rawCmd)
            return
        }

        activeJob?.cancel()
        YazanStateBus.clearStopFlag()
        YazanStateBus.setPhase(YazanPhase.THINKING, prompt.take(36))

        val settings = config.load()
        val effectivePrompt = if (listOf("المنسوخ", "حافظة", "clipboard").any { lower.contains(it) }) {
            val clip = ClipboardTool.readText(appContext)
            if (clip != null) "$prompt\n\n[محتوى الحافظة]:\n$clip" else prompt
        } else {
            prompt
        }

        val cloudKeys = if (forceLocal) {
            emptyList()
        } else {
            keyPoolManager.orderedCandidates(
                allKeys = settings.apiKeys,
                taskType = TaskRouter.classify(effectivePrompt),
                smartRouting = settings.smartTaskRouting,
            )
        }

        if (cloudKeys.isEmpty()) {
            // Try real local GGUF model via LlamaProvider
            runLocalLlama(effectivePrompt, settings)
            return
        }

        val replyId = UUID.randomUUID().toString()
        YazanStateBus.appendMessage(
            YazanChatMessage(
                id = replyId,
                isUser = false,
                text = "",
                meta = "جارٍ الاتصال...",
                isStreaming = true,
            )
        )

        activeJob = scope.launch {
            val priorHistory = YazanStateBus.state.value.messages
                .filter { it.id != replyId && !it.isError && it.text.isNotBlank() }
                .takeLast(12)
                .dropLast(1) // exclude current user msg (appended below)
                .map { YazanLlmMessage(if (it.isUser) "user" else "assistant", it.text) }

            val conversation = mutableListOf(
                YazanLlmMessage("system", YazanConfig.HERMES_SYSTEM_PROMPT.trim()),
            ).apply {
                addAll(priorHistory)
                add(YazanLlmMessage("user", effectivePrompt))
            }

            val errors = mutableListOf<String>()
            var succeeded = false
            val toolSchemas = YazanToolExecutor.buildOpenAiToolSchemas()

            for (entry in cloudKeys) {
                if (YazanStateBus.isStopRequested()) break
                val label = entry.provider.displayName
                YazanStateBus.setActiveProvider(label)
                YazanStateBus.setPhase(YazanPhase.RUNNING, label)
                YazanStateBus.updateMessage(replyId) {
                    it.copy(text = "", meta = "$label • جارٍ الرد...", isStreaming = true, isError = false)
                }

                try {
                    val streamed = StringBuilder()
                    var steps = 0
                    val maxSteps = settings.maxAgentSteps.coerceIn(1, 20)
                    var modelUsed = entry.preferredModel.ifBlank { YazanCloudClient.defaultModelFor(entry.provider) }

                    while (steps < maxSteps && !YazanStateBus.isStopRequested()) {
                        steps++
                        val result = YazanCloudClient.chatStream(
                            entry = entry,
                            proxyConfig = settings.proxy,
                            messages = conversation,
                            tools = if (steps < maxSteps) toolSchemas else null,
                            onChunk = { chunk ->
                                if (YazanStateBus.isStopRequested()) throw CancellationException("Stopped")
                                streamed.append(chunk)
                                YazanStateBus.updateMessage(replyId) {
                                    it.copy(text = streamed.toString(), meta = "$label • $modelUsed", isStreaming = true)
                                }
                            },
                        )
                        modelUsed = result.modelUsed

                        if (result.toolCalls.isEmpty()) {
                            break
                        }

                        // Execute real Android tool calls and loop back cleanly
                        conversation.add(YazanLlmMessage("assistant", result.text.ifBlank { "(تنفيذ أداة)" }))
                        for (tc in result.toolCalls) {
                            streamed.append("\n\n[أداة: ${tc.name}]\n")
                            YazanStateBus.updateMessage(replyId) {
                                it.copy(text = streamed.toString(), meta = "تنفيذ ${tc.name}...")
                            }
                            val toolOutput = YazanToolExecutor.execute(appContext, tc)
                            streamed.append("النتيجة: ${toolOutput.take(400)}\n")
                            YazanStateBus.updateMessage(replyId) {
                                it.copy(text = streamed.toString(), meta = "$label • $modelUsed")
                            }
                            conversation.add(YazanLlmMessage("user", "[نتيجة الأداة ${tc.name}]:\n$toolOutput"))
                        }
                    }

                    keyPoolManager.circuitBreaker.recordSuccess(entry.id)
                    val finalText = streamed.toString().trim().ifEmpty { "تم التنفيذ." }
                    YazanStateBus.updateMessage(replyId) {
                        it.copy(text = finalText, meta = "$label • $modelUsed", isStreaming = false, isError = false)
                    }
                    if (speakNextReply) {
                        speakNextReply = false
                        withContext(Dispatchers.Main) { tts.speakNow(finalText.take(600), flush = true) }
                    }
                    YazanStateBus.setPhase(YazanPhase.IDLE)
                    succeeded = true
                    break
                } catch (c: CancellationException) {
                    YazanStateBus.updateMessage(replyId) {
                        it.copy(text = it.text.ifBlank { "تم الإيقاف." }, meta = "متوقف", isStreaming = false)
                    }
                    YazanStateBus.setPhase(YazanPhase.IDLE)
                    throw c
                } catch (err: Throwable) {
                    val code = if (err is YazanHttpException) err.statusCode else 500
                    keyPoolManager.circuitBreaker.recordFailure(entry.id, code)
                    errors.add(err.message ?: "$label: فشل الاتصال")
                }
            }

            if (!succeeded && !YazanStateBus.isStopRequested()) {
                val installed = LocalGgufImporter.listInstalledModels()
                if (installed.isNotEmpty()) {
                    YazanStateBus.updateMessage(replyId) {
                        it.copy(text = "تعذّرت السحابة — جارٍ التحول التلقائي للنموذج المحلي ${installed.first().name}...", meta = "Failover محلي")
                    }
                    runLocalLlama(effectivePrompt, settings, replyId)
                } else {
                    YazanStateBus.setPhase(YazanPhase.ERROR)
                    YazanStateBus.updateMessage(replyId) {
                        it.copy(
                            text = "فشلت جميع المفاتيح السحابية:\n${errors.joinToString("\n")}",
                            meta = "خطأ اتصال",
                            isError = true,
                            isStreaming = false,
                        )
                    }
                }
            }
        }
    }

    private fun runLocalLlama(prompt: String, settings: YazanSettings, existingReplyId: String? = null) {
        val modelFile: File? = settings.localGgufFileUri
            .takeIf { it.isNotBlank() && File(it).exists() }
            ?.let { File(it) }
            ?: LocalGgufImporter.listInstalledModels().firstOrNull()

        val replyId = existingReplyId ?: UUID.randomUUID().toString().also { id ->
            YazanStateBus.appendMessage(YazanChatMessage(id, false, "", "نموذج محلي...", isStreaming = true))
        }

        if (modelFile == null) {
            YazanStateBus.setPhase(YazanPhase.ERROR)
            YazanStateBus.updateMessage(replyId) {
                it.copy(
                    text = "لا يوجد مفتاح API فعّال ولا ملف .gguf مستورد داخل التطبيق.\nاذهب إلى: الإعدادات ← النماذج والمفاتيح لإضافة مفتاح (مثل DeepSeek) أو استيراد ملف .gguf.",
                    meta = "بحاجة لإعداد",
                    isError = true,
                    isStreaming = false,
                )
            }
            return
        }

        activeJob = scope.launch {
            try {
                YazanStateBus.setActiveProvider(modelFile.name.take(18))
                YazanStateBus.setPhase(YazanPhase.RUNNING, "تشغيل محلي GGUF")
                YazanStateBus.updateMessage(replyId) {
                    it.copy(text = "جارٍ تحميل ${modelFile.name} داخل llama.cpp...", meta = "محلي", isStreaming = true)
                }

                val provider = if (activeLlamaModelName == modelFile.name && activeLlamaProvider != null) {
                    activeLlamaProvider!!
                } else {
                    activeLlamaProvider?.release()
                    LlamaProvider(
                        context = appContext,
                        modelName = modelFile.name,
                        sessionConfig = LocalGgufImporter.s24FeConfig(),
                    ).also {
                        activeLlamaProvider = it
                        activeLlamaModelName = modelFile.name
                    }
                }

                val buf = StringBuilder()
                val stream = provider.sendMessage(
                    context = appContext,
                    chatHistory = listOf(
                        PromptTurn(PromptTurnKind.SYSTEM, YazanConfig.HERMES_SYSTEM_PROMPT.trim()),
                        PromptTurn(PromptTurnKind.USER, prompt),
                    ),
                    stream = true,
                )
                stream.collect { chunk ->
                    if (YazanStateBus.isStopRequested()) throw CancellationException("Stopped")
                    buf.append(chunk)
                    YazanStateBus.updateMessage(replyId) {
                        it.copy(text = buf.toString(), meta = "محلي • ${modelFile.name}", isStreaming = true)
                    }
                }

                YazanStateBus.updateMessage(replyId) {
                    it.copy(text = buf.toString().trim().ifEmpty { "(رد فارغ من النموذج المحلي)" }, meta = "محلي • ${modelFile.name}", isStreaming = false)
                }
                YazanStateBus.setPhase(YazanPhase.IDLE)
                scheduleIdleLlamaUnload(settings.autoUnloadLocalMinutes)
            } catch (c: CancellationException) {
                YazanStateBus.setPhase(YazanPhase.IDLE)
                throw c
            } catch (err: Throwable) {
                YazanStateBus.setPhase(YazanPhase.ERROR)
                YazanStateBus.updateMessage(replyId) {
                    it.copy(
                        text = "تعذّر تشغيل النموذج المحلي ${modelFile.name}: ${err.message}",
                        meta = "خطأ محلي",
                        isError = true,
                        isStreaming = false,
                    )
                }
            }
        }
    }

    private fun scheduleIdleLlamaUnload(minutes: Int) {
        idleUnloadJob?.cancel()
        idleUnloadJob = scope.launch {
            delay(minutes.coerceAtLeast(1) * 60_000L)
            activeLlamaProvider?.release()
            activeLlamaProvider = null
            activeLlamaModelName = null
        }
    }

    private fun runShellDirect(command: String, prefix: String? = null) {
        activeJob?.cancel()
        YazanStateBus.clearStopFlag()
        YazanStateBus.setPhase(YazanPhase.RUNNING, command.take(36))
        activeJob = scope.launch {
            val (executor, perm) = ShellExecutorFactory.getHighestAvailableExecutor(appContext)
            if (!executor.isAvailable() || !perm.granted) {
                YazanStateBus.setPhase(YazanPhase.ERROR)
                postAssistantMessage(
                    text = "صلاحية Shell غير متاحة (${executor.getPermissionLevel()}: ${perm.reason}).\nافتح الإعدادات ← Wireless ADB والأذونات لربط Shizuku أو التصحيح اللاسلكي.",
                    meta = "صلاحية مطلوبة",
                    isError = true,
                )
                return@launch
            }
            val res = executor.executeCommand(command)
            val body = if (res.success) {
                val out = res.stdout.trim().take(1500)
                if (prefix != null && out.isNotEmpty()) "$prefix\n$out"
                else prefix ?: out.ifEmpty { "تم التنفيذ بنجاح." }
            } else {
                "فشل التنفيذ (${res.exitCode}): ${res.stderr.ifBlank { res.stdout }}"
            }
            YazanStateBus.setPhase(YazanPhase.IDLE)
            postAssistantMessage(body, meta = "${executor.getPermissionLevel()}", isError = !res.success)
        }
    }

    private fun postUserMessage(text: String) {
        YazanStateBus.appendMessage(YazanChatMessage(UUID.randomUUID().toString(), true, text))
    }

    private fun postAssistantMessage(text: String, meta: String = "", isError: Boolean = false) {
        YazanStateBus.appendMessage(
            YazanChatMessage(UUID.randomUUID().toString(), false, text, meta = meta, isError = isError)
        )
    }

    fun release() {
        activeJob?.cancel()
        idleUnloadJob?.cancel()
        eventCollectorJob?.cancel()
        activeLlamaProvider?.release()
        mdns.stop()
        tts.shutdown()
        scope.cancel()
    }
}
