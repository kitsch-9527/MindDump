package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 截图确认卡状态机（27 号 §3.3 / Q20）：✂ 截屏成功 → Confirming（确认卡：图注输入），
 * 收起/忽略/关面板 → Committed（收为药丸，pillText = 图注 ?: 「屏幕截图」）。
 * 不变式——Confirming 同屏至多 1 张；重复 ✂ 先自动确认前卡。
 * 纯逻辑，无 Android 依赖。
 */
class ScreenshotConfirmStateTest {

    @Test
    fun `shot captured enters confirming then collapse commits the fallback pill`() {
        val state = ScreenshotConfirmState(fallbackPillText = "屏幕截图")

        state.onShotCaptured(capsuleId = "c1", mediaId = 11)
        val confirming = state.state.value
        assertTrue(confirming is ScreenshotConfirmState.State.Confirming)
        assertEquals("c1", (confirming as ScreenshotConfirmState.State.Confirming).capsuleId)

        val committed = state.commitCurrent()
        assertEquals(ScreenshotConfirmState.Committed("c1", "屏幕截图"), committed)
        assertTrue(state.state.value is ScreenshotConfirmState.State.Idle)
    }

    @Test
    fun `caption saved then collapse commits with the caption`() {
        val state = ScreenshotConfirmState(fallbackPillText = "屏幕截图")
        state.onShotCaptured(capsuleId = "c1", mediaId = 11)

        state.onCaptionSaved("会议白板")
        val committed = state.commitCurrent()

        assertEquals(ScreenshotConfirmState.Committed("c1", "会议白板"), committed)
    }

    @Test
    fun `caption saves are last wins and blank clears`() {
        val state = ScreenshotConfirmState(fallbackPillText = "屏幕截图")
        state.onShotCaptured(capsuleId = "c1", mediaId = 11)

        state.onCaptionSaved("一稿")
        state.onCaptionSaved("二稿")
        assertEquals("二稿", (state.state.value as ScreenshotConfirmState.State.Confirming).caption)

        state.onCaptionSaved("   ")
        assertNull((state.state.value as ScreenshotConfirmState.State.Confirming).caption)
    }

    @Test
    fun `duplicate shot auto-commits the previous card with its saved caption`() {
        val state = ScreenshotConfirmState(fallbackPillText = "屏幕截图")
        state.onShotCaptured(capsuleId = "c1", mediaId = 11)
        state.onCaptionSaved("白板一")

        val prior = state.onShotCaptured(capsuleId = "c2", mediaId = 22)

        assertEquals(ScreenshotConfirmState.Committed("c1", "白板一"), prior) // 前卡按图注落位
        val confirming = state.state.value as ScreenshotConfirmState.State.Confirming
        assertEquals("c2", confirming.capsuleId)
        assertNull(confirming.caption) // 新卡图注输入重新开始
    }

    @Test
    fun `collapse on idle is a no-op`() {
        val state = ScreenshotConfirmState(fallbackPillText = "屏幕截图")

        assertNull(state.commitCurrent())
    }

    @Test
    fun `panel closed commits the pending card with fallback`() {
        val state = ScreenshotConfirmState(fallbackPillText = "屏幕截图")
        state.onShotCaptured(capsuleId = "c1", mediaId = 11)

        // 关面板 = 自动确认（commitCurrent 由 controller 的 closePanel 调）
        val committed = state.commitCurrent()

        assertEquals(ScreenshotConfirmState.Committed("c1", "屏幕截图"), committed)
    }
}
