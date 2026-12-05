package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 截图避让状态机（27 号 §3.2 / Q17）：截屏瞬间面板+把手整体隐藏，回调后按快照恢复。
 * 不变式——reveal 必达且幂等（失败路径 try/finally 复用同一调用）、conceal 不重入、
 * 快照在 conceal 期间不被覆盖。纯逻辑：窗口副作用注入，无 Android 依赖。
 */
class ScreenshotConcealMachineTest {

    private class Harness {
        val applyCalls = mutableListOf<Boolean>()
        val machine = ScreenshotConcealMachine(
            applyConcealed = { applyCalls += it },
        )
    }

    private val snapshot = SidebarVisibilitySnapshot(
        panelOpen = true,
        contentCollapsed = false,
        handleShown = true,
    )

    @Test
    fun `conceal hides once and reveal restores the exact snapshot`() {
        val h = Harness()

        assertTrue(h.machine.conceal(snapshot))
        assertTrue(h.machine.concealed.value)
        assertEquals(listOf(true), h.applyCalls)
        assertEquals(snapshot, h.machine.currentSnapshot)

        val restored = h.machine.reveal()
        assertEquals(snapshot, restored)
        assertFalse(h.machine.concealed.value)
        assertNull(h.machine.currentSnapshot)
        assertEquals(listOf(true, false), h.applyCalls)
    }

    @Test
    fun `double conceal is ignored and keeps the first snapshot`() {
        val h = Harness()
        val second = SidebarVisibilitySnapshot(panelOpen = true, contentCollapsed = true, handleShown = false)

        h.machine.conceal(snapshot)
        val again = h.machine.conceal(second) // 重复 ✂/长按共用同一 conceal

        assertFalse(again)
        assertEquals(snapshot, h.machine.currentSnapshot) // 快照不被覆盖
        assertEquals(listOf(true), h.applyCalls) // 不重复隐藏
    }

    @Test
    fun `double reveal is a no-op`() {
        val h = Harness()
        h.machine.conceal(snapshot)
        h.machine.reveal()

        val secondReveal = h.machine.reveal()

        assertNull(secondReveal)
        assertEquals(listOf(true, false), h.applyCalls) // 不重复恢复
    }

    @Test
    fun `fresh conceal after a completed cycle takes a new snapshot`() {
        val h = Harness()
        h.machine.conceal(snapshot)
        h.machine.reveal()
        val second = SidebarVisibilitySnapshot(panelOpen = false, contentCollapsed = false, handleShown = true)

        assertTrue(h.machine.conceal(second))

        assertEquals(second, h.machine.currentSnapshot)
        assertEquals(listOf(true, false, true), h.applyCalls)
    }
}
