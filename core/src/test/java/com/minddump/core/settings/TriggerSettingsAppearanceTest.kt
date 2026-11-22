package com.minddump.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * α1（D-05 基建）：外观设置字段 coerce 纯函数测试。
 * glassAlpha 0.30–1.00 默认 0.78；theme auto|light|dark；defaultCapsuleType 五色默认 BLUE。
 * 依据：ui-重构设计统一方案 §4、08 号 §6.5、原型屏 12。
 */
class TriggerSettingsAppearanceTest {

    // ── glassAlpha coerce ───────────────────────────────────────────────

    @Test
    fun `glass alpha default is 0_78`() {
        assertEquals(0.78f, DEFAULT_GLASS_ALPHA)
    }

    @Test
    fun `glass alpha in range passes through`() {
        assertEquals(0.30f, coerceGlassAlpha(0.30f))
        assertEquals(0.78f, coerceGlassAlpha(0.78f))
        assertEquals(1.00f, coerceGlassAlpha(1.00f))
    }

    @Test
    fun `glass alpha below min clamps to 0_30`() {
        assertEquals(0.30f, coerceGlassAlpha(0.0f))
        assertEquals(0.30f, coerceGlassAlpha(0.12f))
        assertEquals(0.30f, coerceGlassAlpha(-1f))
    }

    @Test
    fun `glass alpha above max clamps to 1_00`() {
        assertEquals(1.00f, coerceGlassAlpha(1.5f))
        assertEquals(1.00f, coerceGlassAlpha(100f))
    }

    @Test
    fun `glass alpha nan falls back to default`() {
        assertEquals(DEFAULT_GLASS_ALPHA, coerceGlassAlpha(Float.NaN))
    }

    // ── theme coerce ────────────────────────────────────────────────────

    @Test
    fun `theme default is auto`() {
        assertEquals("auto", DEFAULT_THEME)
    }

    @Test
    fun `theme valid values pass through`() {
        assertEquals("auto", coerceTheme("auto"))
        assertEquals("light", coerceTheme("light"))
        assertEquals("dark", coerceTheme("dark"))
    }

    @Test
    fun `theme illegal or null falls back to auto`() {
        assertEquals("auto", coerceTheme(null))
        assertEquals("auto", coerceTheme(""))
        assertEquals("auto", coerceTheme("purple"))
        assertEquals("auto", coerceTheme("AUTO"))
    }

    // ── defaultCapsuleType coerce ───────────────────────────────────────

    @Test
    fun `default capsule type default is BLUE`() {
        assertEquals("BLUE", DEFAULT_CAPSULE_TYPE)
    }

    @Test
    fun `default capsule type valid values pass through`() {
        for (t in listOf("RED", "ORANGE", "YELLOW", "GREEN", "BLUE")) {
            assertEquals(t, coerceDefaultCapsuleType(t))
        }
    }

    @Test
    fun `default capsule type illegal or null falls back to BLUE`() {
        assertEquals("BLUE", coerceDefaultCapsuleType(null))
        assertEquals("BLUE", coerceDefaultCapsuleType("CHAT"))
        assertEquals("BLUE", coerceDefaultCapsuleType(""))
        assertEquals("BLUE", coerceDefaultCapsuleType("blue"))
    }

    // ── TriggerSettings data class 默认值 ────────────────────────────────

    @Test
    fun `trigger settings carries appearance defaults`() {
        val s = TriggerSettings()
        assertEquals(DEFAULT_GLASS_ALPHA, s.glassAlpha)
        assertEquals(DEFAULT_THEME, s.theme)
        assertEquals(DEFAULT_CAPSULE_TYPE, s.defaultCapsuleType)
    }


    // ── 把手外观设置（23 号 §12.10：参考 ColorOS 浮标设置——显示模式/大小/透明度）──

    @Test
    fun `handle display mode default is always`() {
        assertEquals("always", DEFAULT_HANDLE_DISPLAY_MODE)
        assertEquals("always", TriggerSettings().handleDisplayMode)
    }

    @Test
    fun `handle display mode passes legal values`() {
        assertEquals("always", coerceHandleDisplayMode("always"))
        assertEquals("auto_hide", coerceHandleDisplayMode("auto_hide"))
    }

    @Test
    fun `handle display mode illegal falls back to always`() {
        assertEquals("always", coerceHandleDisplayMode(null))
        assertEquals("always", coerceHandleDisplayMode("float"))
        assertEquals("always", coerceHandleDisplayMode(""))
        assertEquals("always", coerceHandleDisplayMode("ALWAYS"))
    }

    @Test
    fun `handle size scale default is 1_0`() {
        assertEquals(1.00f, DEFAULT_HANDLE_SIZE_SCALE)
        assertEquals(1.00f, TriggerSettings().handleSizeScale)
    }

    @Test
    fun `handle size scale clamps to 0_80_1_40`() {
        assertEquals(0.80f, coerceHandleSizeScale(0.5f))
        assertEquals(1.00f, coerceHandleSizeScale(1.0f))
        assertEquals(1.40f, coerceHandleSizeScale(2.0f))
    }

    @Test
    fun `handle opacity default is 0_45`() {
        assertEquals(0.45f, DEFAULT_HANDLE_OPACITY)
        assertEquals(0.45f, TriggerSettings().handleOpacity)
    }

    @Test
    fun `handle opacity clamps to 0_00_1_00`() {
        // §12.10 定案：下限 0 = 全透明（把手可完全隐形），上限 1 = 不透明。
        assertEquals(0.00f, coerceHandleOpacity(0.0f))
        assertEquals(0.00f, coerceHandleOpacity(-0.5f))
        assertEquals(0.10f, coerceHandleOpacity(0.1f))
        assertEquals(0.45f, coerceHandleOpacity(0.45f))
        assertEquals(1.00f, coerceHandleOpacity(1.0f))
        assertEquals(1.00f, coerceHandleOpacity(5f))
    }
}
