package com.minddump.service.overlay.sidebar

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.roundToInt

/**
 * 原生边缘把手（对齐 ColorOS 智能侧边栏手感）：
 * - 窗口即触发条（贴边 ~28dp 窄条），从屏幕边缘到内侧捕获区整段接收手势；
 * - 视觉为近贴边 5×76dp 淡灰玻璃胶囊；
 * - 触摸手势委托给 [SidebarGestureTracker]：内滑为连续手势（SwipeStart/Move/Commit/Cancel），
 *   面板跟手滑出由 controller 执行；
 * - 轻点不触发动作（对齐原生）；长按 600ms 重置位置（位置也可在设置页调整）；无障碍激活走 [performClick]。
 */
class EdgeHandleView(
    context: Context,
    private val callbacks: Callbacks,
) : FrameLayout(context) {

    interface Callbacks {
        /** 无障碍激活入口（TalkBack 双击等），触摸路径不经过这里。 */
        fun onOpen()

        /** 内滑意图锁定：面板开始跟手。 */
        fun onSwipeStart()

        /** 内滑进行中：dxPx 为相对按下点的累计横向位移。 */
        fun onSwipeMove(dxPx: Float)

        /** 松手：committed=true 定格展开，false 回弹收回。 */
        fun onSwipeEnd(committed: Boolean)

        /** 用户触摸把手（auto_hide 模式的恢复信号，23 号 §12.10）。 */
        fun onInteract()

        fun onReset()
    }

    private val density = resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private val pill = View(context)
    private var side = SidebarSide.RIGHT
    // 内滑符号随侧别翻转：右侧把手内滑 = local x 减小（-1），左侧 = x 增大（+1）。
    private val tracker = SidebarGestureTracker(
        density = density,
        inwardSign = if (side == SidebarSide.RIGHT) -1f else 1f,
    )
    private var isDark = false
    private var edgeInsetPx = 0
    private var sizeScale = 1.0f
    private var baseOpacity = SidebarVisualTokens.HANDLE_ALPHA
    private var dimmed = false
    private var longPressRunnable: Runnable? = null

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = context.getString(
            com.minddump.service.R.string.sidebar_handle_content_description,
        )
        addView(
            pill,
            LayoutParams(
                dpInt(SidebarGeometry.HANDLE_PILL_WIDTH_DP),
                dpInt(SidebarGeometry.HANDLE_PILL_HEIGHT_DP),
                Gravity.CENTER_VERTICAL or Gravity.END,
            ),
        )
        applyPillStyle()
        applyPillMargins()
    }

    fun setSide(newSide: SidebarSide) {
        if (side == newSide) return
        side = newSide
        tracker.inwardSign = if (newSide == SidebarSide.RIGHT) -1f else 1f
        applyPillMargins()
    }

    /** 视觉胶囊外缘距窗口贴边一侧的留白（近贴边，见 [SidebarGeometry.HANDLE_EDGE_INSET_DP]）。 */
    fun setEdgeInset(insetPx: Int) {
        if (edgeInsetPx == insetPx) return
        edgeInsetPx = insetPx
        applyPillMargins()
    }

    private fun applyPillMargins() {
        // 把手只是触发入口（23 号 §12.10 定案）：仅灰条，无坞——v2 原样几何。
        val lp = pill.layoutParams as LayoutParams
        lp.gravity = Gravity.CENTER_VERTICAL or
            if (side == SidebarSide.RIGHT) Gravity.END else Gravity.START
        lp.marginEnd = if (side == SidebarSide.RIGHT) edgeInsetPx else 0
        lp.marginStart = if (side == SidebarSide.LEFT) edgeInsetPx else 0
        pill.layoutParams = lp
    }

    fun setDark(dark: Boolean) {
        if (isDark == dark) return
        isDark = dark
        applyPillStyle()
    }

    /** 把手大小缩放（23 号 §12.10，对齐 ColorOS 浮标「大小」）：仅缩放视觉胶囊，热区窗口不变。 */
    fun setSizeScale(scale: Float) {
        if (sizeScale == scale) return
        sizeScale = scale
        val lp = pill.layoutParams as LayoutParams
        lp.width = dpInt(SidebarGeometry.HANDLE_PILL_WIDTH_DP * scale)
        lp.height = dpInt(SidebarGeometry.HANDLE_PILL_HEIGHT_DP * scale)
        pill.layoutParams = lp
    }

    /** 把手透明度（对齐 ColorOS 浮标「透明度」）：压下动画的回落基准同步更新。 */
    fun setOpacity(alpha: Float) {
        if (baseOpacity == alpha && !dimmed) return
        baseOpacity = alpha
        if (!dimmed) {
            pill.animate().alpha(alpha).setDuration(RELEASE_FADE_MS)
                .setInterpolator(android.view.animation.PathInterpolator(0.1f, 0.7f, 0.15f, 1f))
                .start()
        }
    }

    /** 自动隐藏淡出/恢复（auto_hide 模式）：淡至近隐形，热区保留可再触摸恢复。 */
    fun setDimmed(value: Boolean) {
        if (dimmed == value) return
        dimmed = value
        pill.animate()
            .alpha(if (value) DIMMED_ALPHA else baseOpacity)
            .setDuration(DIM_FADE_MS)
            .setInterpolator(android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f))
            .start()
    }

    private fun applyPillStyle() {
        val colors = SidebarVisualTokens.handleColors(isDark)
        pill.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            colors,
        ).apply {
            cornerRadius = dp(999f)
            // 对齐原生浮标：无边框、无投影，透明度由 pill.alpha 统一控制。
            setStroke(0, Color.TRANSPARENT)
        }
        pill.alpha = baseOpacity
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 窗口整体即热区：从屏幕边缘按下即进入手势（对齐原生边缘触发）；
                // 按下即时点亮，让手指落上的瞬间就有"抓住把手"的反馈。
                setPillPressed(true)
                callbacks.onInteract()
                tracker.onDown(event.x, event.y, SystemClock.uptimeMillis())
                scheduleLongPress()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (tracker.shouldCancelLongPress(event.x, event.y)) {
                    cancelLongPressTimer()
                }
                when (val result = tracker.onMove(event.x, event.y)) {
                    is SidebarGestureResult.SwipeStart -> callbacks.onSwipeStart()
                    is SidebarGestureResult.SwipeMove -> callbacks.onSwipeMove(result.dxPx)
                    else -> Unit
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                cancelLongPressTimer()
                setPillPressed(false)
                when (tracker.onUp(event.x, event.y, SystemClock.uptimeMillis())) {
                    SidebarGestureResult.SwipeCommit -> callbacks.onSwipeEnd(committed = true)
                    SidebarGestureResult.SwipeCancel -> callbacks.onSwipeEnd(committed = false)
                    else -> Unit
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelLongPressTimer()
                setPillPressed(false)
                when (tracker.onCancel()) {
                    SidebarGestureResult.SwipeCancel -> callbacks.onSwipeEnd(committed = false)
                    else -> Unit
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** 仅无障碍激活（TalkBack）走这里；触摸路径不开门，对齐原生。 */
    override fun performClick(): Boolean {
        super.performClick()
        callbacks.onOpen()
        return true
    }

    /** 按下即时点亮、松手以非线性曲线回落：触摸瞬间就有"抓住把手"的原生手感。 */
    private fun setPillPressed(pressed: Boolean) {
        pill.animate()
            .alpha(if (pressed) SidebarVisualTokens.PRESSED_ALPHA else (if (dimmed) DIMMED_ALPHA else baseOpacity))
            .setDuration(if (pressed) 0L else RELEASE_FADE_MS)
            .setInterpolator(android.view.animation.PathInterpolator(0.1f, 0.7f, 0.15f, 1f))
            .start()
    }

    private fun scheduleLongPress() {
        cancelLongPressTimer()
        val runnable = Runnable {
            longPressRunnable = null
            if (tracker.onLongPress() == SidebarGestureResult.Reset) {
                callbacks.onReset()
            }
        }
        longPressRunnable = runnable
        handler.postDelayed(runnable, LONG_PRESS_MS)
    }

    private fun cancelLongPressTimer() {
        longPressRunnable?.let(handler::removeCallbacks)
        longPressRunnable = null
    }

    private fun dp(value: Float): Float = value * density

    private fun dpInt(value: Float): Int = dp(value).roundToInt()

    companion object {
        private const val LONG_PRESS_MS = 600L
        private const val RELEASE_FADE_MS = 120L

        /** auto_hide 淡出后的剩余透明度（仍可触摸恢复，23 号 §12.10）。 */
        private const val DIMMED_ALPHA = 0.06f
        private const val DIM_FADE_MS = 320L
    }
}
