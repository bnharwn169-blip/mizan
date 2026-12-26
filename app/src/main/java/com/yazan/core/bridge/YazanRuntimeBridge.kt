package com.yazan.core.bridge

import android.content.Context
import android.net.Uri
import com.ai.assistance.operit.api.chat.EnhancedAIService
import com.ai.assistance.operit.core.chat.hooks.PromptTurn
import com.ai.assistance.operit.core.chat.hooks.PromptTurnKind
import com.ai.assistance.operit.core.tools.system.AndroidShellExecutor
import com.ai.assistance.operit.data.model.FunctionType
import com.ai.assistance.operit.data.preferences.WakeWordPreferences
import com.yazan.core.adb.MdnsAutoReconnect
import com.yazan.core.adb.SelfBootstrap
import com.yazan.core.config.YazanConfig
import com.yazan.core.config.YazanSettings
import com.yazan.core.routing.KeyPoolManager
import com.yazan.core.routing.TaskRouter
import com.yazan.core.routing.YazanTaskType
import com.yazan.core.safety.DryRunConfirm
import com.yazan.core.safety.SafeModeController
import com.yazan.core.safety.YazanDoctor
import com.yazan.core.state.YazanEvent
import com.yazan.core.state.YazanPhase
import com.yazan.core.state.YazanStateBus
import com.yazan.core.tools.ClipboardTool
import com.yazan.core.tools.LazyToolRegistry
import com.yazan.core.tools.MaintenanceTools
import com.yazan.core.voice.StreamingTts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Connects Yazan's calm v2 UI and com.yazan.core.* intelligence layer directly
 * into Operit 1's live native engines (EnhancedAIService, AndroidShellExecutor,
 * WakeWordPreferences, and TTS) with zero bloat.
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
    private var eventCollectorJob: Job? = null
    private var pendingCommandAfterConfirm: String? = null

    fun start() {
        AndroidShellExecutor.setContext(appContext)
        mdns.start()

        val settings = config.load()
        YazanStateBus.setBubbleVisible(settings.bubbleDefaultVisible)
        YazanStateBus.setWakeWordListening(true)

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
                        runCatching {
                            EnhancedAIService.getInstance(appContext).cancelConversation()
                        }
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

    fun restartMdnsScan() {
        mdns.stop()
        mdns.start()
        YazanStateBus.emitToast("جارٍ البحث عن منفذ Wireless Debugging...")
    }

    fun saveSelectedLocalGguf(uri: Uri) {
        val current = config.load()
        config.save(current.copy(localGgufFileUri = uri.toString()))
        YazanStateBus.emitToast("تم حفظ ملف النموذج المحلي")
    }

    fun updateSettings(transform: (YazanSettings) -> YazanSettings): YazanSettings {
        val updated = transform(config.load())
        config.save(updated)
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
            val script = SelfBootstrap.buildJoinedScript(appContext.packageName)
            val result = AndroidShellExecutor.executeShellCommand(script)
            val digest = if (result.success) {
                "تم منح الأذونات الأساسية وتعطيل Phantom Process Killer بنجاح."
            } else {
                "تعذّر التنفيذ التلقائي: ${result.stderr.ifBlank { "اربط Wireless ADB أو Shizuku أولاً" }}"
            }
            YazanStateBus.setPhase(YazanPhase.IDLE)
            YazanStateBus.emitDigest(digest)
        }
    }

    fun executeCommand(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return

        // Handle confirmation reply for pending sensitive action
        pendingCommandAfterConfirm?.let { pending ->
            val lower = prompt.lowercase()
            if (lower == "نعم" || lower == "موافق" || lower == "yes" || lower == "ok") {
                pendingCommandAfterConfirm = null
                runShellDirect(pending)
                return
            } else if (lower == "لا" || lower == "إلغاء" || lower == "no" || lower == "cancel") {
                pendingCommandAfterConfirm = null
                YazanStateBus.emitDigest("تم إلغاء العملية الحساسة.")
                return
            }
        }

        if (YazanStateBus.handleSpokenControl(prompt)) return

        val lower = prompt.lowercase()

        // Fast zero-token local handlers
        when {
            lower.contains("افحص نفسك") || lower == "doctor" || lower.contains("تشخيص يزن") -> {
                val items = YazanDoctor.run(appContext)
                val okCount = items.count { it.ok }
                val report = buildString {
                    appendLine("نتيجة الفحص: $okCount/${items.size} جاهز")
                    items.forEach { appendLine("${if (it.ok) "✓" else "!"} ${it.titleAr}: ${it.detailAr}") }
                }.trim()
                YazanStateBus.emitDigest(report)
                return
            }
            lower.contains("وضع آمن") || lower.contains("safe mode") -> {
                val enabled = SafeModeController.toggle(appContext)
                YazanStateBus.emitDigest(if (enabled) "تم تفعيل الوضع الآمن." else "تم إيقاف الوضع الآمن واستعادة الصلاحيات.")
                return
            }
            lower.contains("نظّف الكاش") || lower.contains("نظف الكاش") || lower.contains("trim cache") -> {
                runShellDirect(MaintenanceTools.TRIM_CACHES, "تم تنظيف الكاش المؤقت بنجاح.")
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
        }

        // Enrich with clipboard automatically when requested
        val effectivePrompt = if (listOf("المنسوخ", "حافظة", "clipboard").any { lower.contains(it) }) {
            val clip = ClipboardTool.readText(appContext)
            if (clip != null) "$prompt\n\n[محتوى الحافظة]:\n$clip" else prompt
        } else {
            prompt
        }

        // Check destructive shell guard if user passed raw shell syntax
        if (lower.startsWith("shell:") || lower.startsWith("adb:")) {
            val rawCmd = effectivePrompt.substringAfter(":").trim()
            val confirm = DryRunConfirm.inspectShellCommand(rawCmd)
            if (confirm != null) {
                pendingCommandAfterConfirm = rawCmd
                YazanStateBus.emitDigest(confirm.summaryAr)
                return
            }
            runShellDirect(rawCmd)
            return
        }

        // Dispatch to Operit's real streaming AIService with task routing & lazy tool filtering
        activeJob?.cancel()
        YazanStateBus.clearStopFlag()
        YazanStateBus.setPhase(YazanPhase.THINKING, effectivePrompt.take(40))

        activeJob = scope.launch {
            val settings = config.load()
            val taskType = TaskRouter.classify(effectivePrompt)
            val selectedTools = LazyToolRegistry.selectRelevant(effectivePrompt, taskType)
            val orderedKeys = keyPoolManager.orderedCandidates(
                allKeys = settings.apiKeys,
                taskType = taskType,
                smartRouting = settings.smartTaskRouting,
            )
            val activeLabel = orderedKeys.firstOrNull()?.let { "${it.provider.displayName}" } ?: "Operit"
            YazanStateBus.setActiveProvider(activeLabel)

            val toolSummary = selectedTools.joinToString("\n") { "- ${it.id}: ${it.description}" }
            val systemText = buildString {
                appendLine(YazanConfig.HERMES_SYSTEM_PROMPT.trim())
                appendLine()
                appendLine("[الأدوات المختارة لهذه المهمة فقط — Lazy Tool Loading]:")
                appendLine(toolSummary)
                appendLine()
                appendLine("[نوع المهمة]: ${taskType.labelAr} | [الحد الأقصى للخطوات]: ${settings.maxAgentSteps}")
            }

            val history = listOf(
                PromptTurn(kind = PromptTurnKind.SYSTEM, content = systemText),
                PromptTurn(kind = PromptTurnKind.USER, content = effectivePrompt),
            )

            val functionType = when (taskType) {
                YazanTaskType.VISION -> FunctionType.UI_CONTROLLER
                YazanTaskType.AUDIO_STT -> FunctionType.AUDIO_RECOGNITION
                YazanTaskType.RESEARCH -> FunctionType.SUMMARY
                else -> FunctionType.CHAT
            }

            val fullReply = StringBuilder()
            try {
                val aiService = EnhancedAIService.getAIServiceForFunction(appContext, functionType)
                YazanStateBus.setPhase(YazanPhase.RUNNING, taskType.labelAr)
                val stream = aiService.sendMessage(
                    context = appContext,
                    chatHistory = history,
                    stream = true,
                )
                stream.collect { chunk ->
                    if (YazanStateBus.isStopRequested()) throw CancellationException("User stop")
                    fullReply.append(chunk)
                    withContext(Dispatchers.Main) {
                        tts.appendToken(chunk)
                    }
                }
                withContext(Dispatchers.Main) { tts.flushRemaining() }
                orderedKeys.firstOrNull()?.let { keyPoolManager.circuitBreaker.recordSuccess(it.id) }
                val finalText = fullReply.toString().trim().ifEmpty { "تم تنفيذ الأمر." }
                YazanStateBus.setPhase(YazanPhase.IDLE)
                YazanStateBus.emitDigest(finalText.take(600))
            } catch (cancel: CancellationException) {
                YazanStateBus.setPhase(YazanPhase.IDLE)
                throw cancel
            } catch (error: Throwable) {
                orderedKeys.firstOrNull()?.let {
                    val code = if (error.message?.contains("429") == true) 429 else 500
                    keyPoolManager.circuitBreaker.recordFailure(it.id, code)
                }
                YazanStateBus.setPhase(YazanPhase.ERROR)
                YazanStateBus.emitDigest("حدث خطأ أثناء الاتصال بالنموذج: ${error.message ?: "تحقق من الإعدادات أو البروكسي"}")
            }
        }
    }

    private fun runShellDirect(command: String, prefix: String? = null) {
        activeJob?.cancel()
        YazanStateBus.clearStopFlag()
        YazanStateBus.setPhase(YazanPhase.RUNNING, command.take(36))
        activeJob = scope.launch {
            val res = AndroidShellExecutor.executeShellCommand(command)
            val body = if (res.success) {
                val out = res.stdout.trim().take(500)
                if (prefix != null && out.isNotEmpty()) "$prefix\n$out"
                else prefix ?: out.ifEmpty { "تم التنفيذ بنجاح." }
            } else {
                "تعذّر التنفيذ: ${res.stderr.ifBlank { "تحقق من اتصال Wireless ADB / Shizuku" }}"
            }
            YazanStateBus.setPhase(YazanPhase.IDLE)
            YazanStateBus.emitDigest(body)
        }
    }

    fun release() {
        activeJob?.cancel()
        eventCollectorJob?.cancel()
        mdns.stop()
        tts.shutdown()
        scope.cancel()
    }
}
