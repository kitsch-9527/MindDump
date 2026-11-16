package com.minddump.service.overlay.sidebar

import android.annotation.SuppressLint
import android.content.Context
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
 * 原生边缘把手（21 号 §3.2/§3.3）：
 * - 40×96dp 透明热区，视觉为贴边 6×64dp 淡灰玻璃胶囊；
 * - 触摸手势委托给 [SidebarGestureTracker]；
 * - 长按 600ms 重置；轻点/右滑打开由 controller 执行。
 */
class EdgeHandleView(
    context: Context,
    private val callbacks: Callbacks,
) : FrameLayout(context) {

    interface Callbacks {
        fun onOpen()
        fun onDragStart()
        fun onDragMove(dyPx: Float)
        fun onDragEnd()
        fun onReset()
    }

    private val density = resources.displayMetrics.density
    private val tracker = SidebarGestureTracker(density = density)
    private val handler = Handler(Looper.getMainLooper())
    private val pill = View(context)
    private var side = SidebarSide.RIGHT
    private var isDark = false
    private var edgeGapPx = 0
    private var longPressRunnable: Runnable? = null

    init {
        isClickable = true
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = context.getString(
            com.minddump.service.R.string.sidebar_handle_content_description,
        )
        pill.elevation = dp(6f)
        addView(
            pill,
            LayoutParams(dpInt(6f), dpInt(64f), Gravity.CENTER_VERTICAL or Gravity.END),
        )
        applyPillStyle()
        applyPillMargins()
    }

    fun setSide(newSide: SidebarSide) {
        if (side == newSide) return
        side = newSide
        applyPillMargins()
    }

    /** 窗口已扩展到屏幕边缘；视觉胶囊保持距边缘 edgeGapPx。 */
    fun setEdgeGap(gapPx: Int) {
        if (edgeGapPx == gapPx) return
        edgeGapPx = gapPx
        applyPillMargins()
    }

    private fun applyPillMargins() {
        val lp = pill.layoutParams as LayoutParams
        lp.gravity = Gravity.CENTER_VERTICAL or
            if (side == SidebarSide.RIGHT) Gravity.END else Gravity.START
        lp.marginEnd = if (side == SidebarSide.RIGHT) edgeGapPx else 0
        lp.marginStart = if (side == SidebarSide.LEFT) edgeGapPx else 0
        pill.layoutParams = lp
    }

    /** 只有胶囊热区接收手势；窗口靠边缘的透明条只用于保持右滑连续性。 */
    private fun isInsideHotZone(x: Float): Boolean {
        val hot = dp(40f)
        return if (side == SidebarSide.RIGHT) {
            x >= width - edgeGapPx - hot && x <= width - edgeGapPx
        } else {
            x >= edgeGapPx && x <= edgeGapPx + hot
        }
    }

    fun setDark(dark: Boolean) {
        if (isDark == dark) return
        isDark = dark
        applyPillStyle()
    }

    private fun applyPillStyle() {
        val colors = SidebarVisualTokens.handleColors(isDark)
        pill.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            colors,
        ).apply {
            cornerRadius = dp(999f)
            setStroke(dpInt(1f), SidebarVisualTokens.handleStroke(isDark))
        }
        pill.alpha = SidebarVisualTokens.HANDLE_ALPHA
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // 透明边缘条不响应触摸；从视觉胶囊/热区按下才进入手势。
                if (!isInsideHotZone(event.x)) return false
                tracker.onDown(event.x, event.y, SystemClock.uptimeMillis())
                scheduleLongPress()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (tracker.shouldCancelLongPress(event.x, event.y)) {
                    cancelLongPressTimer()
                }
                when (val result = tracker.onMove(event.x, event.y)) {
                    is SidebarGestureResult.DragStart -> callbacks.onDragStart()
                    is SidebarGestureResult.DragMove -> callbacks.onDragMove(result.dyPx)
                    else -> Unit
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                cancelLongPressTimer()
                when (tracker.onUp(event.x, event.y, SystemClock.uptimeMillis())) {
                    // 统一走 performClick：触摸与 TalkBack 都从同一入口打开。
                    SidebarGestureResult.Open -> performClick()
                    SidebarGestureResult.DragEnd -> callbacks.onDragEnd()
                    else -> Unit
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelLongPressTimer()
                if (tracker.onCancel() == SidebarGestureResult.DragEnd) {
                    callbacks.onDragEnd()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        callbacks.onOpen()
        return true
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
    }
}
