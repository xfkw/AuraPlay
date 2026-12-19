package com.example.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val stopAtEndOfTrack: Boolean = false
)

class SleepTimerController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null

    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    private var onFadeVolume: ((Float) -> Unit)? = null
    private var onTimerExpired: (() -> Unit)? = null

    fun bindCallbacks(
        onFadeVolume: (Float) -> Unit,
        onTimerExpired: () -> Unit
    ) {
        this.onFadeVolume = onFadeVolume
        this.onTimerExpired = onTimerExpired
    }

    fun startCountdown(minutes: Int) {
        cancel()
        if (minutes <= 0) return
        val totalMs = minutes * 60_000L
        val endAt = System.currentTimeMillis() + totalMs
        _state.value = SleepTimerState(
            isActive = true,
            remainingMs = totalMs,
            stopAtEndOfTrack = false
        )
        timerJob = scope.launch {
            while (true) {
                val left = (endAt - System.currentTimeMillis()).coerceAtLeast(0L)
                _state.value = SleepTimerState(
                    isActive = left > 0L,
                    remainingMs = left,
                    stopAtEndOfTrack = false
                )
                if (left in 1L..5_000L) {
                    val ratio = (left / 5_000f).coerceIn(0.12f, 1.0f)
                    onFadeVolume?.invoke(ratio)
                }
                if (left <= 0L) {
                    onTimerExpired?.invoke()
                    onFadeVolume?.invoke(1.0f)
                    break
                }
                delay(500L)
            }
        }
    }

    fun startEndOfTrack() {
        cancel()
        _state.value = SleepTimerState(
            isActive = true,
            remainingMs = 0L,
            stopAtEndOfTrack = true
        )
    }

    fun onTrackTransitioned() {
        if (_state.value.isActive && _state.value.stopAtEndOfTrack) {
            _state.value = SleepTimerState()
            onTimerExpired?.invoke()
        }
    }

    fun addMinutes(extraMinutes: Int) {
        val current = _state.value
        if (current.isActive && !current.stopAtEndOfTrack) {
            val newMinutes = ((current.remainingMs + extraMinutes * 60_000L) / 60_000L).toInt().coerceAtLeast(1)
            startCountdown(newMinutes)
        } else {
            startCountdown(extraMinutes)
        }
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        _state.value = SleepTimerState()
        onFadeVolume?.invoke(1.0f)
    }
}
