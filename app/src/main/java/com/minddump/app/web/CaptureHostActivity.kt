package com.minddump.app.web

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import com.minddump.app.navigation.EXTRA_TRIGGER_EVENT_UPTIME_MS
import com.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.minddump.app.ui.fold.PostureBus
import com.minddump.app.ui.theme.MindDumpTheme
import com.minddump.app.ui.theme.MindDumpTokens
import com.minddump.core.ui.haptics.HapticEvent
import com.minddump.core.ui.haptics.Haptics
import com.minddump.service.CAPTURE_MODE_KEYBOARD
import com.minddump.service.CAPTURE_MODE_VOICE
import com.minddump.service.EXTRA_CAPTURE_MODE
import com.minddump.service.EXTRA_TRIGGER_TRACE_ID
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * 输入泡宿主（17 号 M02 / 06 号 R1 落地页统一）：translucent 悬浮 Activity 承载同一 SPA `#/capture`。
 *
 * 视觉复刻退役的原生浮层（FlashNoteOverlayActivity.configureWindow / FlashNoteOverlayContent）：
 * - 全出血透明窗（无 dim、无动画），全屏透明点击层点外部即关窗；
 * - 圆角 20dp / 投影 8dp / 距屏边 h12dp·v48dp / 高 ≤ 60% 屏高的悬浮卡片；
 * - `Theme.MindDump.Overlay`（translucent + transparent bg，manifest 静态声明）；
 * - `showWhenLocked` + `turnScreenOn`：音量键锁屏可显。
 *
 * 语音先于 UI：onStart 即开麦（[MindDumpWebBridge.startVoiceCaptureForTrigger]），
 * WebView/SPA 就绪前的话音由引擎缓冲，partial/final 就绪后流入编辑器。
 *
 * 多宿主：本 Activity 与 MainActivity 并存时各自注册 WebChannel（rpc/事件按通道隔离，
 * 见 MindDumpWebBridge）；保存/返回经 `closeCaptureHost` rpc → [hostCloser] → finish。
 */
@AndroidEntryPoint
class CaptureHostActivity : ComponentActivity() {
    @Inject lateinit var webBridge: MindDumpWebBridge

    /** 冷启动时 Activity 尚未 onStart，语音开录推迟到可见后再执行。 */
    private var pendingVoiceTraceId: String? = null

    /** 关窗原因信号：hostCloser / 点外部写入 → 卡片播退场动效，尾帧 finish（T1.2/T1.4）。 */
    private val exitReason = MutableStateFlow<String?>(null)

    /** SPA 请求关窗（closeCaptureHost rpc）：saved=保存成功（宿主触发 SAVE_SUCCESS 触感）。 */
    private val hostCloser: (String) -> Unit = { reason -> exitReason.value = reason }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWindow()
        webBridge.hostCloser = hostCloser

        val initialHash = captureHashFromIntent(intent) ?: "#/capture?source=volume_key&host=1"
        val initialVoiceMode = intent?.getStringExtra(EXTRA_CAPTURE_MODE) == CAPTURE_MODE_VOICE
        handleTriggerIntent(intent)
        CaptureHostPerf.mark("host_on_create")
        startCaptureVoiceIfNeeded(intent)

