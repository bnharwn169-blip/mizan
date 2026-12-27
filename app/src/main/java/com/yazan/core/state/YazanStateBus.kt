package com.yazan.core.state

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

enum class YazanPhase(val labelAr: String, val accentHex: Long) {
    IDLE("مستعد", 0xFF34D399),
    LISTENING("أستمع...", 0xFF38BDF8),
    THINKING("يفكر...", 0xFF38BDF8),
    RUNNING("ينفّذ...", 0xFF34D399),
    SAFE_MODE("وضع آمن", 0xFFF59E0B),
    ERROR("خطأ مؤقت", 0xFFF87171),
}

data class BackgroundTaskStatus(
    val id: String,
    val title: String,
    val progressPercent: Int,
    val detail: String = "",
    val isDone: Boolean = false,
)

data class YazanChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val meta: String = "",
    val isError: Boolean = false,
    val isStreaming: Boolean = false,
)

data class YazanRuntimeState(
    val phase: YazanPhase = YazanPhase.IDLE,
    val bubbleVisible: Boolean = true,
    val bubbleExpanded: Boolean = false,
    val safeModeEnabled: Boolean = false,
    val adbConnected: Boolean = false,
    val adbEndpoint: String = "",
    val accessibilityActive: Boolean = false,
    val wakeWordListening: Boolean = false,
    val activeProviderLabel: String = "تلقائي",
    val activeTaskTitle: String? = null,
    val lastVoiceDigest: String? = null,
    val messages: List<YazanChatMessage> = emptyList(),
    val backgroundTasks: List<BackgroundTaskStatus> = emptyList(),
)

sealed interface YazanEvent {
    data class VoiceCommand(val text: String) : YazanEvent
    data class ShowBubble(val startListening: Boolean = false) : YazanEvent
    data object HideBubble : YazanEvent
    data object EmergencyStop : YazanEvent
    data class ToggleSafeMode(val enabled: Boolean) : YazanEvent
    data class SpeakDigest(val summary: String) : YazanEvent
    data class ToastMessage(val text: String) : YazanEvent
}

/**
 * Single central state bus driving the borderless floating robot bubble,
 * persistent notification actions, and the calm Compose UI without drift.
 */
object YazanStateBus {
    private val _state = MutableStateFlow(YazanRuntimeState())
    val state: StateFlow<YazanRuntimeState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<YazanEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<YazanEvent> = _events.asSharedFlow()

    private val stopRequested = AtomicBoolean(false)

    fun setPhase(phase: YazanPhase, taskTitle: String? = null) {
        _state.update {
            it.copy(
                phase = if (it.safeModeEnabled && phase == YazanPhase.IDLE) YazanPhase.SAFE_MODE else phase,
                activeTaskTitle = taskTitle,
            )
        }
    }

    fun setBubbleVisible(visible: Boolean) {
        _state.update { it.copy(bubbleVisible = visible, bubbleExpanded = if (visible) it.bubbleExpanded else false) }
    }

    fun setBubbleExpanded(expanded: Boolean) {
        _state.update { it.copy(bubbleExpanded = expanded) }
    }

    fun setSafeMode(enabled: Boolean) {
        _state.update {
            it.copy(
                safeModeEnabled = enabled,
                phase = if (enabled) YazanPhase.SAFE_MODE else YazanPhase.IDLE,
            )
        }
        _events.tryEmit(YazanEvent.ToggleSafeMode(enabled))
    }

    fun setAdbStatus(connected: Boolean, endpoint: String = "") {
        _state.update { it.copy(adbConnected = connected, adbEndpoint = endpoint) }
    }

    fun setAccessibilityActive(active: Boolean) {
        _state.update { it.copy(accessibilityActive = active) }
    }

    fun setWakeWordListening(listening: Boolean) {
        _state.update { it.copy(wakeWordListening = listening) }
    }

    fun setActiveProvider(label: String) {
        _state.update { it.copy(activeProviderLabel = label) }
    }

    fun upsertBackgroundTask(task: BackgroundTaskStatus) {
        _state.update { current ->
            val next = current.backgroundTasks.toMutableList()
            val idx = next.indexOfFirst { it.id == task.id }
            if (idx >= 0) next[idx] = task else next.add(0, task)
            current.copy(backgroundTasks = next.take(10))
        }
    }

    fun removeBackgroundTask(id: String) {
        _state.update { current ->
            current.copy(backgroundTasks = current.backgroundTasks.filterNot { it.id == id })
        }
    }

    fun appendMessage(message: YazanChatMessage) {
        _state.update { current ->
            current.copy(messages = (current.messages + message).takeLast(80))
        }
    }

    fun updateMessage(id: String, transform: (YazanChatMessage) -> YazanChatMessage) {
        _state.update { current ->
            current.copy(
                messages = current.messages.map { if (it.id == id) transform(it) else it }
            )
        }
    }

    fun clearMessages() {
        _state.update { it.copy(messages = emptyList(), lastVoiceDigest = null) }
    }

    fun clearStopFlag() {
        stopRequested.set(false)
    }

    fun isStopRequested(): Boolean = stopRequested.get()

    fun triggerEmergencyStop() {
        stopRequested.set(true)
        _state.update {
            it.copy(
                phase = if (it.safeModeEnabled) YazanPhase.SAFE_MODE else YazanPhase.IDLE,
                activeTaskTitle = null,
                bubbleExpanded = false,
            )
        }
        _events.tryEmit(YazanEvent.EmergencyStop)
    }

    fun handleSpokenControl(rawText: String): Boolean {
        val normalized = rawText.trim().lowercase()
        return when {
            normalized == "اذهب" || normalized == "اختفي" || normalized == "go away" || normalized == "hide" -> {
                setBubbleVisible(false)
                _events.tryEmit(YazanEvent.HideBubble)
                true
            }
            normalized == "توقف" || normalized == "قف" || normalized == "stop" -> {
                triggerEmergencyStop()
                true
            }
            normalized.startsWith("يزن") || normalized == "hey yazan" || normalized == "yazan" -> {
                setBubbleVisible(true)
                _events.tryEmit(YazanEvent.ShowBubble(startListening = true))
                val remainder = normalized
                    .removePrefix("يزن")
                    .removePrefix("hey yazan")
                    .removePrefix("yazan")
                    .trim(',', ' ', '،', ':')
                if (remainder.isNotEmpty()) {
                    _events.tryEmit(YazanEvent.VoiceCommand(remainder))
                }
                true
            }
            else -> false
        }
    }

    fun emitDigest(summary: String) {
        _state.update { it.copy(lastVoiceDigest = summary) }
        _events.tryEmit(YazanEvent.SpeakDigest(summary))
    }

    fun emitToast(text: String) {
        _events.tryEmit(YazanEvent.ToastMessage(text))
    }
}
