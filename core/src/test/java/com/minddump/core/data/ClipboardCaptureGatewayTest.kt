package com.minddump.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ClipboardCaptureGateway（24 号 §4.1/§6.1）三态：正常文本 / 空白 / 受限（policy 标记）。
 * W6：受限不静默失败——lastReadFailedByPolicy 驱动降级唤起快速输入。
 */
class ClipboardCaptureGatewayTest {

    @Test
    fun readText_returnsTrimmedTextAndClearsPolicyFlag() {
        var raw: String? = "  hello clipboard  "
        val gateway = ClipboardCaptureGateway(readRaw = { raw }, isRestrictedEnvironment = { false })

        assertEquals("hello clipboard", gateway.readText())
        assertFalse(gateway.lastReadFailedByPolicy())
    }

    @Test
    fun readText_blankInUnrestrictedEnvironment_mapsToEmptyNotPolicy() {
        // V4：剪贴板已消费（真为空）→ 空态 toast，不走 W6 降级。
        val gateway = ClipboardCaptureGateway(readRaw = { "   " }, isRestrictedEnvironment = { false })

        assertNull(gateway.readText())
        assertFalse(gateway.lastReadFailedByPolicy())
    }

    @Test
    fun readText_blankInRestrictedEnvironment_marksPolicy() {
        // W6：Android 10+ 非焦点窗口读不到内容 = 受限（无法区分真空），驱动降级。
        val gateway = ClipboardCaptureGateway(readRaw = { null }, isRestrictedEnvironment = { true })

        assertNull(gateway.readText())
        assertTrue(gateway.lastReadFailedByPolicy())
    }

    @Test
    fun readText_thrownRead_marksPolicy() {
        // 部分 OEM 受限时抛异常而非返回 null。
        val gateway = ClipboardCaptureGateway(
            readRaw = { throw SecurityException("clipboard denied") },
            isRestrictedEnvironment = { false },
        )

        assertNull(gateway.readText())
        assertTrue(gateway.lastReadFailedByPolicy())
    }

    @Test
    fun lastReadFailedByPolicy_reflectsOnlyLastRead() {
        var raw: String? = null
        val gateway = ClipboardCaptureGateway(readRaw = { raw }, isRestrictedEnvironment = { true })

        gateway.readText()
        assertTrue(gateway.lastReadFailedByPolicy())

        // 恢复可读（如降级回来后）：标记随最近一次读取复位。
        raw = "again"
        assertEquals("again", gateway.readText())
        assertFalse(gateway.lastReadFailedByPolicy())
    }
}
