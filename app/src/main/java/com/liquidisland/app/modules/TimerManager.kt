package com.liquidisland.app.modules

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TimerState(
    val isActive: Boolean = false,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false,
    val label: String = "Timer",
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0
) {
    val fraction: Float
        get() = if (totalSeconds > 0) (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f

    val formattedTime: String
        get() {
            val mins = (remainingSeconds / 60).coerceAtLeast(0)
            val secs = (remainingSeconds % 60).coerceAtLeast(0)
            return "%02d:%02d".format(mins, secs)
        }
}

/**
 * Mini Pomodoro / Countdown Timer running lightweight coroutines inside the Dynamic Island.
 */
object TimerManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private var finishedResetJob: Job? = null

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    fun startTimer(seconds: Int, label: String = "Timer") {
        if (seconds <= 0) return
        tickJob?.cancel()
        finishedResetJob?.cancel()
        _state.value = TimerState(
            isActive = true,
            isRunning = true,
            isFinished = false,
            label = label,
            totalSeconds = seconds,
            remainingSeconds = seconds
        )
        runTickLoop()
    }

    fun togglePauseResume() {
        val current = _state.value
        if (!current.isActive) return
        if (current.isFinished) {
            startTimer(current.totalSeconds.coerceAtLeast(60), current.label)
            return
        }
        if (current.isRunning) {
            tickJob?.cancel()
            _state.value = current.copy(isRunning = false)
        } else {
            _state.value = current.copy(isRunning = true)
            runTickLoop()
        }
    }

    fun reset() {
        tickJob?.cancel()
        finishedResetJob?.cancel()
        _state.value = TimerState()
    }

    private fun runTickLoop() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (_state.value.isRunning && _state.value.remainingSeconds > 0) {
                delay(1000L)
                val current = _state.value
                if (!current.isRunning) break
                val next = (current.remainingSeconds - 1).coerceAtLeast(0)
                if (next == 0) {
                    _state.value = current.copy(
                        remainingSeconds = 0,
                        isRunning = false,
                        isFinished = true
                    )
                    finishedResetJob?.cancel()
                    finishedResetJob = scope.launch {
                        delay(6_000L)
                        if (_state.value.isFinished) {
                            _state.value = TimerState()
                        }
                    }
                    break
                } else {
                    _state.value = current.copy(remainingSeconds = next)
                }
            }
        }
    }
}
