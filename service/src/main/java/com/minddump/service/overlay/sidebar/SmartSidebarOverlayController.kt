package com.minddump.service.overlay.sidebar

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.animation.PathInterpolator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.CapsuleSaveDraft
import com.minddump.core.data.CapsuleSaveOutcome
import com.minddump.core.data.ClipboardCaptureGateway
import com.minddump.core.data.EmptyCapsuleContentException
import com.minddump.core.data.MediaDraft
import com.minddump.core.data.RecentCapsuleUi
import com.minddump.core.data.SidebarFeedRepository
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.TriggerSourceValues
import com.minddump.core.domain.CapsuleMediaItem
import com.minddump.core.external.ExternalActions
import com.minddump.core.settings.DEFAULT_HANDLE_OPACITY
import com.minddump.core.settings.DEFAULT_HANDLE_SIZE_SCALE
import com.minddump.core.settings.DEFAULT_THEME
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.settings.HANDLE_DISPLAY_ALWAYS
import com.minddump.core.settings.HANDLE_DISPLAY_AUTO_HIDE
import com.minddump.core.settings.coerceHandleOpacity
import com.minddump.core.settings.coerceHandleSizeScale
import com.minddump.core.settings.coerceSmartSidebarHandleYPct
import com.minddump.core.ui.haptics.HapticEvent
import com.minddump.core.ui.haptics.Haptics
import com.minddump.service.ACTION_CAPTURE
import com.minddump.service.CAPTURE_MODE_VOICE
import com.minddump.service.EXTRA_CAPTURE_MODE
import com.minddump.service.EXTRA_OPEN_ROUTE
import com.minddump.service.EXTRA_TRIGGER_SOURCE
import com.minddump.service.EXTRA_TRIGGER_TRACE_ID
import com.minddump.service.R
import com.minddump.service.TRIGGER_SOURCE_SIDEBAR
import java.util.UUID
import java.util.function.Consumer
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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
    private val feedRepository: SidebarFeedRepository,
    private val capsuleRepository: CapsuleRepository,
) {
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val haptics = Haptics(context)
    private val density = context.resources.displayMetrics.density

    private var settingsJob: Job? = null
    private var feedJob: Job? = null
    private var handleHideJob: Job? = null
    private var handleAttachRetries = 0
    private var handleDisplayMode: String = HANDLE_DISPLAY_ALWAYS
    private var handleSizeScale = DEFAULT_HANDLE_SIZE_SCALE
    private var handleOpacity = DEFAULT_HANDLE_OPACITY
    private var enabled = false

    // 侧别 / 深浅色用 Compose 快照状态：面板组合常驻后不再「每次开门重读一遍」，设置变更要能直接触发重组。
    private var side by mutableStateOf(SidebarSide.RIGHT)
    private var handleYPct = 0.5f
    private var isDark by mutableStateOf(false)
    private var theme = DEFAULT_THEME

    private var handleView: EdgeHandleView? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var panelView: ComposeView? = null
    private var panelOwner: SidebarOverlayLifecycleOwner? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var panelPhase = PanelPhase.HIDDEN
    private var panelInteractive = true
    private var panelFocusable = false
    private var revealSpanPx = 1f
    private var settleAnimator: ValueAnimator? = null
    private var settleGeneration = 0

    // 外滑关门（v4 增补）：跟手跨度（面板宽 × REVEAL_SPAN_FRACTION，与开门同跨度）与
    // 意图锁定时的 reveal 基线——回弹途中抓住也能从半程续滑，无跳变。
    private var dismissSpanPx = 1f
    private var dismissBaseReveal = 1f

    /** 把手自动隐藏状态机（§12.10 auto_hide 模式）：交互重置 8s 定时，到点淡出。 */
    private val autoHideMachine: HandleAutoHideMachine = HandleAutoHideMachine(
        displayMode = { handleDisplayMode },
        autoHideDelayMs = { HANDLE_AUTO_HIDE_DELAY_MS },
        scheduleTimer = { delay ->
            handleHideJob?.cancel()
            handleHideJob = scope.launch {
                kotlinx.coroutines.delay(delay)
                autoHideMachine.onTimeout()
            }
        },
        cancelTimer = { handleHideJob?.cancel() },
        onHidden = { handleView?.setDimmed(true) },
    )

    /** 面板滑出比例 0..1：内滑期间跟手变化，commit/cancel 由 settle 动画接管。 */
    private val revealFraction = MutableStateFlow(0f)

    private enum class PanelPhase { HIDDEN, REVEALING, OPEN, CLOSING }

    private val toolsState = MutableStateFlow(defaultTools())
    val tools: StateFlow<List<SidebarToolUi>> = toolsState.asStateFlow()

    /**
     * 待办 feed 面板状态（23 号 §3.2）：null = 首次 emission 前的骨架加载；
     * 由 start() 的常驻 collect 维护（§12.7 修正），面板开关不再启停。
     */
    private val feedState = MutableStateFlow<SidebarFeedState?>(null)

    /**
     * 最近胶囊 feed（24 号 §3.3，读路径 B）：同一常驻 collect 内并行收集（R7 复用
     * 单一生命周期）；StateFlow 等值去重 = DIFF（data class 结构相等不重推）。
     */
    private val recentState = MutableStateFlow<List<RecentCapsuleUi>?>(null)

    /**
     * 宿主背景模糊当前是否真的挂上了（24 号 D-18 兜底，2026-11-29 定案「scrim 回退」）：
     * [applyBlurBehind] 同步——系统跨窗口模糊不可用（省电模式/移除动画/API&lt;31）时为 false，
     * 内容层捕获层改画压暗 scrim 保可读性；模糊恢复经模糊可用性回调即时翻回。
     */
    private val backdropBlurActive = MutableStateFlow(false)

    private var collapseSettleJob: Job? = null

    /**
     * 收起功能条态（24 号 Q10）两段式状态机：内容态与窗口态拆开，窗口等内容层落位后才收缩
     * （见 [PanelCollapseMachine]）。toggle / 落位回调 / 兜底定时都在主线程，几何回调同步执行。
     */
    private val collapseMachine: PanelCollapseMachine = PanelCollapseMachine(
        scheduleSettleFallback = { delayMs ->
            collapseSettleJob?.cancel()
            collapseSettleJob = scope.launch {
                kotlinx.coroutines.delay(delayMs)
                if (panelPhase == PanelPhase.OPEN) collapseMachine.onCollapseSettled()
            }
        },
        cancelSettleFallback = {
            collapseSettleJob?.cancel()
            collapseSettleJob = null
        },
        applyWindowGeometry = { applyPanelWindowGeometry() },
    )

    /**
     * 收起态几何（开门时按全屏 metrics 算一次并缓存）：窗口收缩摆位与内容层过渡目标必须同源。
     * 各算各的会错位——API 29- 收缩时把手已摘、insets 读成 0；内容层若拿收缩后窗口的
     * constraints 当屏幕，收起位会退化成 topGap，功能条就被画到窗口外。
     *
     * [collapsedTopScreenPx] 是屏幕坐标，给窗口摆位；全屏面板窗口的原点不一定在屏幕原点
     * （实测 ColorOS frame = [0,状态栏高]），内容层用的是窗口坐标，所以收起前现读窗口偏移
     * 换算成 [collapsedTopPx]——不换算的话过渡结束时功能条会先停在偏低处、窗口收缩瞬间才跳位。
     */
    private var panelWidthPx = 0
    private var collapsedTopScreenPx = 0
    private val collapsedTopPx = MutableStateFlow(0)

    /** 功能条胶囊宽（收起态窗口宽度）：与内容层功能条定宽同源，窗口收缩后不多裁不少露。 */
    private var railWidthPx = 0

    /** 剪贴板 ⎘ 青圈激活态（Q12）：约 900ms 自动复位。 */
    private val clipboardRinging = MutableStateFlow(false)

    /** 剪贴板新落笔的胶囊（Q9）：最近区顶部弹入高亮 1.2s。 */
    private val flashCapsuleId = MutableStateFlow<String?>(null)

    /** 剪贴板动作进行中（防连击重复落笔）。 */
    private var clipboardBusy = false

    // ── 截图 / 图注 / 查看层（27 号 Q16–Q21）────────────────────────────────────

    /** 截图动作进行中（✂ 与长按共用，防重入）。 */
    private var captureBusy = false

    /** 剪贴板上次放行时刻（Q15 防抖窗口）。 */
    private var lastClipboardAcceptAtMs: Long? = null

    /** 截图网关：service 实例承载 takeScreenshot（Q17），PNG 临时文件落 cacheDir。 */
    private val screenshotGateway by lazy {
        ScreenshotCaptureGateway(context as? AccessibilityService, context.cacheDir)
    }

    /** 截图避让（Q17）：面板+把手整体隐藏，回调后按快照恢复（invariant：reveal 必达）。 */
    private val screenshotConcealer = ScreenshotConcealMachine(applyConcealed = { concealed ->
        if (concealed) applyConcealedForCapture() else applyRevealAfterCapture()
    })

    /** 截图确认卡（Q20）：✂ 落库后进 Confirming，收起 = Committed（药丸落位）。 */
    private val screenshotConfirm = ScreenshotConfirmState(
        fallbackPillText = context.getString(R.string.sidebar_screenshot_pill_preview),
    )

    /** 活跃胶囊全量媒体 map（Q19/Q21：图片标 / 图注 / 查看层单一数据源）。 */
    private val mediaState = MutableStateFlow<Map<String, List<CapsuleMediaItem>>>(emptyMap())

    /** 图片查看层状态（Q18）：面板窗口内全屏遮罩浮层；null = 关闭。 */
    private val viewerState = MutableStateFlow<SidebarViewerState?>(null)
    private var viewerJob: Job? = null

    /** 确认卡缩略图（截图刚落库、媒体流回流前的本地图 uri 兜底）。 */
    private val confirmShotUri = MutableStateFlow<String?>(null)

    /** 截屏落笔归因 source（27 号 §3.1）。 */
    private val sourceSidebarScreenshot = TriggerSourceValues.SIDEBAR_SCREENSHOT

    /**
     * 剪贴板读取网关（24 号 §4.1，W6）：面板窗口 FLAG_NOT_FOCUSABLE——
     * Android 10+ 非焦点窗口读剪贴板恒受限，readText 的空结果按 policy 判定驱动降级。
     */
    private val clipboardGateway = ClipboardCaptureGateway(
        readRaw = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        },
        isRestrictedEnvironment = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q },
    )

    /** 面板内语音播放（P0-3 定案：面板内 MediaPlayer 方案）。 */
    private var voicePlayer: MediaPlayer? = null
    private var voiceFocusRequest: AudioFocusRequest? = null
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    val isPanelOpen: Boolean get() = panelPhase != PanelPhase.HIDDEN

    fun start() {
        settingsJob?.cancel()
        settingsJob = scope.launch {
            settingsStore.settingsFlow.collect { next ->
                runCatching { applySettings(next) }
                    .onFailure { Log.e(TAG, "apply_settings_failed", it) }
            }
        }
        // 待办 + 最近 feed 常驻 collect（23 号 §12.7 / 24 号 §3.1）：面板开门即有数据，
        // 服务重启后无需先开一次面板。单一 Job 双 collect、绑定 controller 生命周期
        // （stop 取消），无 R2 泄漏面；StateFlow 等值去重，主线程压力可忽略（R1 复核）。
        feedJob?.cancel()
        feedJob = scope.launch(Dispatchers.IO) {
            launch {
                feedRepository.observeFeed().collect { todoFeed ->
                    val next = SidebarFeedState.of(todoFeed, stagingBadge = feedState.value?.stagingBadge)
                    withContext(Dispatchers.Main) { feedState.value = next }
                }
            }
            launch {
                feedRepository.observeRecentFeed().collect { rows ->
                    withContext(Dispatchers.Main) { recentState.value = rows }
                }
            }
            launch {
                capsuleRepository.observeActiveMedia().collect { map ->
                    withContext(Dispatchers.Main) { mediaState.value = map }
                }
            }
        }
        // 模糊可用性常驻监听（24 号 D-18 兜底）：省电模式/移除动画翻转时展开态即时切换
        // blur ↔ scrim，不用重开面板；stop 注销。
        registerBlurAvailabilityListener()
    }

    fun stop() {
        settingsJob?.cancel()
        settingsJob = null
        feedJob?.cancel()
        feedJob = null
        autoHideMachine.stop()
        handleHideJob?.cancel()
        handleHideJob = null
        unregisterBlurAvailabilityListener()
        backdropBlurActive.value = false
        runCatching { releasePanelHost() }
        removeHandle()
    }

    fun onConfigurationChanged() {
        metricsCache = null
        // 屏幕 / 密度 / 方向变了：面板宿主缓存的几何随之失效，整个移除（面板若开着即视为已关），
        // 空闲后重建。面板开着时把手是摘掉的，这里要补挂回去。
        runCatching {
            val panelWasOpen = panelPhase != PanelPhase.HIDDEN
            releasePanelHost()
            isDark = resolveDark(theme)
            if (handleView == null) {
                if (enabled) attachHandle()
            } else {
                updateHandleLayout()
            }
            if (panelWasOpen) {
                handleView?.setDimmed(false)
                autoHideMachine.onInteraction()
            }
        }.onFailure { Log.e(TAG, "config_change_failed", it) }
        schedulePanelHostPrepare()
    }

    // ── Settings ────────────────────────────────────────────────────────────────

    private fun applySettings(next: TriggerSettings) {
        val prevSide = side
        val prevY = handleYPct
        val prevDark = isDark
        val wasEnabled = enabled

        enabled = next.showSmartSidebarHandle
        side = SidebarSide.from(next.smartSidebarSide)
        handleYPct = coerceSmartSidebarHandleYPct(next.smartSidebarHandleYPct)
        // glassAlpha 与侧栏解耦（24 号 P4-2/V12）：浮空面板无卡背景，滑块不再影响侧栏
        // （录入卡面板仍响应，作用域见 08 号）。
        theme = next.theme
        isDark = resolveDark(theme)

        // 把手外观（§12.10）：大小/透明度热生效；显示模式切换时重置自动隐藏状态。
        val prevHandleMode = handleDisplayMode
        handleDisplayMode = next.handleDisplayMode
        handleSizeScale = coerceHandleSizeScale(next.handleSizeScale)
        handleOpacity = coerceHandleOpacity(next.handleOpacity)
        handleView?.setSizeScale(handleSizeScale)
        handleView?.setOpacity(handleOpacity)
        if (prevHandleMode != handleDisplayMode) {
            if (handleDisplayMode == HANDLE_DISPLAY_AUTO_HIDE) {
                autoHideMachine.onInteraction()
            } else {
                autoHideMachine.stop()
                handleView?.setDimmed(false)
            }
        }

        if (!enabled) {
            closePanel()
            releasePanelHost()
            removeHandle()
            return
        }

        if (panelPhase != PanelPhase.HIDDEN && (prevSide != side || prevY != handleYPct || prevDark != isDark)) {
            closePanel()
        }

        if (handleView == null) {
            if (panelPhase == PanelPhase.HIDDEN) attachHandle()
        } else {
            updateHandleLayout()
        }

        if (!wasEnabled && panelPhase == PanelPhase.HIDDEN) {
            Log.i(TAG, "sidebar_handle_enabled side=$side y=$handleYPct")
        }
    }

    // ── Handle ──────────────────────────────────────────────────────────────────

    private fun attachHandle() {
        if (handleView != null || panelPhase != PanelPhase.HIDDEN || !enabled) return
        val view = EdgeHandleView(
            context,
            object : EdgeHandleView.Callbacks {
                // 仅无障碍激活（TalkBack）走 onOpen；触摸开门全部由内滑手势完成。
                override fun onOpen() = openPanel()

                override fun onSwipeStart() {
                    if (isKeyguardLocked()) return
                    // 震动在面板出现之前：意图锁定的瞬间先震，面板随后跟手滑出。
                    haptics.perform(HapticEvent.HANDLE_WAKE)
                    revealSpanPx = (SidebarGeometry.panelWidthPx(readMetrics(), density) *
                        REVEAL_SPAN_FRACTION).coerceAtLeast(1f)
                    showPanel(interactive = false)
                }

                override fun onSwipeMove(dxPx: Float) {
                    if (panelPhase == PanelPhase.HIDDEN) return
                    revealFraction.value = (dxPx / revealSpanPx).coerceIn(0f, 1f)
                }

                override fun onInteract() {
                    autoHideMachine.onInteraction()
                    handleView?.setDimmed(false)
                }

                override fun onSwipeEnd(committed: Boolean) {
                    if (panelPhase == PanelPhase.HIDDEN) return
                    if (committed) {
                        // 震动已在滑动意图锁定时(面板出现前)发出；松手直接定格展开。
                        revealFraction.value = 1f
                        commitPanel()
                    } else {
                        settleReveal(0f, CANCEL_SETTLE_MS) { hidePanel() }
                    }
                }




                override fun onReset() = resetHandle()
            },
        ).apply {
            setSide(side)
            setDark(isDark)
            setEdgeInset(dpInt(SidebarGeometry.HANDLE_EDGE_INSET_DP))
        }
        val params = WindowManager.LayoutParams(
            SidebarGeometry.handleHotWidthPx(density),
            SidebarGeometry.handleWindowHeightPx(density),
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
            handleAttachRetries = 0
            view.setSizeScale(handleSizeScale)
            view.setOpacity(handleOpacity)
            view.setDark(isDark)
            applyGestureExclusion(view)
            // API 29-：rootWindowInsets 只有 attach 后才可读，post 一次补正。
            view.post { runCatching { updateHandleLayout() } }
            // 把手就位 = 无障碍 overlay token 可用：空闲时把面板宿主建好（见 schedulePanelHostPrepare）。
            schedulePanelHostPrepare()
            Log.i(TAG, "handle_attached side=$side y=$handleYPct")
        } catch (t: Throwable) {
            Log.e(TAG, "handle_attach_failed", t)
            // 服务重连瞬间 TYPE_ACCESSIBILITY_OVERLAY token 可能未就绪（settings-put
            // 快速重绑路径实测）：有界退避重试，不阻塞音量键 FSM（05 号 §5.7 隔离约定）。
            if (t is WindowManager.BadTokenException && handleAttachRetries < HANDLE_ATTACH_MAX_RETRIES) {
                handleAttachRetries++
                scope.launch {
                    kotlinx.coroutines.delay(HANDLE_ATTACH_RETRY_MS)
                    if (enabled && handleView == null && panelPhase == PanelPhase.HIDDEN) {
                        attachHandle()
                    }
                }
            }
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
        // 窗口 = 贴边触发条(见 handleHotWidthPx)：从屏幕边缘到内侧捕获区整段接手势。
        // 把手只是触发入口（§12.10）：高度恒定 v2 值，与内容无关。
        params.width = SidebarGeometry.handleHotWidthPx(density)
        params.height = SidebarGeometry.handleWindowHeightPx(density)
        params.x = 0
        params.gravity = sideGravity(side) or Gravity.CENTER_VERTICAL
        params.y = SidebarGeometry.handleWindowYOffsetPx(
            metrics = metrics,
            handleYPct = handleYPct,
            windowHeightPx = params.height,
            density = density,
        )
        handleView?.setEdgeInset(dpInt(SidebarGeometry.HANDLE_EDGE_INSET_DP))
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
        // 排除区覆盖整条触发条：返回手势不抢触摸，内滑 MOVE 也不中断。
        runCatching {
            view.setSystemGestureExclusionRects(
                listOf(Rect(0, 0, params.width, params.height)),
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

    /** 无障碍激活入口：不经过手势，直接动画展开。 */
    private fun openPanel() {
        if (panelPhase != PanelPhase.HIDDEN) return
        if (isKeyguardLocked()) return
        toolsState.value = buildTools(availability = null)
        showPanel(interactive = false)
        haptics.perform(HapticEvent.HANDLE_WAKE)
        revealFraction.value = 1f
        commitPanel()
    }

    /** 面板窗口的内容宿主：ComposeView + 它的生命周期 owner（进程内只建一次，组合常驻）。 */
    private class PanelHost(val view: ComposeView, val owner: SidebarOverlayLifecycleOwner)

    /**
     * 收起态 / 功能条几何在宿主创建与每次开门时算一次并缓存：窗口摆位与内容层共用同一组值；
     * 把手 Y / 屏幕变了会走 closePanel（applySettings / 配置变更）。
     */
    private fun cachePanelGeometry(metrics: SidebarScreenMetrics) {
        panelWidthPx = SidebarGeometry.panelWidthPx(metrics, density)
        railWidthPx = SidebarGeometry.toolRailWidthPx(metrics, density)
        collapsedTopScreenPx = SidebarGeometry.collapsedPanelTopPx(metrics, handleYPct, density)
    }

    private fun buildPanelHost(metrics: SidebarScreenMetrics): PanelHost {
        val owner = SidebarOverlayLifecycleOwner()
        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent { PanelContent(metrics) }
        }
        return PanelHost(view, owner)
    }

    /** 面板内容（常驻组合：首次创建后一直复用，开门不再从头组合）。 */
    @Composable
    private fun PanelContent(metrics: SidebarScreenMetrics) {
        // reveal 以 State 直读（不在这里取值）：跟手滑出时只有图层 lambda 订阅它，每帧不重组整棵面板。
        val revealState = revealFraction.collectAsState()
        val tools by toolsState.collectAsState()
        // colorScheme 是 ~130 个 Color 的对象图，按深浅色 remember，不随每次重组重建。
        val colorScheme = remember(isDark) { if (isDark) darkColorScheme() else lightColorScheme() }
        MaterialTheme(colorScheme = colorScheme) {
            val feed by feedState.collectAsState()
            val recent by recentState.collectAsState()
            val isCollapsed by collapseMachine.contentCollapsed.collectAsState()
            val isWindowCollapsed by collapseMachine.windowCollapsed.collectAsState()
            val collapsedTop by collapsedTopPx.collectAsState()
            val ringing by clipboardRinging.collectAsState()
            val flashId by flashCapsuleId.collectAsState()
            val mediaMap by mediaState.collectAsState()
            val confirmCard by screenshotConfirm.state.collectAsState()
            val shotUri by confirmShotUri.collectAsState()
            val viewer by viewerState.collectAsState()
            val blurActive by backdropBlurActive.collectAsState()
            SidebarPanelContent(
                side = side,
                panelMarginPx = SidebarGeometry.panelEdgeMarginPx(density),
                panelWidthPx = panelWidthPx,
                railWidthPx = railWidthPx,
                topInsetPx = metrics.topInsetPx,
                bottomInsetPx = metrics.bottomInsetPx,
                revealFraction = { revealState.value },
                collapsed = isCollapsed,
                windowCollapsed = isWindowCollapsed,
                collapsedTopPx = collapsedTop,
                tools = tools,
                feedState = feed,
                recentState = recent,
                flashCapsuleId = flashId,
                clipboardRinging = ringing,
                backdropBlurActive = blurActive,
                activeMedia = mediaMap,
                confirmCard = confirmCard as? ScreenshotConfirmState.State.Confirming,
                confirmShotUri = shotUri,
                viewerState = viewer,
                onToolClick = { tool -> launchExternal(tool) },
                onCapture = { launchApp(route = null, capture = true) },
                onClipboardCapture = { onClipboardCapture() },
                onScreenshotCapture = { onScreenshotCapture() },
                onToggleCollapse = { toggleCollapse() },
                onCollapseSettled = { onCollapseSettled() },
                onOpenSettings = { launchApp(route = "#/settings", capture = false) },
                onVoiceHold = { launchVoiceHold() },
                onInbox = { launchApp(route = "#/inbox", capture = false) },
                onTrash = { launchApp(route = "#/trash", capture = false) },
                onRecentOpenAll = { launchApp(route = "#/home?type=ALL", capture = false) },
                onTodoToggle = { capsuleId, ordinal, expectedText, done, onFailure ->
                    onTodoToggle(capsuleId, ordinal, expectedText, done, onFailure)
                },
                onTodoOpen = { capsuleId -> launchApp(route = "#/editor/$capsuleId", capture = false) },
                onTodoPlay = { capsuleId -> onVoicePlay(capsuleId) },
                onTodoOpenAll = { launchApp(route = "#/home?type=ORANGE", capture = false) },
                onRecentOpen = { capsuleId -> launchApp(route = "#/editor/$capsuleId", capture = false) },
                onRecentCopy = { capsuleId -> onRecentCopy(capsuleId) },
                onRecentDelete = { capsuleId -> onRecentDelete(capsuleId) },
                onRecentPlay = { capsuleId -> onVoicePlay(capsuleId) },
                onScreenshotAttach = { capsuleId -> runScreenshotCapture(attachTo = capsuleId) },
                onSaveCaption = { capsuleId, mediaId, text -> onSaveCaption(capsuleId, mediaId, text) },
                onCaptionFocus = { focused -> setPanelFocusable(focused) },
                onConfirmCollapse = { screenshotConfirm.commitCurrent() },
                onOpenViewer = { capsuleId -> openViewer(capsuleId) },
                onCloseViewer = { closeViewer() },
                onViewerPage = { delta -> pageViewer(delta) },
                onDeleteMedia = { mediaId -> onDeleteMedia(mediaId) },
                onClose = { closePanel() },
                onDismissStart = { onPanelDismissStart() },
                onDismissProgress = { dx -> onPanelDismissProgress(dx) },
                onDismissEnd = { committed -> onPanelDismissEnd(committed) },
            )
        }
    }

    // ── 面板宿主常驻（开面板 / 展开动画卡顿修复，2026-11-28）────────────────────────
    //
    // 真机帧统计（PGU110，debug 包）：面板内容每「从头组合」一次要 40–138ms——开门整棵树重组
    // 遍历 100–138ms、从功能条展开 40ms，而只卸载不组合的收起首帧遍历仅 0.3ms。预热无用
    // （窗口一撤组合随之销毁，实测预热后首帧仍 138ms）。对策：窗口与组合在进程内只建一次，
    // 关门只是「藏」——视图不可见 + 不可触摸 + 全屏几何复位——再开门直接复用，不再付组合成本。
    // 把手挂上后空闲即建好；侧栏被关闭 / 服务停止 / 屏幕配置变更（缓存的几何随之失效）才真正移除。

    private var prepareJob: Job? = null
    private var prepareHideJob: Job? = null

    /** 模糊兜底 watchdog：收起/关门后延迟检查 blur flag 是否残留。 */
    private var blurGuardJob: Job? = null

    /** 把手挂上后调度：空闲 [PREPARE_DELAY_MS] 且面板关着就把宿主建好（建好后转藏）。 */
    private fun schedulePanelHostPrepare() {
        if (panelView != null || prepareJob != null) return
        prepareJob = scope.launch {
            kotlinx.coroutines.delay(PREPARE_DELAY_MS)
            prepareJob = null
            if (panelView == null && enabled && panelPhase == PanelPhase.HIDDEN) {
                ensurePanelHost()
            }
        }
    }

    /**
     * 确保面板宿主在位（窗口已挂、组合已建）。首次创建以全透明窗口挂载并画满几帧，让组合 /
     * 布局 / 数据回流都跑一遍，再由 [hidePanelWindow] 转藏；拿不到绘制回调时兜底定时转藏。
     * 失败（如服务刚连上 overlay token 未就绪）返回 null，不改变任何状态。
     */
    private fun ensurePanelHost(): PanelHost? {
        val existingView = panelView
        val existingOwner = panelOwner
        if (existingView != null && existingOwner != null) return PanelHost(existingView, existingOwner)
        return runCatching {
            // API 29- 的系统栏 insets 依赖把手 rootWindowInsets；把手挂载着，可直接读。
            val metrics = readMetrics()
            cachePanelGeometry(metrics)
            val host = buildPanelHost(metrics)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                title = "MindDumpSidebarPanel"
                alpha = 0f // 首建的几帧全透明：只跑组合与布局，不露脸。
                // ColorOS 会把未声明 cutout 模式的全屏 overlay 整体压到状态栏下方
                // （实测 PLY110 frame=[0,141][1272,2772]），窗口坐标就不再等于屏幕坐标：
                // 展开态按窗口高度居中会整体偏低，且 topInset 被重复扣一次。与把手/原生
                // ColorOSEdgePanel 同款设 SHORT_EDGES，让窗口从 y=0 开始。
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            // 宿主背景模糊（24 号 D-18）：展开态由 showPanel / applyPanelWindowGeometry
            // 临时挂 FLAG_BLUR_BEHIND，收起成功能条 / 关门时摘掉——常挂会在窗口收缩 /
            // relayout 后残留整屏模糊（实测）。全屏窗口的模糊作用于整屏背景（系统栏也会糊）。
            windowManager.addView(host.view, params)
            panelView = host.view
            panelOwner = host.owner
            panelParams = params
            panelInteractive = false
            scheduleHideAfterPreparedFrames(host.view)
            Log.i(TAG, "panel_host_created")
            host
        }.onFailure { Log.e(TAG, "panel_host_create_failed", it) }.getOrNull()
    }

    private fun scheduleHideAfterPreparedFrames(view: ComposeView) {
        var draws = 0
        runCatching {
            view.viewTreeObserver.addOnDrawListener(object : ViewTreeObserver.OnDrawListener {
                override fun onDraw() {
                    if (draws >= PREPARED_FRAMES) return
                    draws++
                    if (draws < PREPARED_FRAMES) return
                    val observer = view.viewTreeObserver
                    // onDraw 派发期间不允许摘监听（ViewTreeObserver 抛 IllegalStateException），挪到下一轮消息里摘；
                    // 宿主常驻，监听必须摘掉，否则之后每一帧都会回调。
                    view.post {
                        if (observer.isAlive) observer.removeOnDrawListener(this)
                        hidePanelWindowIfIdle()
                    }
                }
            })
        }
        prepareHideJob?.cancel()
        prepareHideJob = scope.launch {
            kotlinx.coroutines.delay(PREPARED_MAX_MS)
            hidePanelWindowIfIdle()
        }
    }

    /** 首建后的收尾：面板仍关着（用户没来开门）→ 转藏；已显示 / 显示中 → 只清兜底定时。 */
    private fun hidePanelWindowIfIdle() {
        prepareHideJob?.cancel()
        prepareHideJob = null
        if (panelPhase == PanelPhase.HIDDEN) hidePanelWindow()
    }

    /**
     * 藏面板：视图不可见（WMS 随之撤掉 surface，隐藏期间不占图形缓冲）+ 不可触摸。组合保留。
     * 这里不动窗口几何：从收起态（胶囊大小的窗口）关门时把窗口拉回全屏要多付一次整窗 relayout，
     * 而面板已经看不见了——全屏几何留到下次 [showPanel] 一并处理。
     */
    private fun hidePanelWindow() {
        val view = panelView ?: return
        val params = panelParams ?: return
        collapseMachine.reset()
        params.alpha = 1f
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        // 焦点还原（Q19 图注聚焦的兜底）：关门不允许残留可聚焦 overlay 吞按键。
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        panelFocusable = false
        applyBlurBehind(params, enabled = false)
        panelInteractive = false
        view.visibility = View.INVISIBLE
        val failure = runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "panel_hide_failed", it) }
            .exceptionOrNull()
        if (failure != null) {
            // 隐藏失败：参数里的 blur 可能没落到窗口上，直接移除宿主保证不残留。
            recoverFromBlurFailure("hide", failure)
        } else {
            scheduleBlurGuard()
        }
    }

    /** 真正移除面板宿主：侧栏被关闭 / 服务停止 / 屏幕配置变更。 */
    private fun releasePanelHost() {
        prepareJob?.cancel()
        prepareJob = null
        prepareHideJob?.cancel()
        prepareHideJob = null
        settleAnimator?.cancel()
        settleAnimator = null
        collapseMachine.reset()
        blurGuardJob?.cancel()
        blurGuardJob = null
        val view = panelView
        if (view != null) {
            val removed = runCatching { windowManager.removeViewImmediate(view) }
                .onFailure { Log.w(TAG, "panel_remove_failed", it) }
                .isSuccess
            if (!removed) {
                // 兜底：移除失败时先摘 blur + 隐藏，再重试移除；窗口销毁是 blur 的最终保险。
                val params = panelParams
                if (params != null) {
                    applyBlurBehind(params, enabled = false)
                    runCatching { windowManager.updateViewLayout(view, params) }
                        .onFailure { Log.e(TAG, "panel_remove_recovery_failed", it) }
                }
                view.visibility = View.INVISIBLE
                runCatching { windowManager.removeView(view) }
                    .onFailure { Log.e(TAG, "panel_remove_retry_failed", it) }
                scope.launch {
                    kotlinx.coroutines.delay(PANEL_REMOVE_RETRY_DELAY_MS)
                    runCatching { windowManager.removeViewImmediate(view) }
                        .onFailure { Log.e(TAG, "panel_remove_delayed_failed", it) }
                }
            }
        }
        panelOwner?.destroy()
        panelView = null
        panelOwner = null
        panelParams = null
        panelFocusable = false
        panelPhase = PanelPhase.HIDDEN
        revealFraction.value = 0f
        stopVoicePlayback()
    }

    /** 显示面板（内滑期间不可触摸、fraction 从 0 跟手增长）：复用常驻组合，不重建。 */
    private fun showPanel(interactive: Boolean) {
        if (panelPhase != PanelPhase.HIDDEN) return
        prepareJob?.cancel()
        prepareJob = null
        val view = panelView ?: ensurePanelHost()?.view ?: return
        val params = panelParams ?: return
        // 每次开门重算几何：面板关着的时候把手位置可能变过；上次若是收起态关的，窗口还是胶囊大小，
        // 这里一并恢复全屏。
        cachePanelGeometry(readMetrics())
        applyFullscreenGeometry(params)
        params.alpha = 1f
        params.flags = if (interactive) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        applyBlurBehind(params, enabled = true)
        panelInteractive = interactive
        view.visibility = View.VISIBLE
        try {
            windowManager.updateViewLayout(view, params)
            panelPhase = PanelPhase.REVEALING
            Log.i(TAG, "panel_shown interactive=$interactive side=$side y=$handleYPct")
        } catch (t: Throwable) {
            Log.e(TAG, "panel_show_failed", t)
            // 显示失败：先摘 blur + 隐藏；relayout 再失败就移除宿主，避免一直糊屏。
            applyBlurBehind(params, enabled = false)
            view.visibility = View.INVISIBLE
            panelPhase = PanelPhase.HIDDEN
            revealFraction.value = 0f
            val failure = runCatching { windowManager.updateViewLayout(view, params) }
                .exceptionOrNull()
            if (failure != null) {
                recoverFromBlurFailure("show", failure)
            } else {
                scheduleBlurGuard()
            }
        }
    }

    /** 松手提交：面板定格展开、接管触摸、移除把手、刷新 staging 角标（23 号 §3.3）。 */
    private fun commitPanel() {
        if (panelPhase != PanelPhase.REVEALING) return
        panelPhase = PanelPhase.OPEN
        setPanelInteractive(true)
        removeHandle()
        refreshAvailability()
        refreshStagingBadge()
        Log.i(TAG, "panel_opened side=$side y=$handleYPct")
    }

    /** staging 角标只在开门时直查一次（§3.3）；feed 本体由常驻 collect 维护（§12.7）。 */
    private fun refreshStagingBadge() {
        scope.launch(Dispatchers.IO) {
            val staging = feedRepository.stagingCount()
            withContext(Dispatchers.Main) {
                feedState.value?.let { cur -> feedState.value = cur.copy(stagingBadge = staging) }
            }
        }
    }

    /** 关门终点（回弹 / 关闭共用）：面板转藏、把手恢复；组合留着下次复用。 */
    private fun hidePanel() {
        if (panelView == null) return
        hidePanelWindow()
        panelPhase = PanelPhase.HIDDEN
        revealFraction.value = 0f
        metricsCache = null
        stopVoicePlayback()
        autoHideMachine.onInteraction()
        handleView?.setDimmed(false)
        if (enabled) attachHandle()
        Log.i(TAG, "panel_closed")
    }

    fun closePanel() {
        when (panelPhase) {
            PanelPhase.HIDDEN, PanelPhase.CLOSING -> return
            PanelPhase.OPEN, PanelPhase.REVEALING -> Unit
        }
        // 截图确认卡 / 查看层随面板关闭收尾（Q20：关面板 = 自动确认落位，截图不丢）。
        setPanelFocusable(false)
        screenshotConfirm.commitCurrent()
        confirmShotUri.value = null
        closeViewer()
        panelPhase = PanelPhase.CLOSING
        settleReveal(0f, CANCEL_SETTLE_MS) { hidePanel() }
    }

    // ── 外滑关门（v4 增补）：与开门内滑对称，展开态向贴边一侧滑回「待触发」把手态 ──

    /**
     * 外滑意图锁定（[PanelDismissTracker] 达 6dp 横向主导）：停掉在途 settle 动画，
     * 以当前 reveal 为基线接手跟手——回弹途中抓住也能从半程续滑，无跳变。
     */
    private fun onPanelDismissStart() {
        if (panelPhase != PanelPhase.OPEN || collapseMachine.contentCollapsed.value) return
        settleAnimator?.cancel()
        dismissBaseReveal = revealFraction.value.coerceIn(0f, 1f)
        dismissSpanPx = (panelWidthPx * REVEAL_SPAN_FRACTION).coerceAtLeast(1f)
    }

    /** 外滑跟手：reveal 从锁定基线按外滑位移滑出（曲线 [PanelDismissTracker.revealFor]）。 */
    private fun onPanelDismissProgress(dxPx: Float) {
        if (panelPhase != PanelPhase.OPEN || collapseMachine.contentCollapsed.value) return
        revealFraction.value = dismissBaseReveal * PanelDismissTracker.revealFor(dxPx, dismissSpanPx)
    }

    /**
     * 外滑松手：达标（位移 ≥40dp 或速度 ≥0.8dp/ms，与开门同阈值）走 [closePanel] 收尾链路
     * （确认卡落位 / 查看层关闭 → settle 收 0 → hidePanel 重挂把手 = 待触发）；未达标从当前
     * 值非线性回弹归位（settleReveal 强调曲线，与开门回弹同款手感）。
     */
    private fun onPanelDismissEnd(committed: Boolean) {
        if (panelPhase != PanelPhase.OPEN) return
        if (collapseMachine.contentCollapsed.value) {
            // 多点触控撞上收起切换：不走关门，非线性回弹归位即可。
            settleReveal(1f, CANCEL_SETTLE_MS) { }
            return
        }
        if (committed) {
            haptics.perform(HapticEvent.HANDLE_WAKE)
            closePanel()
        } else {
            settleReveal(1f, CANCEL_SETTLE_MS) { }
        }
    }

    /**
     * 把手仍挂载时把面板动画到目标比例；结束时执行提交/回弹/收尾。
     * 用平台 ValueAnimator：服务进程没有 Compose MonotonicFrameClock，Animatable 会崩。
     */
    private fun settleReveal(target: Float, durationMs: Long, onDone: () -> Unit) {
        settleAnimator?.cancel()
        val generation = ++settleGeneration
        val animator = ValueAnimator.ofFloat(revealFraction.value, target).apply {
            this.duration = durationMs
            interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener {
                if (generation == settleGeneration) revealFraction.value = it.animatedValue as Float
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled && generation == settleGeneration) onDone()
                }
            })
        }
        settleAnimator = animator
        animator.start()
    }

    private fun setPanelInteractive(interactive: Boolean) {
        val params = panelParams ?: return
        val view = panelView ?: return
        if (panelInteractive == interactive) return
        panelInteractive = interactive
        params.flags = if (interactive) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "panel_interactive_update_failed", it) }
    }

    /**
     * 面板窗口焦点切换（27 号 Q19 真机实测）：面板窗口常挂 FLAG_NOT_FOCUSABLE，
     * 图注输入框拿不到焦点、IME 弹不出——聚焦输入行时临时移除该 flag，失焦/关闭还原。
     */
    fun setPanelFocusable(focusable: Boolean) {
        val params = panelParams ?: return
        val view = panelView ?: return
        if (panelFocusable == focusable) return
        panelFocusable = focusable
        params.flags = if (focusable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "panel_focusable_update_failed", it) }
    }

    private fun isKeyguardLocked(): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguard?.isKeyguardLocked == true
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

    // ── 待办闭环（23 号 §3.4/§10.1） ────────────────────────────────────────────

    /**
     * 勾掉/撤销：落库即真，UI optimistic done 态由面板本地列表承载（W4）。
     * 写入走 [CapsuleRepository.setTodoDone]（25 号 X3）：同一事务里改正文任务行的标记并同步待办行，
     * [expectedText] 是点击时的行文本，目标行已被别处改动时仓库拒绝写入。
     * TodoChanged 发布在 repository 内 → bridge → SPA 增量刷新（W5）。
     * 写失败回主线程回调 [onFailure]，面板回退乐观态（S22）。
     */
    private fun onTodoToggle(
        capsuleId: String,
        ordinal: Int,
        expectedText: String,
        done: Boolean,
        onFailure: () -> Unit,
    ) {
        haptics.perform(HapticEvent.TODO_TOGGLE)
        scope.launch(Dispatchers.IO) {
            capsuleRepository.setTodoDone(capsuleId, ordinal, done, expectedText)
                .onFailure {
                    Log.e(TAG, "todo_toggle_failed capsule=$capsuleId ordinal=$ordinal done=$done", it)
                    withContext(Dispatchers.Main) { onFailure() }
                }
        }
    }

    // ── v4 剪贴板一键落笔记 / 收起态 / 语音（24 号 §3.4/§10.1） ─────────────────

    /**
     * 剪贴板一键落笔记三态（Q9/Q12）：⎘ 青圈激活（~900ms）→
     * - 读到非空白：createQuickNote（IO）→ 新药丸弹入最近区高亮 + toast「✓ 已存为随手记」，面板保留（可连续存）；
     * - 真为空：toast「剪贴板里没有可保存的文字」；
     * - 受限（W6）：不静默失败——关面板 → 唤起快速输入宿主（焦点窗口内可读）。
     * 失败映射：EmptyCapsuleContentException → 空态（W9）；其余 → 「保存失败，请重试」（W7）。
     */
    private fun onClipboardCapture() {
        if (panelPhase != PanelPhase.OPEN || clipboardBusy) return
        clipboardBusy = true
        clipboardRinging.value = true
        scope.launch {
            kotlinx.coroutines.delay(CLIPBOARD_RING_MS)
            clipboardRinging.value = false
            clipboardBusy = false
        }
        scope.launch(Dispatchers.IO) {
            // Q15 防抖：ring 激活期内二击忽略（双击不产重复胶囊，不做内容级去重）。
            if (ClipboardCaptureRules.shouldIgnoreRepeatClick(lastClipboardAcceptAtMs, System.currentTimeMillis())) {
                clipboardBusy = false
                return@launch
            }
            val text = clipboardGateway.readText()
            when {
                clipboardGateway.lastReadFailedByPolicy() -> withContext(Dispatchers.Main) {
                    // W6 降级：先关面板再出输入泡（音量键优先同序，21 号 §3.1）。
                    closePanel()
                    startQuickInputActivity()
                }

                ClipboardCaptureRules.sanitize(
                    isPlainText = clipboardHasPlainText(),
                    text = text,
                ) == null -> withContext(Dispatchers.Main) {
                    // Q15：空剪贴板 / MIME 非纯文本 → 同一空态文案。
                    toast(R.string.sidebar_clipboard_empty)
                }

                else -> {
                    val payload = ClipboardCaptureRules.sanitize(
                        isPlainText = clipboardHasPlainText(),
                        text = text,
                    ).orEmpty()
                    lastClipboardAcceptAtMs = System.currentTimeMillis()
                    val result = runCatching { feedRepository.createQuickNote(payload) }
                        .getOrElse { Result.failure(it) }
                    withContext(Dispatchers.Main) {
                        result.fold(
                            onSuccess = { capsuleId ->
                                flashCapsuleId.value = capsuleId
                                scope.launch {
                                    kotlinx.coroutines.delay(FLASH_CLEAR_MS)
                                    if (flashCapsuleId.value == capsuleId) flashCapsuleId.value = null
                                }
                                toast(R.string.sidebar_clipboard_saved)
                            },
                            onFailure = { e ->
                                if (e is EmptyCapsuleContentException) {
                                    toast(R.string.sidebar_clipboard_empty)
                                } else {
                                    Log.e(TAG, "quick_note_failed", e)
                                    toast(R.string.sidebar_clipboard_saved_failed)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    // ── 截图双入口 / 图注 / 查看层（27 号 Q16–Q21）──────────────────────────────

    /** ✂ 一键截图（Q20，attachTo = null）：conceal → takeScreenshot → 新随手记 → 确认卡。 */
    private fun onScreenshotCapture() {
        runScreenshotCapture(attachTo = null)
    }

    /**
     * 截图共用链路（Q16/Q17/Q20）：面板+把手整体隐藏 → takeScreenshot →
     * - attachTo = null（✂）：saveCapsule 新 FLASH 胶囊（正文=回退预览文案，D10：两条写路径
     *   均拒空正文）→ 确认卡（Q20「输入后新增笔记」的呈现顺序；数据层截图即落库）；
     * - attachTo = 胶囊（展开卡长按复制 600ms，Q16）：appendMediaItems 存进已有胶囊
     *   （TODO 模式胶囊拒收 → 「该笔记不支持图片附件」，D9）。
     * 失败三边界（Q17）：<11 / 无障碍未连接 / 错误回调（含 FLAG_SECURE）→ 对应 toast；
     * reveal 必达（先于 toast 与状态更新）。
     */
    private fun runScreenshotCapture(attachTo: String?) {
        if (panelPhase != PanelPhase.OPEN || captureBusy) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            toast(R.string.sidebar_screenshot_unsupported)
            return
        }
        captureBusy = true
        haptics.perform(HapticEvent.HANDLE_WAKE)
        scope.launch {
            // Q25/T6 先判后做：目标胶囊是 TODO 模式 → 不隐藏、不截屏，直接拒收 toast。
            // （appendMediaItems 内同判定保留为并发兜底；此处提前拦下，省一次无效截屏。）
            if (attachTo != null && capsuleRepository.isTodoModeCapsule(attachTo)) {
                captureBusy = false
                toast(R.string.sidebar_screenshot_media_rejected)
                return@launch
            }
            val startedAt = System.currentTimeMillis()
            val snapshot = SidebarVisibilitySnapshot(
                panelOpen = true,
                contentCollapsed = collapseMachine.contentCollapsed.value,
                handleShown = handleView != null,
            )
            Log.i(TAG, "shot_capture begin attachTo=$attachTo")
            try {
                screenshotConcealer.conceal(snapshot)
                kotlinx.coroutines.delay(CONCEAL_SETTLE_MS)
                // 超时保护（27 号 P1 真机教训）：takeScreenshot 回调若不到达，
                // 不能永久卡住 conceal（侧边栏消失）与 captureBusy（后续全失效）。
                val outcome = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) { screenshotGateway.capture() }
                    ?: ScreenshotCaptureGateway.Outcome.Failed
                Log.i(TAG, "shot_capture outcome=$outcome elapsed=${System.currentTimeMillis() - startedAt}ms")

                var capsuleId: String? = null
                var mediaId: Long? = null
                var saveRejected = false
                var saveFailed = false
                if (outcome is ScreenshotCaptureGateway.Outcome.Captured) {
                    val shotUri = "file://${outcome.file.absolutePath}"
                    val draft = MediaDraft(
                        uri = shotUri,
                        mimeType = "image/png",
                        width = outcome.width,
                        height = outcome.height,
                        sizeBytes = outcome.sizeBytes,
                    )
                    val result = if (attachTo == null) {
                        capsuleRepository.saveCapsule(
                            CapsuleSaveDraft(
                                id = null,
                                content = context.getString(R.string.sidebar_screenshot_pill_preview),
                                capsuleType = CapsuleTypeValues.BLUE,
                                inputMethod = InputMethodValues.MANUAL,
                                source = sourceSidebarScreenshot,
                                mediaItems = listOf(draft),
                            ),
                        ).map { saved ->
                            (saved as? CapsuleSaveOutcome.Saved)?.capsule?.id.orEmpty()
                        }
                    } else {
                        capsuleRepository.appendMediaItems(attachTo, listOf(draft)).map { attachTo }
                    }
                    result.onSuccess { id ->
                        capsuleId = id.ifBlank { null }
                        mediaId = runCatching {
                            capsuleRepository.observeMediaItems(id).first()
                                .lastOrNull { it.mimeType.startsWith("image/") }?.id
                        }.getOrNull()
                        // 截图即正文的胶囊同步补正文（详情编辑器只渲染正文 markdown，附件行不渲染；
                        // 不内联 /media/ 图片详情页无图——2026-11-29 真机用户报告）
                        if (attachTo == null && capsuleId != null && mediaId != null) {
                            runCatching {
                                capsuleRepository.setScreenshotCaption(
                                    capsuleId = capsuleId!!,
                                    mediaId = mediaId!!,
                                    caption = null,
                                    fallbackText = context.getString(R.string.sidebar_screenshot_pill_preview),
                                )
                            }.onFailure { Log.w(TAG, "shot_content_sync_failed capsule=$capsuleId", it) }
                        }
                        Log.i(TAG, "shot_save ok capsule=$capsuleId media=$mediaId")
                    }.onFailure { failure ->
                        saveFailed = true
                        if (failure.message?.contains("todo_mode_media_not_supported") == true) {
                            saveRejected = true
                        }
                        Log.e(TAG, "screenshot_save_failed attachTo=$attachTo", failure)
                    }
                    if (capsuleId == null) runCatching { outcome.file.delete() }
                    if (capsuleId != null) confirmShotUri.value = shotUri
                }

                withContext(Dispatchers.Main) {
                    screenshotConcealer.reveal()
                    Log.i(TAG, "shot_capture done elapsed=${System.currentTimeMillis() - startedAt}ms")
                    when {
                        capsuleId != null && attachTo == null -> {
                            toast(R.string.sidebar_screenshot_saved_toast)
                            screenshotConfirm.onShotCaptured(capsuleId!!, mediaId ?: -1L)
                            flashCapsuleId.value = capsuleId
                        }

                        capsuleId != null -> {
                            toast(R.string.sidebar_screenshot_attached_toast)
                            flashCapsuleId.value = capsuleId
                        }

                        saveRejected -> toast(R.string.sidebar_screenshot_media_rejected)
                        saveFailed -> toast(R.string.sidebar_screenshot_save_failed)
                        outcome is ScreenshotCaptureGateway.Outcome.UnsupportedVersion ->
                            toast(R.string.sidebar_screenshot_unsupported)

                        outcome is ScreenshotCaptureGateway.Outcome.NoService ->
                            toast(R.string.sidebar_screenshot_need_accessibility)

                        else -> toast(R.string.sidebar_screenshot_secure_block)
                    }
                }
            } finally {
                // reveal 必达（27 号 §3.2 不变式）：任何异常路径都不允许侧边栏留在隐藏态。
                screenshotConcealer.reveal()
                captureBusy = false
            }
        }
    }

    /** 图注保存（Q19）：读改写 media extensions 的 caption 键（确认卡与展开卡附件行共用）；
     *  截图随手记同时同步正文——主页标题/侧边栏药丸/详情都以正文为展示源，图注不上正文
     *  就永远显示回退文案「屏幕截图」（2026-11-29 真机用户报告）。 */
    private fun onSaveCaption(capsuleId: String, mediaId: Long, text: String) {
        scope.launch(Dispatchers.IO) {
            capsuleRepository.setScreenshotCaption(
                capsuleId = capsuleId,
                mediaId = mediaId,
                caption = text.takeIf { it.isNotBlank() },
                fallbackText = context.getString(R.string.sidebar_screenshot_pill_preview),
            ).onFailure { Log.w(TAG, "caption_save_failed capsule=$capsuleId media=$mediaId", it) }
        }
    }

    /** 图片查看层（Q18）：单流常驻 collect，附件增删自动回流；删空自动关层。 */
    private fun openViewer(capsuleId: String) {
        viewerJob?.cancel()
        viewerJob = scope.launch {
            capsuleRepository.observeMediaItems(capsuleId).collect { items ->
                withContext(Dispatchers.Main) {
                    if (items.isEmpty()) {
                        viewerState.value = null
                        viewerJob?.cancel()
                    } else {
                        val previous = viewerState.value
                        viewerState.value = if (previous?.capsuleId == capsuleId) {
                            previous.copy(items = items, index = previous.index.coerceAtMost(items.size - 1))
                        } else {
                            SidebarViewerState(capsuleId = capsuleId, items = items, index = 0)
                        }
                    }
                }
            }
        }
    }

    private fun closeViewer() {
        viewerJob?.cancel()
        viewerJob = null
        viewerState.value = null
    }

    private fun pageViewer(delta: Int) {
        val current = viewerState.value ?: return
        if (current.items.isEmpty()) return
        val n = current.items.size
        viewerState.value = current.copy(index = ((current.index + delta) % n + n) % n)
    }

    private fun onDeleteMedia(mediaId: Long) {
        scope.launch(Dispatchers.IO) {
            capsuleRepository.removeMediaItem(mediaId)
                .onFailure { Log.w(TAG, "media_delete_failed id=$mediaId", it) }
        }
    }

    /**
     * 截图避让实现（Q17）：面板窗口 INVISIBLE（WMS 撤 surface → 截屏产物不可见）+ 摘把手；
     * 几何与组合不动（reveal 原位恢复，不触发 hidePanel 的状态机复位链）。
     */
    private fun applyConcealedForCapture() {
        val view = panelView ?: return
        val params = panelParams ?: return
        settleAnimator?.cancel()
        setPanelInteractive(false)
        applyBlurBehind(params, enabled = false)
        view.visibility = View.INVISIBLE
        runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "capture_conceal_failed", it) }
        if (handleView != null) removeHandle()
    }

    /** 截图后按 conceal 前快照恢复（面板开/收起、把手有无；blur 只在展开态回归）。 */
    private fun applyRevealAfterCapture() {
        val view = panelView ?: return
        val params = panelParams ?: return
        val interactive = panelPhase == PanelPhase.OPEN && !collapseMachine.contentCollapsed.value
        applyBlurBehind(params, enabled = interactive)
        view.visibility = View.VISIBLE
        setPanelInteractive(interactive)
        runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "capture_reveal_failed", it) }
        if (enabled && handleView == null && panelPhase == PanelPhase.HIDDEN) attachHandle()
    }

    /** Q15：剪贴板 MIME 是否纯文本（ClipDescription 判定；异常按非纯文本处理）。 */
    private fun clipboardHasPlainText(): Boolean = try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.primaryClip?.description?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
    } catch (t: Throwable) {
        false
    }

    /**
     * 快速输入宿主（P0-2 核对回写 §3.5）：FlashNoteOverlayActivity 已退役
     * （service Manifest 注释「不再注册/启动」，零 Manifest 变更红线），W6 剪贴板降级
     * 落 ACTION_CAPTURE 透明宿主（SPA Capture，焦点窗口可读剪贴板）；
     * 预填剪贴板为 SPA 侧后续项（C scope），native 侧以 source=sidebar 归因。
     */
    private fun startQuickInputActivity() {
        val intent = Intent(ACTION_CAPTURE).apply {
            setPackage(context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_SIDEBAR)
            putExtra(EXTRA_TRIGGER_TRACE_ID, UUID.randomUUID().toString())
        }
        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "quick_input_launch_failed", t)
            toast(R.string.sidebar_toast_launch_failed)
        }
    }

    /**
     * 收起功能条态切换（Q10）：展开 ↔ 只剩功能条胶囊（[SidebarGeometry.PANEL_COLLAPSED_HEIGHT_DP] 高、
     * 垂直对齐把手原位）。内容态/窗口态的两段式时序见 [PanelCollapseMachine]：
     * 收起时窗口等内容层落位（[onCollapseSettled]）才收缩；展开时先还原全屏窗口。
     * 收起态窗口外触摸直达宿主 App（不渲染捕获层）。
     */
    private fun toggleCollapse() {
        if (panelPhase != PanelPhase.OPEN) return
        var windowTop = 0
        if (!collapseMachine.contentCollapsed.value) {
            // 收起前把屏幕坐标的收起位换算成窗口坐标（面板此时已布局，偏移可现读）。
            windowTop = panelTopOnScreen()
            collapsedTopPx.value = collapsedTopScreenPx - windowTop
        }
        collapseMachine.toggle()
        Log.i(
            TAG,
            "panel_collapsed=${collapseMachine.contentCollapsed.value} " +
                "top=$collapsedTopScreenPx windowTop=$windowTop",
        )
    }

    /** 全屏面板窗口原点的屏幕 Y（窗口坐标换算用；窗口尚未布局时退化为 0）。 */
    private fun panelTopOnScreen(): Int {
        val view = panelView ?: return 0
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return location[1]
    }

    /** 收起过渡落位（内容层回调）：面板已不在 OPEN 态（关闭中）则不收缩。 */
    private fun onCollapseSettled() {
        if (panelPhase != PanelPhase.OPEN) return
        collapseMachine.onCollapseSettled()
    }

    /** 收起/展开窗口几何：展开 = 全屏 MATCH_PARENT（捕获层承载关闭），收起 = 胶囊大小。 */
    private fun applyPanelWindowGeometry() {
        val params = panelParams ?: return
        val view = panelView ?: return
        if (collapseMachine.windowCollapsed.value) {
            params.width = railWidthPx
            params.height = SidebarGeometry.panelCollapsedHeightPx(density)
            params.gravity = Gravity.TOP or sideGravity(side)
            params.x = SidebarGeometry.panelEdgeMarginPx(density)
            // 与内容层过渡目标同源（屏幕坐标，开门时缓存），窗口收缩瞬间功能条屏幕位置不变。
            params.y = collapsedTopScreenPx
            // 只剩功能条：摘掉整屏背景模糊，避免收缩后残留糊屏。
            applyBlurBehind(params, enabled = false)
        } else {
            applyFullscreenGeometry(params)
            applyBlurBehind(params, enabled = true)
        }
        val failure = runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "panel_geometry_update_failed", it) }
            .exceptionOrNull()
        if (failure != null) {
            // 几何更新失败：blur 状态可能不一致，直接移除宿主兜底。
            recoverFromBlurFailure(
                "geometry_collapsed=${collapseMachine.windowCollapsed.value}",
                failure,
            )
        } else {
            scheduleBlurGuard()
        }
    }

    private fun applyFullscreenGeometry(params: WindowManager.LayoutParams) {
        params.width = WindowManager.LayoutParams.MATCH_PARENT
        params.height = WindowManager.LayoutParams.MATCH_PARENT
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 0
        params.y = 0
    }

    /**
     * 展开态宿主背景模糊（24 号 D-18，2026-11-29 用户定案）：
     * 全屏面板窗口临时挂 [WindowManager.LayoutParams.FLAG_BLUR_BEHIND]；收起成功能条 /
     * 关门时摘掉——常挂会在窗口收缩 / relayout 后残留整屏模糊（实测）。
     * 仅 API 31+ 且系统跨窗口模糊可用时生效；不可用时保持透明背景。
     */
    private fun applyBlurBehind(params: WindowManager.LayoutParams, enabled: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            backdropBlurActive.value = false
            return false
        }
        return runCatching {
            val active = enabled && windowManager.isCrossWindowBlurEnabled
            if (active) {
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                params.setBlurBehindRadius(dpInt(BLUR_RADIUS_DP))
            } else {
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                params.setBlurBehindRadius(0)
                if (enabled) Log.i(TAG, "panel_blur_unavailable")
            }
            backdropBlurActive.value = active
            active
        }.getOrElse { t ->
            // 任何异常都不能把 blur flag 留在参数里：下一次 relayout 可能把它带上。
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
            runCatching { params.setBlurBehindRadius(0) }
            backdropBlurActive.value = false
            Log.w(TAG, "blur_apply_failed enabled=$enabled", t)
            false
        }
    }

    /** 跨窗口模糊可用性回调（API 31+）：注册时即回调一次当前态，之后省电/移除动画等翻转时回调。 */
    private var blurAvailabilityListener: Consumer<Boolean>? = null

    private fun registerBlurAvailabilityListener() {
        if (blurAvailabilityListener != null) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val listener = Consumer<Boolean> { available -> onBlurAvailabilityChanged(available) }
        runCatching {
            windowManager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
            blurAvailabilityListener = listener
        }.onFailure { Log.w(TAG, "blur_listener_register_failed", it) }
    }

    private fun unregisterBlurAvailabilityListener() {
        val listener = blurAvailabilityListener ?: return
        blurAvailabilityListener = null
        runCatching {
            windowManager.removeCrossWindowBlurEnabledListener(listener)
        }.onFailure { Log.w(TAG, "blur_listener_unregister_failed", it) }
    }

    /**
     * 模糊可用性翻转（24 号 D-18 兜底，2026-11-29 定案「scrim 回退」）：全屏展开态按系统新状态
     * 重跑 [applyBlurBehind] + relayout——可用→blur 回归、兜底 scrim 淡出；不可用→flag 摘掉、
     * 捕获层压暗 scrim 接管。收起/关门后 blur 本就不挂，只同步内容层状态，不 relayout。
     */
    private fun onBlurAvailabilityChanged(available: Boolean) {
        val view = panelView
        val params = panelParams
        val expanded = panelPhase != PanelPhase.HIDDEN && !collapseMachine.windowCollapsed.value
        if (view == null || params == null || !expanded) {
            backdropBlurActive.value = false
            Log.i(TAG, "panel_blur_availability available=$available expanded=$expanded noop")
            return
        }
        applyBlurBehind(params, enabled = true)
        val failure = runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "panel_blur_relayout_failed", it) }
            .exceptionOrNull()
        if (failure != null) {
            recoverFromBlurFailure("blur_availability available=$available", failure)
        }
        Log.i(TAG, "panel_blur_availability available=$available applied")
    }

    /**
     * 模糊相关 relayout 失败时的兜底：直接移除面板宿主（窗口销毁 = blur 必消失），
     * 再补挂把手。宁可下次开门重建面板，也不让整屏一直糊着。
     */
    private fun recoverFromBlurFailure(reason: String, t: Throwable?) {
        Log.w(TAG, "blur_recovery_remove_host reason=$reason", t)
        releasePanelHost()
        if (enabled) attachHandle()
    }

    /**
     * 模糊残留 watchdog（600ms）：收起成功能条 / 关门后若 blur flag 仍留在窗口参数里，
     * 强制清除；清除 relayout 再失败就移除宿主。正常路径是同步清除的，这里只兜底。
     */
    private fun scheduleBlurGuard() {
        blurGuardJob?.cancel()
        blurGuardJob = scope.launch {
            kotlinx.coroutines.delay(BLUR_GUARD_DELAY_MS)
            blurGuardJob = null
            val params = panelParams ?: return@launch
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@launch
            val blurSet =
                (params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0
            val shouldHaveBlur = panelPhase != PanelPhase.HIDDEN &&
                !collapseMachine.windowCollapsed.value
            if (!blurSet || shouldHaveBlur) return@launch
            Log.w(TAG, "blur_guard_clearing phase=$panelPhase")
            applyBlurBehind(params, enabled = false)
            val view = panelView ?: return@launch
            val failure = runCatching { windowManager.updateViewLayout(view, params) }
                .exceptionOrNull()
            if (failure != null) recoverFromBlurFailure("blur_guard", failure)
        }
    }


    /** 复制全文（V8）：系统剪贴板（写剪贴板无需权限），toast 确认。 */
    private fun onRecentCopy(capsuleId: String) {
        scope.launch(Dispatchers.IO) {
            val content = runCatching { capsuleRepository.getById(capsuleId)?.content }
                .getOrNull() ?: return@launch
            withContext(Dispatchers.Main) {
                runCatching {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("minddump", content))
                    toast(R.string.sidebar_recent_copied)
                }.onFailure { Log.w(TAG, "copy_failed", it) }
            }
        }
    }

    /** 删除进回收站（V8）：softDelete（D 类），recent feed Flow 推送自动移出列表。 */
    private fun onRecentDelete(capsuleId: String) {
        scope.launch(Dispatchers.IO) {
            runCatching { capsuleRepository.softDeleteById(capsuleId) }
                .onSuccess {
                    withContext(Dispatchers.Main) { toast(R.string.sidebar_recent_deleted) }
                }
                .onFailure { Log.e(TAG, "recent_delete_failed id=$capsuleId", it) }
        }
    }

    /**
     * 语音 ▶ 面板内播放（P0-3 定案：MediaPlayer 方案）：
     * voiceRecordingPath 直播；播放前 AudioFocusRequest（TRANSIENT，语音短促），
     * 失焦/完成/关面板即释放（R5 缓解）。
     */
    private fun onVoicePlay(capsuleId: String) {
        scope.launch(Dispatchers.IO) {
            val path = runCatching { capsuleRepository.getById(capsuleId)?.voiceRecordingPath }
                .getOrNull()
            if (path == null) {
                Log.w(TAG, "voice_play_no_path id=$capsuleId")
                return@launch
            }
            withContext(Dispatchers.Main) { playVoiceFile(path) }
        }
    }

    private fun playVoiceFile(path: String) {
        stopVoicePlayback()
        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener { loss ->
                if (loss < 0) stopVoicePlayback()
            }
            .build()
        if (audioManager.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Log.w(TAG, "voice_play_focus_denied")
            return
        }
        voiceFocusRequest = focusRequest
        runCatching {
            voicePlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(path)
                setOnCompletionListener { stopVoicePlayback() }
                prepare()
                start()
            }
        }.onFailure { e ->
            Log.e(TAG, "voice_play_failed", e)
            stopVoicePlayback()
        }
    }

    /** 释放播放器并放弃音频焦点（完成/失焦/关面板/stop 共用）。 */
    private fun stopVoicePlayback() {
        voicePlayer?.runCatching {
            stop()
            release()
        }
        voicePlayer = null
        voiceFocusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        voiceFocusRequest = null
    }

    /**
     * 按住说话（P3-3 跳转矩阵 / P3-4 注 1 核对）：关面板 → CAPTURE 透明宿主
     * （CAPTURE_MODE_VOICE，SPA 侧立即开始录音；source=sidebar 归因）。
     */
    private fun launchVoiceHold() {
        closePanel()
        val intent = Intent(ACTION_CAPTURE).apply {
            setPackage(context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_SIDEBAR)
            putExtra(EXTRA_TRIGGER_TRACE_ID, UUID.randomUUID().toString())
            putExtra(EXTRA_CAPTURE_MODE, CAPTURE_MODE_VOICE)
        }
        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "voice_hold_launch_failed", t)
            toast(R.string.sidebar_toast_launch_failed)
        }
    }

    private fun defaultTools(): List<SidebarToolUi> = buildTools(availability = null)

    // ── Metrics / theme ─────────────────────────────────────────────────────────

    /**
     * API 30+ 的屏幕 metrics 短缓存：内滑开始的回调里会连读两次（revealSpan + showPanel），
     * `currentWindowMetrics` 每次都要建 window context + binder，直接落在手势头一帧前的主线程上。
     * 面板关闭 / 配置变更即清，不会用到过期值。API 29- 的 insets 依赖把手窗口是否挂载，不缓存。
     */
    private var metricsCache: SidebarScreenMetrics? = null

    private fun readMetrics(): SidebarScreenMetrics {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            metricsCache?.let { return it }
            return windowMetricsRPlus().also { metricsCache = it }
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

    private fun windowMetricsRPlus(): SidebarScreenMetrics {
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

    private fun resolveDark(themeValue: String): Boolean = when (themeValue) {
        "dark" -> true
        "light" -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun dpInt(value: Float): Int = (value * density).roundToInt()

    private companion object {
        const val TAG = "MindDumpSidebar"

        /** 内滑满开距离占面板宽度的比例；1/0.55 ≈ 手指滑过 55% 卡片宽度即满开。 */
        const val REVEAL_SPAN_FRACTION = 0.55f
        const val CANCEL_SETTLE_MS = 140L
        const val HANDLE_ATTACH_MAX_RETRIES = 3
        const val HANDLE_ATTACH_RETRY_MS = 300L
        const val HANDLE_AUTO_HIDE_DELAY_MS = 8_000L

        /** flash 高亮后清空 flashCapsuleId 的延迟（覆盖 UI 端 1.2s 高亮）。 */
        const val FLASH_CLEAR_MS = 1_300L

        /** conceal → takeScreenshot 的间隔：等 WMS 撤 surface + SurfaceFlinger 移除 behind-blur。
         *  90ms 实测不够（PGU110：截出 blur 未消的帧，27 号 §12.3），400ms 覆盖 blur 事务。 */
        const val CONCEAL_SETTLE_MS = 400L

        /** takeScreenshot 回调超时（真机 P0-1：正常 300–800ms；超时按 Failed 走 reveal 必达）。 */
        const val CAPTURE_TIMEOUT_MS = 3_500L

        /** 展开态宿主背景模糊半径（24 号 D-18）：16dp，按真机视觉走查可调。 */
        const val BLUR_RADIUS_DP = 16f

        /** 模糊残留 watchdog 延迟：收起/关门后这段时间仍发现 blur flag 就强制清除。 */
        const val BLUR_GUARD_DELAY_MS = 600L

        /** 面板窗口移除失败后的延迟重试。 */
        const val PANEL_REMOVE_RETRY_DELAY_MS = 300L

        /** 面板宿主：把手挂上后等这么久（避开服务刚连上时的启动期主线程）再建。 */
        const val PREPARE_DELAY_MS = 800L

        /** 面板宿主首建后透明画满这么多帧再转藏：首组合 + 尺寸 / 数据回流后的重组都覆盖到。 */
        const val PREPARED_FRAMES = 3

        /** 转藏兜底时长：拿不到绘制回调（如窗口没被画）也按时转藏。 */
        const val PREPARED_MAX_MS = 1_500L
    }
}

/** 图片查看层状态（27 号 Q18）：面板窗口内的全屏遮罩浮层；[index] 为当前查看的附件序号。 */
data class SidebarViewerState(
    val capsuleId: String,
    val items: List<CapsuleMediaItem>,
    val index: Int,
)