        setContent {
            MindDumpTheme {
                CaptureHostCard(
                    bridge = webBridge,
                    initialHash = initialHash,
                    voiceMode = initialVoiceMode,
                    exitReason = exitReason,
                    onHostExit = { exitReason.value = CaptureCloseReason.CANCEL },
                    onExitFinished = { finish() },
                )
            }
        }
        // PostureBus 喂入（STARTED collect / STOPPED 移除，见 PostureBus.attach）
        lifecycle.addObserver(PostureBus.attach(this, source = "capture_host"))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 重触发（singleTop + 独立任务）：Capture 页按路由边沿（traceId 变化）自动重置会话
        handleTriggerIntent(intent)
        CaptureHostPerf.mark("host_on_new_intent")
        startCaptureVoiceIfNeeded(intent)
    }

    override fun onStart() {
        super.onStart()
        // 音量键语音：Activity 可见后才开麦，避免后台麦克风限制；早于 WebView/vditor 就绪。
        pendingVoiceTraceId?.let { traceId ->
            pendingVoiceTraceId = null
            CaptureHostPerf.mark("host_on_start_mic")
            webBridge.startVoiceCaptureForTrigger(traceId)
        }
    }

    override fun onResume() {
        super.onResume()
        // 权限弹窗返回后 SPA 重新拉取 getPermissionStatus
        webBridge.emit("appResume", """{"source":"capture_host"}""")
    }

    override fun onStop() {
        super.onStop()
        // 后台化兜底停录（stop→finish→voiceFinal，已录音频照常落 WAV）。锁屏 showWhenLocked
        // 场景不触发 onStop，按住说话不受影响；与 onDestroy 的幽灵录音兜底双保险。
        webBridge.stopVoiceCaptureIfActive()
    }

    override fun onDestroy() {
        if (webBridge.hostCloser === hostCloser) webBridge.hostCloser = null
        // 兜底：点外部/返回键关窗后不得留下幽灵录音（含 latched 场景），已录音频照常落 WAV。
        webBridge.stopVoiceCaptureIfActive()
        // 未走保存而关闭时丢弃未消费的录音产物，避免串挂到下一次无关的 saveCapsule。
        webBridge.discardPendingVoiceArtifact()
        CaptureHostPerf.end()
        super.onDestroy()
    }

    // ── intent → SPA 路由（与 MainActivity.handleTriggerIntent 同契约 + host=1） ──

    private fun handleTriggerIntent(intent: Intent?) {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return
        val traceId = ensureTriggerTraceId(intent)
        // 端到端打点零点（重触发时以新零点覆盖）
        CaptureHostPerf.begin(traceId, intent.getLongExtra(EXTRA_TRIGGER_EVENT_UPTIME_MS, 0L))
        val mode = intent.getStringExtra(EXTRA_CAPTURE_MODE) ?: CAPTURE_MODE_KEYBOARD
        // 冷启动（onCreate，尚未 STARTED）不广播 trigger：initialHash 已携带全部参数，
        // SPA 直接挂载到 #/capture。此刻宿主 WebView 通道尚未注册，而前台通道是宿主
        // 底下的 Activity（如 MainActivity）——广播会让主应用 SPA 也导航到 #/capture
        // （一次触发出现两个录入面），其 Capture 还会抢跑 startVoiceCapture，
        // 以 traceId=null 占住会话、破坏 KeyUp 停录契约。
        // 重触发（onNewIntent，宿主已 STARTED）：宿主通道即前台通道，事件只进宿主 SPA。
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        webBridge.emit(
            "trigger",
            JSONObject()
                .put("source", source)
                .put("traceId", traceId)
                .put("mode", mode)
                .put("host", true)
                .toString(),
        )
    }

    /** 冷启动直接落 Capture（initialHash），避免先渲染 Home 再跳转的闪屏。 */
    private fun captureHashFromIntent(intent: Intent?): String? {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return null
        val traceId = ensureTriggerTraceId(intent)
        val mode = intent.getStringExtra(EXTRA_CAPTURE_MODE) ?: CAPTURE_MODE_KEYBOARD
        return "#/capture?source=${Uri.encode(source)}&traceId=${Uri.encode(traceId)}" +
            "&mode=${Uri.encode(mode)}&host=1"
    }

    private fun ensureTriggerTraceId(intent: Intent?): String {
        val existing = intent?.getStringExtra(EXTRA_TRIGGER_TRACE_ID)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        intent?.putExtra(EXTRA_TRIGGER_TRACE_ID, generated)
        return generated
    }

    /** 音量键语音模式：录音在 Activity 可见时立即启动，SPA 就绪后只负责渲染/插入文本。 */
    private fun startCaptureVoiceIfNeeded(intent: Intent?) {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return
        val mode = intent.getStringExtra(EXTRA_CAPTURE_MODE) ?: return
        if (source != TRIGGER_SOURCE_VOLUME_KEY || mode != CAPTURE_MODE_VOICE) return
        val traceId = ensureTriggerTraceId(intent)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            webBridge.startVoiceCaptureForTrigger(traceId)
        } else {
            pendingVoiceTraceId = traceId
        }
    }

    // ── 窗口：复刻旧浮层 configureWindow（FlashNoteOverlayActivity.kt:249-274） ──

    private fun configureWindow() {
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.setWindowAnimations(0)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        // 刘海屏：允许渲染进刘海区，几何由 WindowInsets.statusBars 兜住卡片留白（08 号 §4.1）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val nightMode = (resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !nightMode
            isAppearanceLightNavigationBars = !nightMode
        }
    }
}

