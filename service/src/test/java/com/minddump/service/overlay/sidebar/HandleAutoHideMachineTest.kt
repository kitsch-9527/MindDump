package com.minddump.service.overlay.sidebar

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 把手自动隐藏状态机（23 号 §12.10：参考 ColorOS 浮标「自动隐藏」）：
 * 交互 → 立即恢复显示 + 重置定时；超时 → 淡出。常驻模式不启动定时。
 * 纯逻辑：时钟/定时器/回调注入，无 Android 依赖。
 */
class HandleAutoHideMachineTest {

    /** 定时器替身：记录注册的延迟，手动触发到点。 */
    private class FakeTimer {
        var pendingDelayMs: Long? = null
        var fired = false

        fun schedule(delayMs: Long) {
            pendingDelayMs = delayMs
        }

        fun cancel() {
            pendingDelayMs = null
        }

        fun fire() {
            if (pendingDelayMs != null) {
                pendingDelayMs = null
                fired = true
                onFire()
            }
        }

        var onFire: () -> Unit = {}
    }

    private fun machine(mode: String, timer: FakeTimer, events: MutableList<String>): HandleAutoHideMachine {
        timer.onFire = { events += "hidden" }
        return HandleAutoHideMachine(
            displayMode = { mode },
            autoHideDelayMs = { 8_000L },
            scheduleTimer = { delay -> timer.schedule(delay) },
            cancelTimer = { timer.cancel() },
            onHidden = { events += "hidden" },
        )
    }

    @Test
    fun `auto_hide mode schedules timer on interaction`() = runTest {
        val timer = FakeTimer()
        val events = mutableListOf<String>()
        machine("auto_hide", timer, events).onInteraction()

        assertEquals(8_000L, timer.pendingDelayMs)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `auto_hide timer fire triggers hidden callback`() = runTest {
        val timer = FakeTimer()
        val events = mutableListOf<String>()
        val m = machine("auto_hide", timer, events)
        m.onInteraction()
        timer.fire()

        assertEquals(listOf("hidden"), events)
        assertEquals(null, timer.pendingDelayMs)
    }

    @Test
    fun `interaction before timeout resets timer`() = runTest {
        val timer = FakeTimer()
        val events = mutableListOf<String>()
        val m = machine("auto_hide", timer, events)
        m.onInteraction()
        m.onInteraction() // 未到点再交互：定时重置，不淡出

        assertEquals(8_000L, timer.pendingDelayMs)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `always mode never schedules`() = runTest {
        val timer = FakeTimer()
        val events = mutableListOf<String>()
        val m = machine("always", timer, events)
        m.onInteraction()
        timer.fire()

        assertEquals(null, timer.pendingDelayMs)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `stop cancels pending timer`() = runTest {
        val timer = FakeTimer()
        val events = mutableListOf<String>()
        val m = machine("auto_hide", timer, events)
        m.onInteraction()
        m.stop()

        assertEquals(null, timer.pendingDelayMs)
        timer.fire()
        assertEquals(emptyList<String>(), events)
    }
}
