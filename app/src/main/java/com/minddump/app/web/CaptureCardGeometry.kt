package com.minddump.app.web

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 录入卡片自适应几何（08 号 T1.3 / 设计稿 §4.1）——纯函数，density 由调用方传入，JVM 可单测。
 *
 * 断点（与 SPA `#/capture` 同源判定，设计稿 §7.1）：
 * - 宽屏 ≥600dp（平板/展开内屏）限宽 640dp；窄屏 = 全宽 − 24dp（左右各 12dp）；
 * - 横屏（窗口高 ≤480dp）高度上限 80%，竖屏 62%；
 * - 上下留白 = 系统 insets + 12dp；
 * - HOVER / FLAT_LANDSCAPE：顶部对齐铰链上缘 −16dp，与状态栏留白取小者
 *   （键盘输入面落在单侧屏内，不被铰链切断）。
 */
object CaptureCardGeometry {
    const val WIDE_BREAKPOINT_DP = 600
    const val WIDE_CARD_MAX_DP = 640
    const val HORIZONTAL_MARGIN_DP = 12f
    const val VERTICAL_MARGIN_DP = 12f
    const val LANDSCAPE_HEIGHT_BREAKPOINT_DP = 480
    const val PORTRAIT_MAX_HEIGHT_FRACTION = 0.62f
    const val LANDSCAPE_MAX_HEIGHT_FRACTION = 0.80f
    const val HINGE_TOP_GAP_DP = 16f

    /** 悬浮卡片四条几何结论（全部 px；Compose 侧直接进 Modifier 链）。 */
    data class CaptureCardGeometry(
        val widthPx: Int,
        val maxHeightPx: Int,
        val topPaddingPx: Int,
        val bottomPaddingPx: Int,
        val wideScreen: Boolean,
        val landscapeLike: Boolean,
    )

    fun resolve(
        screenWidthDp: Int,
        screenHeightDp: Int,
        posture: String,
        hingeTopPx: Int?,
        density: Float,
        topInsetDp: Float,
        bottomInsetDp: Float,
    ): CaptureCardGeometry {
        val wide = screenWidthDp >= WIDE_BREAKPOINT_DP
        val landscape = screenHeightDp <= LANDSCAPE_HEIGHT_BREAKPOINT_DP

        val horizontalMarginPx = HORIZONTAL_MARGIN_DP * density
        val cardWidth = if (wide) {
            WIDE_CARD_MAX_DP * density
        } else {
            (screenWidthDp - HORIZONTAL_MARGIN_DP * 2) * density
        }
        val maxH = (if (landscape) LANDSCAPE_MAX_HEIGHT_FRACTION else PORTRAIT_MAX_HEIGHT_FRACTION) *
            screenHeightDp * density

        val insetTopPx = (topInsetDp + VERTICAL_MARGIN_DP) * density
        val topPx = if ((posture == "HOVER" || posture == "FLAT_LANDSCAPE") && hingeTopPx != null) {
            val hingeTopDp = hingeTopPx / density
            min(insetTopPx, (hingeTopDp - HINGE_TOP_GAP_DP) * density)
        } else {
            insetTopPx
        }

        return CaptureCardGeometry(
            widthPx = cardWidth.roundToInt(),
            maxHeightPx = maxH.roundToInt(),
            topPaddingPx = topPx.roundToInt(),
            bottomPaddingPx = ((bottomInsetDp + VERTICAL_MARGIN_DP) * density).roundToInt(),
            wideScreen = wide,
            landscapeLike = landscape,
        )
    }
}