/**
 * 悬浮卡片容器（08 号 T1.3–T1.5）：全屏透明点击层（点外部关窗）+ 自适应圆角卡片。
 *
 * 几何由 [CaptureCardGeometry] 纯函数给出（宽屏限宽 640 / 竖屏高 ≤62% 横屏 ≤80% /
 * insets+12dp 留白 / HOVER·横展铰链对齐）；Surface 透明化——卡片底色由 SPA 自绘
 * （rgba(--md-panel-tint-rgb, 0.94) 磨砂），原生只负责 26dp 圆角 + 14dp 投影。
 * 入场 scale .92→1 + fade（spring 0.8/MediumLow）；退场 140ms cubic(0.4,0,0.2,1)，
 * 尾帧 [onExitFinished]（finish），退场前按 reason 触发保存成功触感。
 */
@Composable
private fun CaptureHostCard(
    bridge: MindDumpWebBridge,
    initialHash: String,
    voiceMode: Boolean,
    exitReason: StateFlow<String?>,
    onHostExit: () -> Unit,
    onExitFinished: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val fold by PostureBus.state.collectAsState()
    val topInsetDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().value
    val bottomInsetDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value

    val geo = remember(
        configuration.screenWidthDp, configuration.screenHeightDp, fold,
        topInsetDp, bottomInsetDp, density,
    ) {
        CaptureCardGeometry.resolve(
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
            posture = fold.posture.name,
            hingeTopPx = fold.hingeBoundsPx?.top,
            density = density.density,
            topInsetDp = topInsetDp,
            bottomInsetDp = bottomInsetDp,
        )
    }
    val cardShape = RoundedCornerShape(MindDumpTokens.RBubble)

    // 入场：alpha 快速到位（140ms tween），scale 保留 spring 手感；两者分离——
    // 否则慢 spring 把骨架/HUD 文字的可见时间拖到 ~400ms，体感「先边框后内容」。
    val progress = remember { Animatable(0f) }
    val enterAlpha = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }

    // 宿主通道 + SPA 接管信号：webReady 握手到达后原生 HUD 淡出让位 SPA。
    var hostChannel by remember { mutableStateOf<MindDumpWebBridge.WebChannel?>(null) }
    val spaReady by produceState(false, hostChannel) {
        val channel = hostChannel ?: return@produceState
        channel.ready.collect { value = it }
    }
    LaunchedEffect(Unit) {
        launch { enterAlpha.animateTo(1f, tween(durationMillis = 140, easing = LinearEasing)) }
        progress.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(exitReason) {
        exitReason.collect { reason ->
            if (reason == null || leaving) return@collect
            leaving = true
            if (reason == CaptureCloseReason.SAVED) {
                Haptics(context).perform(HapticEvent.SAVE_SUCCESS)
            }
            launch { enterAlpha.animateTo(0f, tween(durationMillis = 140, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))) }
            progress.animateTo(0f, tween(durationMillis = 140, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)))
            onExitFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onHostExit() },
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = with(density) { geo.topPaddingPx.toDp() },
                    bottom = with(density) { geo.bottomPaddingPx.toDp() },
                )
                .width(with(density) { geo.widthPx.toDp() })
                .heightIn(max = with(density) { geo.maxHeightPx.toDp() })
                .graphicsLayer {
                    scaleX = progress.value.coerceIn(0.92f, 1f)
                    scaleY = scaleX
                    alpha = enterAlpha.value // 140ms 快速到位；内容（HUD/骨架）不再等慢 spring
                    transformOrigin = TransformOrigin(0.5f, 0f) // 自顶部中心长出，贴近 ColorOS 录入卡手感
                }
                .shadow(elevation = 14.dp, shape = cardShape)
                .clip(cardShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { /* 吃掉卡片内点击，避免冒泡到外部关闭层 */ },
            shape = cardShape,
            color = Color.Transparent, // 卡片 tint 由 SPA 自绘（08 号 T1.5）
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (voiceMode) {
                    // 语音先于 UI：原生录音态占位（电平/计时实时），SPA 首帧接管后自动淡出。
                    VoiceBootHud(
                        bridge = bridge,
                        spaReady = spaReady,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    BootSkeleton(modifier = Modifier.align(Alignment.Center))
                }
                MindDumpWebView(
                    bridge = bridge,
                    initialHash = initialHash,
                    onHostExit = onHostExit,
                    transparentBackground = true,
                    onChannelCreated = { hostChannel = it },
                )
            }
        }
    }
}

