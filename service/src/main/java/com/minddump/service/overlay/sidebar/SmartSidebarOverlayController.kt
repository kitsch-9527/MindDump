package com.minddump.service.overlay.sidebar

import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.minddump.core.external.ExternalActions
import com.minddump.core.settings.DEFAULT_THEME
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.settings.coerceGlassAlpha
import com.minddump.core.settings.coerceSmartSidebarHandleYPct
import com.minddump.core.ui.haptics.HapticEvent
import com.minddump.core.ui.haptics.Haptics
import com.minddump.service.EXTRA_OPEN_ROUTE
import com.minddump.service.EXTRA_TRIGGER_SOURCE
import com.minddump.service.EXTRA_TRIGGER_TRACE_ID
import com.minddump.service.R
import com.minddump.service.TRIGGER_SOURCE_SIDEBAR
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 智能侧边栏 v2 原生悬浮控制器（21 号 §3/§5、05 号 §5）。
 *
 * 由 [com.minddump.service.VolumeKeyAccessibilityService] 持有：
 * - 把手窗口：TYPE_ACCESSIBILITY_OVERLAY，全局常驻；
 * - 面板窗口：全屏 overlay + Compose 浮动卡片；
 * - 所有窗口操作独立 try/catch，失败只降级为“把手不可用”，不影响音量键 FSM。
 */
