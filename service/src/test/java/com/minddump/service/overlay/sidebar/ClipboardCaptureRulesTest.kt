package com.minddump.service.overlay.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剪贴板落笔规则层（27 号 Q15）：text/plain 才放行、空文本拒绝、一字不差（仅 10,000 字
 * 防极端截断）、ring 激活期（900ms）二击防抖（双击不产重复胶囊，不做内容级去重）。
 * 纯逻辑，无 Android 依赖（MIME 判定在 Gateway 取 MIME 后以布尔入参传入）。
 */
class ClipboardCaptureRulesTest {

    @Test
    fun `plain text passes through verbatim`() {
        val text = "周六下午三点，老地方见。地铁 2 号线 B 口上来那家咖啡店"

        assertEquals(text, ClipboardCaptureRules.sanitize(isPlainText = true, text = text))
    }

    @Test
    fun `verbatim keeps leading and trailing whitespace`() {
        val text = "\n  老地方的咖啡店换了菜单，抹茶拿铁还不错\n"

        assertEquals(text, ClipboardCaptureRules.sanitize(isPlainText = true, text = text))
    }

    @Test
    fun `non plain mime is rejected`() {
        assertNull(ClipboardCaptureRules.sanitize(isPlainText = false, text = "看起来像文字"))
        assertNull(ClipboardCaptureRules.sanitize(isPlainText = false, text = null))
    }

    @Test
    fun `empty or blank clipboard is rejected`() {
        assertNull(ClipboardCaptureRules.sanitize(isPlainText = true, text = null))
        assertNull(ClipboardCaptureRules.sanitize(isPlainText = true, text = ""))
        assertNull(ClipboardCaptureRules.sanitize(isPlainText = true, text = "   \n "))
    }

    @Test
    fun `extreme length is capped at ten thousand chars`() {
        val huge = "字".repeat(15_000)

        val result = ClipboardCaptureRules.sanitize(isPlainText = true, text = huge)!!

        assertEquals(ClipboardCaptureRules.MAX_CHARS, result.length)
        assertEquals(huge.take(ClipboardCaptureRules.MAX_CHARS), result)
    }

    @Test
    fun `repeat click inside ring debounce window is ignored`() {
        val firstClick = ClipboardCaptureRules.shouldIgnoreRepeatClick(lastAcceptAtMs = null, nowMs = 1_000)
        val insideRing = ClipboardCaptureRules.shouldIgnoreRepeatClick(lastAcceptAtMs = 1_000, nowMs = 1_000 + ClipboardCaptureRules.RING_DEBOUNCE_MS - 1)
        val afterRing = ClipboardCaptureRules.shouldIgnoreRepeatClick(lastAcceptAtMs = 1_000, nowMs = 1_000 + ClipboardCaptureRules.RING_DEBOUNCE_MS)

        assertFalse(firstClick)
        assertTrue(insideRing)
        assertFalse(afterRing)
    }
}
