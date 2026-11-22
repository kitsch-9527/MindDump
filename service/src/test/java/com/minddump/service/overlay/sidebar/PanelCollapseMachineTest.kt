package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收起功能条态两段式状态机（24 号 Q10）：内容态先翻，窗口等内容层落位后才收缩；
 * 展开则先还原窗口。回归护栏——窗口先于内容收缩会把功能条画到窗口外（侧边栏「消失」）。
 * 纯逻辑：定时器/几何回调注入，无 Android 依赖。
 */
class PanelCollapseMachineTest {

    /** 定时器替身：记录注册的延迟，手动触发到点。 */
    private class FakeTimer {
        var pendingDelayMs: Long? = null
        var onFire: () -> Unit = {}

        fun schedule(delayMs: Long) {
            pendingDelayMs = delayMs
        }

        fun cancel() {
            pendingDelayMs = null
        }

        fun fire() {
            if (pendingDelayMs != null) {
                pendingDelayMs = null
                onFire()
            }
        }
    }

    private class Harness {
        val timer = FakeTimer()
        val geometryEvents = mutableListOf<Boolean>()
        val machine: PanelCollapseMachine = PanelCollapseMachine(
            scheduleSettleFallback = { timer.schedule(it) },
            cancelSettleFallback = { timer.cancel() },
            applyWindowGeometry = { geometryEvents += machine.windowCollapsed.value },
        )

        init {
            timer.onFire = { machine.onCollapseSettled() }
        }
    }

    @Test
    fun `collapse keeps window full-screen until the rail has settled`() {
        val h = Harness()
        h.machine.toggle()

        assertTrue(h.machine.contentCollapsed.value)
        assertFalse(h.machine.windowCollapsed.value)
        assertEquals(emptyList<Boolean>(), h.geometryEvents)
        assertEquals(PanelCollapseMachine.SETTLE_FALLBACK_DELAY_MS, h.timer.pendingDelayMs)
    }

    @Test
    fun `settle shrinks the window exactly once and cancels the fallback`() {
        val h = Harness()
        h.machine.toggle()
        h.machine.onCollapseSettled()
        h.machine.onCollapseSettled() // 内容层回调与兜底定时同时到达：幂等

        assertTrue(h.machine.windowCollapsed.value)
        assertEquals(listOf(true), h.geometryEvents)
        assertNull(h.timer.pendingDelayMs)
    }

    @Test
    fun `fallback timer shrinks the window when the settle callback never arrives`() {
        val h = Harness()
        h.machine.toggle()
        h.timer.fire()

        assertTrue(h.machine.windowCollapsed.value)
        assertEquals(listOf(true), h.geometryEvents)
    }

    @Test
    fun `expand restores the full-screen window in the same step`() {
        val h = Harness()
        h.machine.toggle()
        h.machine.onCollapseSettled()
        h.machine.toggle()

        assertFalse(h.machine.contentCollapsed.value)
        assertFalse(h.machine.windowCollapsed.value)
        assertEquals(listOf(true, false), h.geometryEvents)
    }

    @Test
    fun `expand before settle never shrinks the window`() {
        val h = Harness()
        h.machine.toggle()
        h.machine.toggle() // 过渡未落位又点展开
        h.machine.onCollapseSettled() // 迟到的落位回调必须被忽略

        assertFalse(h.machine.contentCollapsed.value)
        assertFalse(h.machine.windowCollapsed.value)
        assertEquals(emptyList<Boolean>(), h.geometryEvents)
        assertNull(h.timer.pendingDelayMs)
    }

    @Test
    fun `collapse again after a quick expand re-arms the fallback`() {
        val h = Harness()
        h.machine.toggle()
        h.machine.toggle()
        h.machine.toggle()

        assertTrue(h.machine.contentCollapsed.value)
        assertFalse(h.machine.windowCollapsed.value)
        assertEquals(PanelCollapseMachine.SETTLE_FALLBACK_DELAY_MS, h.timer.pendingDelayMs)
    }

    @Test
    fun `reset clears both states without touching window geometry`() {
        val h = Harness()
        h.machine.toggle()
        h.machine.onCollapseSettled()
        h.machine.toggle()
        h.machine.toggle()
        h.machine.reset()

        assertFalse(h.machine.contentCollapsed.value)
        assertFalse(h.machine.windowCollapsed.value)
        assertEquals(listOf(true, false), h.geometryEvents)
        assertNull(h.timer.pendingDelayMs)
        h.timer.fire() // 复位后兜底定时不再触发
        assertFalse(h.machine.windowCollapsed.value)
    }
}
