package com.minddump.app.web

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * closeCaptureHost reason 契约（08 号 T1.1）：保存关窗与取消关窗判别位。
 *
 * 回归背景：hostCloser 原为 `() -> Unit`，保存与取消不可区分——宿主无法在
 * 保存成功时触发 Haptics.SAVE_SUCCESS（设计稿 §4.2 保存触感的实现前提）。
 */
class CaptureCloseReasonTest {

    @Test
    fun `params reason saved parses to SAVED`() {
        assertEquals(CaptureCloseReason.SAVED, CaptureCloseReason.fromParams(JSONObject("""{"reason":"saved"}""")))
    }

    @Test
    fun `params reason cancel parses to CANCEL`() {
        assertEquals(CaptureCloseReason.CANCEL, CaptureCloseReason.fromParams(JSONObject("""{"reason":"cancel"}""")))
    }

    @Test
    fun `missing reason defaults to CANCEL (backward compatible with old callers)`() {
        assertEquals(CaptureCloseReason.CANCEL, CaptureCloseReason.fromParams(JSONObject("{}")))
    }

    @Test
    fun `null params defaults to CANCEL`() {
        assertEquals(CaptureCloseReason.CANCEL, CaptureCloseReason.fromParams(null))
    }

    @Test
    fun `unknown reason value falls back to CANCEL`() {
        assertEquals(CaptureCloseReason.CANCEL, CaptureCloseReason.fromParams(JSONObject("""{"reason":"whatever"}""")))
    }
}
