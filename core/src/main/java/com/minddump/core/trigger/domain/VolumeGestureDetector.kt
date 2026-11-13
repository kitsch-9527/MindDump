package com.minddump.core.trigger.domain

import java.util.UUID

/**
 * 音量键四级手势状态机（06 号文档 §4.2）。唯一所有者：运行于无障碍服务。
 *
 * 状态流：IDLE →(DOWN,轻震) PRESSED →(≥T_kb,微震) KB_ARMED →(≥T_trigger,双短震) RECORDING
 * →(≥T_latch,长震) LATCHED；LATCHED 中短按 → StopTap；LATCHED 中长按 → 停旧起新。
 *
 * 部分 ROM 不向前台非本应用时转发 repeat DOWN，因此状态迁移全部由 [postTimer] 定时器驱动
 * （服务提供 Handler 调度），UP 事件即时取消定时器。
 */
class VolumeGestureDetector(
    private val nowMs: () -> Long,
    private val postTimer: (delayMs: Long) -> Unit,
    private val onEvent: (VolumeGestureEvent) -> Unit,
    private val onHaptic: (VolumeHaptic) -> Unit,
) {
    private enum class State { IDLE, PRESSED, KB_ARMED, RECORDING, LATCHED, LATCHED_TAP }

    @Volatile
    private var tKeyboardMs = DEFAULT_T_KEYBOARD_MS

    @Volatile
    private var tTriggerMs = DEFAULT_T_TRIGGER_MS

    /** 0 = 锁定持续录音关闭（松手即停）。 */
    @Volatile
    private var tLatchMs = DEFAULT_T_LATCH_MS

    private var state = State.IDLE
    private var traceId: String? = null
    private var pressStartMs = 0L
    private var recordStartMs = 0L
    private var tapStartMs = 0L
    private var shortPressReplay = false
    private var keyboardArmedEmitted = false

    fun onKeyDown(now: Long) {
        when (state) {
            State.IDLE -> {
                state = State.PRESSED
                traceId = UUID.randomUUID().toString()
                pressStartMs = now
                shortPressReplay = false
                keyboardArmedEmitted = false
                onHaptic(VolumeHaptic.DOWN)
                scheduleTimer(now)
            }
            State.LATCHED -> {
                // 锁定录音中的新按下：进入点按消歧（<T_kb 松手=停止；≥T_trigger=停旧起新）
                state = State.LATCHED_TAP
                tapStartMs = now
                scheduleTimer(now)
            }
            State.LATCHED_TAP -> Unit
            else -> Unit
        }
    }

    fun onKeyUp(now: Long) {
        postTimer(-1)
        val id = currentTraceId()
        when (state) {
            State.PRESSED -> {
                val hold = now - pressStartMs
                state = State.IDLE
                if (hold < tKeyboardMs) shortPressReplay = true
            }
            State.KB_ARMED -> {
                state = State.IDLE
                onEvent(VolumeGestureEvent.Triggered(id, now - pressStartMs, voice = false))
            }
            State.RECORDING -> {
                state = State.IDLE
                onEvent(VolumeGestureEvent.KeyUp(id, now - pressStartMs, latched = false))
            }
            State.LATCHED -> {
                state = State.IDLE
                onEvent(VolumeGestureEvent.KeyUp(id, now - pressStartMs, latched = true))
            }
            State.LATCHED_TAP -> {
                state = if (now - tapStartMs < tKeyboardMs) {
                    onEvent(VolumeGestureEvent.StopTap(id))
                    State.IDLE
                } else {
                    // 按住了但未到重触发阈值：维持锁定录音
                    State.LATCHED
                }
            }
            State.IDLE -> Unit
        }
    }

    fun onTimer(now: Long) {
        when (state) {
            State.PRESSED -> when {
                now - pressStartMs >= tTriggerMs -> toRecording(now)
                !keyboardArmedEmitted -> {
                    keyboardArmedEmitted = true
                    state = State.KB_ARMED
                    onHaptic(VolumeHaptic.KEYBOARD_ZONE)
                    onEvent(VolumeGestureEvent.KeyboardArmed(currentTraceId()))
                    scheduleTimer(now)
                }
                else -> scheduleTimer(now)
            }
            State.KB_ARMED -> if (now - pressStartMs >= tTriggerMs) toRecording(now) else scheduleTimer(now)
            State.RECORDING -> if (tLatchMs > 0 && now - recordStartMs >= tLatchMs) toLatched() else scheduleTimer(now)
            State.LATCHED_TAP -> {
                if (now - tapStartMs >= tTriggerMs) {
                    // 停旧起新：先以 latched KeyUp 保留旧会话文本，再走新一轮按下
                    val old = currentTraceId()
                    state = State.IDLE
                    onEvent(VolumeGestureEvent.KeyUp(old, now - tapStartMs, latched = true))
                    onKeyDown(now)
                } else {
                    scheduleTimer(now)
                }
            }
            State.IDLE, State.LATCHED -> Unit
        }
    }

    fun updateThresholds(tKeyboard: Long, tTrigger: Long, tLatch: Long) {
        tKeyboardMs = tKeyboard.coerceIn(MIN_T_KEYBOARD_MS, MAX_T_KEYBOARD_MS)
        tTriggerMs = tTrigger.coerceIn(MIN_T_TRIGGER_MS, MAX_T_TRIGGER_MS)
        tLatchMs = tLatch.coerceAtLeast(0L)
    }

    fun cancelCurrentPress() {
        postTimer(-1)
        state = State.IDLE
    }

    /** 短按回放音量标记（服务端消费，100ms 去抖由服务端负责）。 */
    fun consumeShortPressReplay(): Boolean {
        val v = shortPressReplay
        shortPressReplay = false
        return v
    }

    fun isSessionLatched(): Boolean = state == State.LATCHED

    private fun toRecording(now: Long) {
        onHaptic(VolumeHaptic.TRIGGER)
        recordStartMs = now
        state = State.RECORDING
        onEvent(VolumeGestureEvent.Triggered(currentTraceId(), now - pressStartMs, voice = true))
        scheduleTimer(now)
    }

    private fun toLatched() {
        onHaptic(VolumeHaptic.LATCH)
        state = State.LATCHED
        onEvent(VolumeGestureEvent.Latched(currentTraceId()))
    }

    private fun scheduleTimer(now: Long) {
        val target = when (state) {
            State.PRESSED -> if (!keyboardArmedEmitted) pressStartMs + tKeyboardMs else pressStartMs + tTriggerMs
            State.KB_ARMED -> pressStartMs + tTriggerMs
            State.RECORDING -> if (tLatchMs > 0) recordStartMs + tLatchMs else return postTimer(-1)
            State.LATCHED_TAP -> tapStartMs + tTriggerMs
            else -> return postTimer(-1)
        }
        val delay = target - now
        postTimer(if (delay > 0) delay else 1)
    }

    private fun currentTraceId(): String =
        traceId ?: UUID.randomUUID().toString().also { traceId = it }

    companion object {
        const val DEFAULT_T_KEYBOARD_MS = 220L
        const val MIN_T_KEYBOARD_MS = 150L
        const val MAX_T_KEYBOARD_MS = 400L
        const val DEFAULT_T_TRIGGER_MS = 650L
        const val MIN_T_TRIGGER_MS = 50L
        const val MAX_T_TRIGGER_MS = 2_000L
        const val DEFAULT_T_LATCH_MS = 0L
    }
}