class SmartSidebarOverlayController(
    private val context: Context,
    private val settingsStore: TriggerSettingsStore,
    private val scope: CoroutineScope,
) {
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val haptics = Haptics(context)
    private val density = context.resources.displayMetrics.density

    private var settingsJob: Job? = null
    private var enabled = false
    private var side = SidebarSide.RIGHT
    private var handleYPct = 0.5f
    private var glassAlpha = 0.78f
    private var isDark = false
    private var theme = DEFAULT_THEME

    private var handleView: EdgeHandleView? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var handleEdgeGapPx = 0
    private var panelView: ComposeView? = null
    private var panelOwner: SidebarOverlayLifecycleOwner? = null
    private var panelOpen = false

    private val toolsState = MutableStateFlow(defaultTools())
    val tools: StateFlow<List<SidebarToolUi>> = toolsState.asStateFlow()

    val isPanelOpen: Boolean get() = panelOpen

    fun start() {
        settingsJob?.cancel()
        settingsJob = scope.launch {
            settingsStore.settingsFlow.collect { next ->
                runCatching { applySettings(next) }
                    .onFailure { Log.e(TAG, "apply_settings_failed", it) }
            }
        }
    }

    fun stop() {
        settingsJob?.cancel()
        settingsJob = null
        runCatching { closePanel() }
        removeHandle()
    }

    fun onConfigurationChanged() {
        runCatching {
            isDark = resolveDark(theme)
            if (panelOpen) {
                closePanel()
            } else {
                updateHandleLayout()
            }
        }.onFailure { Log.e(TAG, "config_change_failed", it) }
    }

    // ── Settings ────────────────────────────────────────────────────────────────

    private fun applySettings(next: TriggerSettings) {
        val prevSide = side
        val prevY = handleYPct
        val prevDark = isDark
        val prevGlass = glassAlpha
        val wasEnabled = enabled

        enabled = next.showSmartSidebarHandle
        side = SidebarSide.from(next.smartSidebarSide)
        handleYPct = coerceSmartSidebarHandleYPct(next.smartSidebarHandleYPct)
        glassAlpha = coerceGlassAlpha(next.glassAlpha)
        theme = next.theme
        isDark = resolveDark(theme)

        if (!enabled) {
            closePanel()
            removeHandle()
            return
        }

        if (panelOpen && (prevSide != side || prevY != handleYPct || prevDark != isDark || prevGlass != glassAlpha)) {
            closePanel()
        }

        if (handleView == null) {
            if (!panelOpen) attachHandle()
        } else {
            updateHandleLayout()
        }

        if (!wasEnabled && !panelOpen) {
            Log.i(TAG, "sidebar_handle_enabled side=$side y=$handleYPct")
        }
    }

    // ── Handle ──────────────────────────────────────────────────────────────────

    private fun attachHandle() {
        if (handleView != null || panelOpen || !enabled) return
        val initialGap = SidebarGeometry.edgeGapPx(readMetrics(), side, density)
        val view = EdgeHandleView(
            context,
            object : EdgeHandleView.Callbacks {
                override fun onOpen() = openPanel()
                override fun onDragStart() {
                    haptics.perform(HapticEvent.SWIPE_REVEAL)
                }

                override fun onDragMove(dyPx: Float) = moveHandleBy(dyPx)
                override fun onDragEnd() {
                    persistHandleY()
                    haptics.perform(HapticEvent.SWIPE_REVEAL)
                }

                override fun onReset() = resetHandle()
            },
        ).apply {
            setSide(side)
            setDark(isDark)
            setEdgeGap(initialGap)
        }
        val params = WindowManager.LayoutParams(
            dpInt(40f),
            dpInt(96f),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = sideGravity(side) or Gravity.CENTER_VERTICAL
            title = "MindDumpEdgeHandle"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        updateHandleParams(params)
        try {
            windowManager.addView(view, params)
            handleView = view
            handleParams = params
            applyGestureExclusion(view)
            // API 29-：rootWindowInsets 只有 attach 后才可读，post 一次补正。
            view.post { runCatching { updateHandleLayout() } }
            Log.i(TAG, "handle_attached side=$side y=$handleYPct")
        } catch (t: Throwable) {
            Log.e(TAG, "handle_attach_failed", t)
        }
    }

    private fun updateHandleLayout() {
        val params = handleParams ?: return
        val view = handleView ?: return
        updateHandleParams(params)
        view.setSide(side)
        view.setDark(isDark)
        runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "handle_layout_update_failed", it) }
        applyGestureExclusion(view)
    }

    private fun updateHandleParams(params: WindowManager.LayoutParams) {
        val metrics = readMetrics()
        val gap = SidebarGeometry.edgeGapPx(metrics, side, density)
        handleEdgeGapPx = gap
        // 窗口宽度 = 内移留白 + 40dp 热区，并一直延伸到屏幕边缘：
        // 这样从胶囊向右(朝边缘)滑动时 MOVE 不会移出窗口。
        params.width = gap + dpInt(40f)
        params.x = 0
        params.gravity = sideGravity(side) or Gravity.CENTER_VERTICAL
        params.y = SidebarGeometry.handleWindowYOffsetPx(
            metrics = metrics,
            handleYPct = handleYPct,
            windowHeightPx = params.height,
            density = density,
        )
        handleView?.setEdgeGap(gap)
    }

    private fun moveHandleBy(dyPx: Float) {
        val params = handleParams ?: return
        val view = handleView ?: return
        val metrics = readMetrics()
        val safe = dpInt(8f)
        val minCenter = metrics.topInsetPx + params.height / 2 + safe
        val maxCenter = metrics.heightPx - metrics.bottomInsetPx - params.height / 2 - safe
        val minY = minCenter - metrics.heightPx / 2
        val maxY = maxCenter - metrics.heightPx / 2
        val newY = if (maxY < minY) 0 else (params.y + dyPx.roundToInt()).coerceIn(minY, maxY)
        params.y = newY
        handleYPct = SidebarGeometry.handleYPctFromWindowYOffset(metrics, newY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun persistHandleY() {
        val pct = handleYPct
        scope.launch { settingsStore.setSmartSidebarHandleYPct(pct) }
    }

    private fun resetHandle() {
        handleYPct = 0.5f
        side = SidebarSide.RIGHT
        updateHandleLayout()
        scope.launch {
            settingsStore.setSmartSidebarSide("right")
            settingsStore.setSmartSidebarHandleYPct(0.5f)
        }
        haptics.perform(HapticEvent.HANDLE_WAKE)
        Toast.makeText(context, context.getString(R.string.sidebar_toast_reset), Toast.LENGTH_SHORT)
            .show()
    }

    private fun sideGravity(value: SidebarSide): Int =
        if (value == SidebarSide.RIGHT) Gravity.END else Gravity.START

    private fun applyGestureExclusion(view: EdgeHandleView) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val params = handleParams ?: return
        val hot = dpInt(40f)
        val left = if (side == SidebarSide.RIGHT) {
            params.width - handleEdgeGapPx - hot
        } else {
            handleEdgeGapPx
        }
        runCatching {
            view.setSystemGestureExclusionRects(
                listOf(Rect(left, 0, left + hot, params.height)),
            )
        }.onFailure { Log.w(TAG, "gesture_exclusion_failed", it) }
    }

    private fun removeHandle() {
        val view = handleView ?: return
        runCatching { windowManager.removeViewImmediate(view) }
            .onFailure { Log.w(TAG, "handle_remove_failed", it) }
        handleView = null
        handleParams = null
    }

    // ── Panel ───────────────────────────────────────────────────────────────────

    private fun openPanel() {
        if (panelOpen) return
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked == true) return
        // API 29- 的手势/系统栏 insets 依赖把手 rootWindowInsets，先取快照再移除把手。
        val metrics = readMetrics()
        removeHandle()
        toolsState.value = buildTools(availability = null)
        showPanel(metrics)
        haptics.perform(HapticEvent.HANDLE_WAKE)
        refreshAvailability()
    }

    private fun showPanel(metrics: SidebarScreenMetrics) {
        val owner = SidebarOverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val tools by toolsState.collectAsState()
                MaterialTheme(
                    colorScheme = if (isDark) darkColorScheme() else lightColorScheme(),
                ) {
                    SidebarPanelContent(
                        side = side,
                        handleYPct = handleYPct,
                        edgeGapPx = SidebarGeometry.edgeGapPx(metrics, side, density),
                        topInsetPx = metrics.topInsetPx,
                        bottomInsetPx = metrics.bottomInsetPx,
                        glassAlpha = glassAlpha,
                        isDark = isDark,
                        tools = tools,
                        onToolClick = { tool -> launchExternal(tool) },
                        onCapture = { launchApp(route = null, capture = true) },
                        onTrash = { launchApp(route = "#/trash", capture = false) },
                        onClose = { closePanel() },
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "MindDumpSidebarPanel"
        }
        tryEnableBlur(params)
        try {
            windowManager.addView(view, params)
            panelView = view
            panelOwner = owner
            panelOpen = true
            Log.i(TAG, "panel_opened side=$side y=$handleYPct")
        } catch (t: Throwable) {
            Log.e(TAG, "panel_attach_failed", t)
            owner.destroy()
            if (enabled) attachHandle()
        }
    }

    fun closePanel() {
        val view = panelView
        if (!panelOpen && view == null) return
        if (view != null) {
            runCatching { windowManager.removeViewImmediate(view) }
                .onFailure { Log.w(TAG, "panel_remove_failed", it) }
        }
        panelOwner?.destroy()
        panelView = null
        panelOwner = null
        panelOpen = false
        if (enabled) attachHandle()
        Log.i(TAG, "panel_closed")
    }

    private fun refreshAvailability() {
        scope.launch(Dispatchers.IO) {
            val next = buildTools(
                availability = ExternalActions.entries.associateWith { it.isAvailable(context) },
            )
            withContext(Dispatchers.Main) { toolsState.value = next }
        }
    }

    private fun buildTools(availability: Map<ExternalActions, Boolean>?): List<SidebarToolUi> =
        ExternalActions.entries.map { action ->
            SidebarToolUi(
                action = action,
                label = labelFor(action),
                brand = brandFor(action),
                available = availability?.get(action) ?: true,
            )
        }

    private fun labelFor(action: ExternalActions): String = context.getString(
        when (action) {
            ExternalActions.WECHAT_SCAN -> R.string.sidebar_tool_wechat_scan
            ExternalActions.WECHAT_PAYCODE -> R.string.sidebar_tool_wechat_paycode
            ExternalActions.ALIPAY_SCAN -> R.string.sidebar_tool_alipay_scan
            ExternalActions.ALIPAY_PAYCODE -> R.string.sidebar_tool_alipay_paycode
        },
    )

    private fun brandFor(action: ExternalActions): SidebarToolBrand = when (action) {
        ExternalActions.WECHAT_SCAN,
        ExternalActions.WECHAT_PAYCODE,
        -> SidebarToolBrand.WECHAT

        ExternalActions.ALIPAY_SCAN,
        ExternalActions.ALIPAY_PAYCODE,
        -> SidebarToolBrand.ALIPAY
    }

    private fun launchExternal(tool: SidebarToolUi) {
        if (!tool.available) {
            val res = if (tool.action.dependentPkg == "com.tencent.mm") {
                R.string.sidebar_toast_wechat_not_installed
            } else {
                R.string.sidebar_toast_alipay_not_installed
            }
            toast(res)
            return
        }
        closePanel()
        try {
            context.startActivity(tool.action.buildIntent())
        } catch (_: ActivityNotFoundException) {
            toast(
                if (tool.action.dependentPkg == "com.tencent.mm") {
                    R.string.sidebar_toast_wechat_not_installed
                } else {
                    R.string.sidebar_toast_alipay_not_installed
                },
            )
        } catch (t: Throwable) {
            Log.e(TAG, "external_launch_failed id=${tool.action.id}", t)
            toast(R.string.sidebar_toast_launch_failed)
        }
    }

    private fun launchApp(route: String?, capture: Boolean) {
        closePanel()
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (intent == null) {
            Log.e(TAG, "launch_app_no_launcher_intent")
            toast(R.string.sidebar_toast_launch_failed)
            return
        }
        intent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        if (capture) {
            intent.putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_SIDEBAR)
            intent.putExtra(EXTRA_TRIGGER_TRACE_ID, UUID.randomUUID().toString())
        }
        if (!route.isNullOrBlank()) {
            intent.putExtra(EXTRA_OPEN_ROUTE, route)
        }
        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "launch_app_failed route=$route capture=$capture", t)
            toast(R.string.sidebar_toast_launch_failed)
        }
    }

    private fun toast(resId: Int) {
        Toast.makeText(context, context.getString(resId), Toast.LENGTH_SHORT).show()
    }

    private fun defaultTools(): List<SidebarToolUi> = buildTools(availability = null)

    // ── Metrics / theme ─────────────────────────────────────────────────────────

    private fun readMetrics(): SidebarScreenMetrics {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets
            val gestures = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemGestures())
            val bars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
            return SidebarScreenMetrics(
                widthPx = bounds.width(),
                heightPx = bounds.height(),
                topInsetPx = bars.top,
                bottomInsetPx = bars.bottom,
                leftGestureInsetPx = gestures.left,
                rightGestureInsetPx = gestures.right,
            )
        }
        @Suppress("DEPRECATION")
        val point = Point().also { windowManager.defaultDisplay.getRealSize(it) }
        val root = handleView?.rootWindowInsets
        @Suppress("DEPRECATION")
        val top = root?.systemWindowInsetTop ?: 0
        @Suppress("DEPRECATION")
        val bottom = root?.systemWindowInsetBottom ?: 0
        val leftGesture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            root?.systemGestureInsets?.left ?: 0
        } else {
            0
        }
        val rightGesture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            root?.systemGestureInsets?.right ?: 0
        } else {
            0
        }
        return SidebarScreenMetrics(
            widthPx = point.x,
            heightPx = point.y,
            topInsetPx = top,
            bottomInsetPx = bottom,
            leftGestureInsetPx = leftGesture,
            rightGestureInsetPx = rightGesture,
        )
    }

    private fun resolveDark(themeValue: String): Boolean = when (themeValue) {
        "dark" -> true
        "light" -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun tryEnableBlur(params: WindowManager.LayoutParams) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        runCatching {
            if (windowManager.isCrossWindowBlurEnabled) {
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                params.blurBehindRadius = dpInt(24f)
            }
        }.onFailure { Log.w(TAG, "blur_behind_unavailable", it) }
    }

    private fun dpInt(value: Float): Int = (value * density).roundToInt()

    private companion object {
        const val TAG = "MindDumpSidebar"
    }
}
