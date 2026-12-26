package com.yazan.core.voice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Sleep timer for background book reading and synced dubbing.
 */
class SleepTimer(private val scope: CoroutineScope) {
    private var timerJob: Job? = null

    fun schedule(minutes: Int, onExpire: () -> Unit) {
        cancel()
        if (minutes <= 0) return
        timerJob = scope.launch {
            delay(minutes * 60_000L)
            onExpire()
        }
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
    }

    val isActive: Boolean
        get() = timerJob?.isActive == true
}
