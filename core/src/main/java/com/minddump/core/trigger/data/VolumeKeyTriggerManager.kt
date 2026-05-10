package com.minddump.core.trigger.data

import com.minddump.core.domain.TriggerSource
import com.minddump.core.model.TriggerEvent
import com.minddump.core.settings.DEFAULT_LONG_PRESS_THRESHOLD_MS
import com.minddump.core.trigger.domain.TriggerManager
import java.util.UUID
import kotlin.jvm.Volatile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class VolumeKeyTriggerManager(
    longPressThresholdMs: Long = DEFAULT_LONG_PRESS_THRESHOLD_MS,
) : TriggerManager {
    private val eventFlow = MutableSharedFlow<TriggerEvent>(extraBufferCapacity = 8)
    override val events: Flow<TriggerEvent> = eventFlow.asSharedFlow()
    private var longPressThresholdMs: Long = normalizeThreshold(longPressThresholdMs)

    @Volatile private var state: PressState = PressState.Idle
    @Volatile private var pressStartedAtMs: Long? = null
    @Volatile private var alreadyTriggered: Boolean = false

    override fun onPressStart(timestampMs: Long) {
        val start = pressStartedAtMs
        if ((state == PressState.Pressing || state == PressState.Triggered) && start != null) {
            emitIfLongPressed(timestampMs, start)
            return
        }

        state = PressState.Pressing
        pressStartedAtMs = timestampMs
        alreadyTriggered = false
    }

    override fun onPressEnd(timestampMs: Long): Boolean {
        val start = pressStartedAtMs ?: run {
            reset()
            return false
        }
        val wasLongPressAlready = alreadyTriggered
        val emittedNow = emitIfLongPressed(timestampMs, start)
        val duration = timestampMs - start
        val shouldReplayShortPress =
            !emittedNow && !wasLongPressAlready && duration < longPressThresholdMs
        if (!emittedNow) {
            state = PressState.Cancelled
        }
        reset()
        return shouldReplayShortPress
    }

    override fun cancelCurrentPress() {
        state = PressState.Cancelled
        reset()
    }

    fun updateLongPressThresholdMs(thresholdMs: Long) {
        longPressThresholdMs = normalizeThreshold(thresholdMs)
    }

    private fun reset() {
        state = PressState.Idle
        pressStartedAtMs = null
        alreadyTriggered = false
    }

    private fun emitIfLongPressed(nowMs: Long, startMs: Long): Boolean {
        val duration = nowMs - startMs
        if (duration < longPressThresholdMs || alreadyTriggered) return false

        state = PressState.Triggered
        alreadyTriggered = true
        eventFlow.tryEmit(
            TriggerEvent(
                source = TriggerSource.VOLUME_KEY,
                traceId = UUID.randomUUID().toString(),
            ),
        )
        return true
    }

    private fun normalizeThreshold(value: Long): Long {
        return value.coerceIn(MIN_THRESHOLD_MS, MAX_THRESHOLD_MS)
    }

    companion object {
        private const val MIN_THRESHOLD_MS = 50L
        private const val MAX_THRESHOLD_MS = 2_000L
    }
}

private enum class PressState {
    Idle,
    Pressing,
    Triggered,
    Cancelled,
}
