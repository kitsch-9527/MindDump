package com.minddump.app.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/**
 * 录入卡片自适应几何（08 号 T1.3 / 设计稿 §4.1）。
 *
 * 断点规则：宽屏 ≥600dp 限宽 640dp；横屏（高 ≤480dp）高度上限 80%，竖屏 62%；
 * 卡片距屏边 12dp；HOVER/FLAT_LANDSCAPE 顶部对齐取 min(状态栏+12dp, 铰链上缘−16dp)。
 */
class CaptureCardGeometryTest {

    private companion object {
        const val D = 2f // density：让 dp↔px 换算为整数倍，便于断言
    }

    @Test
    fun `phone portrait card is full width minus 24dp and capped at 62 percent height`() {
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 393, screenHeightDp = 873, posture = "COVER",
            hingeTopPx = null, density = D, topInsetDp = 0f, bottomInsetDp = 0f,
        )

        assertEquals((393 - 24) * 2, g.widthPx)
        assertEquals((873 * 0.62f * D).roundToInt(), g.maxHeightPx)
        assertFalse(g.wideScreen)
        assertFalse(g.landscapeLike)
    }

    @Test
    fun `wide screen at 600dp caps card width at 640dp`() {
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 768, screenHeightDp = 1024, posture = "COVER",
            hingeTopPx = null, density = D, topInsetDp = 0f, bottomInsetDp = 0f,
        )

        assertEquals(640 * 2, g.widthPx)
        assertTrue(g.wideScreen)
    }

    @Test
    fun `600dp is exactly the wide breakpoint`() {
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 600, screenHeightDp = 900, posture = "COVER",
            hingeTopPx = null, density = D, topInsetDp = 0f, bottomInsetDp = 0f,
        )
        assertTrue("600dp 必须按宽屏（限宽 640）处理", g.wideScreen)
        assertEquals(640 * 2, g.widthPx)
    }

    @Test
    fun `landscape at or below 480dp height raises height cap to 80 percent`() {
        // 560dp 宽的横屏窗口：未跨 600dp 宽屏断点，宽度仍为全宽−24dp
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 560, screenHeightDp = 400, posture = "COVER",
            hingeTopPx = null, density = D, topInsetDp = 0f, bottomInsetDp = 0f,
        )

        assertTrue(g.landscapeLike)
        assertEquals((400 * 0.80f * D).roundToInt(), g.maxHeightPx)
        assertEquals((560 - 24) * 2, g.widthPx)
    }

    @Test
    fun `system insets add 12dp breathing room on top and bottom`() {
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 393, screenHeightDp = 873, posture = "COVER",
            hingeTopPx = null, density = D, topInsetDp = 24f, bottomInsetDp = 16f,
        )

        assertEquals((24 + 12) * 2, g.topPaddingPx)
        assertEquals((16 + 12) * 2, g.bottomPaddingPx)
    }

    @Test
    fun `hover with hinge far down keeps inset padding (min of the two)`() {
        // hingeTopPx=600 @ density 2 → 300dp；铰链上缘−16 = 284dp > 状态栏+12 = 36dp → 取小者 36dp
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 800, screenHeightDp = 1000, posture = "HOVER",
            hingeTopPx = 600, density = D, topInsetDp = 24f, bottomInsetDp = 0f,
        )

        assertEquals((24 + 12) * 2, g.topPaddingPx)
    }

    @Test
    fun `hover with hinge near top pulls card above inset padding (min wins)`() {
        // hinge 40dp → 40−16=24dp < 状态栏+12=36dp → 铰链上限生效
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 800, screenHeightDp = 1000, posture = "HOVER",
            hingeTopPx = 80, density = D, topInsetDp = 24f, bottomInsetDp = 0f,
        )

        assertEquals((40 - 16) * 2, g.topPaddingPx)
    }

    @Test
    fun `flat landscape posture aligns top by hinge when hinge cap is tighter`() {
        // 无 insets 时状态栏留白 = 12dp；铰链 100−16 = 84dp → 取小者 12dp
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 900, screenHeightDp = 400, posture = "FLAT_LANDSCAPE",
            hingeTopPx = 200, density = D, topInsetDp = 0f, bottomInsetDp = 0f,
        )

        assertEquals(12 * 2, g.topPaddingPx)
        assertTrue(g.landscapeLike)
    }

    @Test
    fun `cover posture ignores hinge bounds`() {
        val g = CaptureCardGeometry.resolve(
            screenWidthDp = 393, screenHeightDp = 873, posture = "COVER",
            hingeTopPx = 400, density = D, topInsetDp = 0f, bottomInsetDp = 0f,
        )

        assertEquals(12 * 2, g.topPaddingPx)
    }
}