/** SPA 启动期骨架：呼吸点 + 「正在准备…」；WebView 透明背景下可见，首帧后被 SPA 覆盖。 */
@Composable
private fun BootSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "boot_skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "boot_pulse",
    )
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .alpha(alpha)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "正在准备…",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 原生录音态先行（语音先于 UI）：麦克风在 onStart 即开录，SPA 首帧要等 WebView +
 * bundle 启动；此 HUD 在 Compose 首帧即呈现「正在聆听」+ 实时电平 + 计时，取代裸骨架。
 * 收敛条件：SPA webReady 握手（接管画面）或录音结束（早松手/出错）。数据源为桥直通的
 * 拾音线程 StateFlow，不依赖任何通道握手。
 */
@Composable
private fun VoiceBootHud(
    bridge: MindDumpWebBridge,
    spaReady: Boolean,
    modifier: Modifier = Modifier,
) {
    val recording by bridge.voiceHudRecording.collectAsState()
    val level by bridge.voiceHudLevel.collectAsState()
    AnimatedVisibility(
        visible = recording && !spaReady,
        // 快速入场动画（用户可感知的"马上出现"）：120ms 淡入 + 180ms 轻微上滑，
        // 全程 <200ms，不让位给任何加载等待
        enter = fadeIn(tween(durationMillis = 120)) +
            slideInVertically(tween(durationMillis = 180)) { it / 6 },
        exit = fadeOut(animationSpec = tween(durationMillis = 150)),
        modifier = modifier,
    ) {
        var elapsedSec by remember { mutableStateOf(0) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(1000)
                elapsedSec += 1
            }
        }
        val pulse = rememberInfiniteTransition(label = "voice_boot_hud")
        val ringAlpha by pulse.animateFloat(
            initialValue = 0.9f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "voice_boot_ring",
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
        ) {
            // 电平呼吸环：拾音电平驱动缩放，纯 graphicsLayer（无重组级联）
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .graphicsLayer {
                        val scale = 1f + level.coerceIn(0f, 1f) * 0.35f
                        scaleX = scale
                        scaleY = scale
                        alpha = ringAlpha
                    }
                    .background(Color(0x22E5484D), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(Color(0xFFE5484D), CircleShape),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (elapsedSec > 0) "正在聆听 · ${elapsedSec}s" else "正在聆听…",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(level.coerceIn(0.05f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
