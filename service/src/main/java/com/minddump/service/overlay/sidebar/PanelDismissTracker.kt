package com.minddump.service.overlay.sidebar

/**
 * 面板外滑关闭（v4 增补）：展开态向贴边一侧滑 → 面板跟手滑出，松手达标即关门回「待触发」。
 *
 * 分类完全复用 [SidebarGestureTracker]（内滑语义）：外滑 = 内滑符号取反——
 * 右侧面板外滑 = local x 增大（+1），左侧面板外滑 = x 减小（-1），与把手开门内滑对称。
 * 跟手曲线也与开门同跨度：reveal = 1 - dx / span（[revealFor]，span = 面板宽 × REVEAL_SPAN_FRACTION）。
 * 纯 Kotlin，无 Android 依赖，便于 JVM 单测。
 */
class PanelDismissTracker(
    density: Float,
    side: SidebarSide,
) {
    private val tracker = SidebarGestureTracker(
        density = density,
        inwardSign = outwardSign(side),
    )

    fun onDown(x: Float, y: Float, timeMs: Long) = tracker.onDown(x, y, timeMs)

    fun onMove(x: Float, y: Float): SidebarGestureResult = tracker.onMove(x, y)

    fun onUp(x: Float, y: Float, timeMs: Long): SidebarGestureResult = tracker.onUp(x, y, timeMs)

    fun onCancel(): SidebarGestureResult = tracker.onCancel()

    companion object {
        /** 外滑符号（把手内滑取反）：右停靠外滑 = x 增大，左停靠 = x 减小。 */
        fun outwardSign(side: SidebarSide): Float =
            if (side == SidebarSide.RIGHT) 1f else -1f

        /**
         * 外滑跟手比例：dxPx 为外滑累计位移，返回 reveal（1=全开，0=全滑出），钳制 [0,1]。
         * 跟手段恒 1:1 线性（直接操作跟手指）；非线性只落在松手后的 settle 段（controller
         * 的 [SmartSidebarOverlayController.settleReveal] 强调曲线）。
         */
        fun revealFor(dxPx: Float, spanPx: Float): Float =
            (1f - dxPx / spanPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    }
}
