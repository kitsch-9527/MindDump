package com.minddump.app.web

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import com.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.minddump.app.ui.fold.PostureBus
import com.minddump.app.ui.theme.MindDumpTheme
import com.minddump.service.CAPTURE_MODE_KEYBOARD
import com.minddump.service.CAPTURE_MODE_VOICE
import com.minddump.service.EXTRA_CAPTURE_MODE
import com.minddump.service.EXTRA_TRIGGER_TRACE_ID
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import javax.inject.Inject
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

    /** SPA 请求关窗（closeCaptureHost rpc）→ finish；onDestroy 注销。 */
    private val hostCloser: () -> Unit = { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWindow()
        webBridge.hostCloser = hostCloser

        val initialHash = captureHashFromIntent(intent) ?: "#/capture?source=volume_key&host=1"
        handleTriggerIntent(intent)
        startCaptureVoiceIfNeeded(intent)

        setContent {
            MindDumpTheme {
                CaptureHostCard(
                    bridge = webBridge,
                    initialHash = initialHash,
                    onHostExit = { finish() },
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
        startCaptureVoiceIfNeeded(intent)
    }

    override fun onStart() {
        super.onStart()
        // 音量键语音：Activity 可见后才开麦，避免后台麦克风限制；早于 WebView/vditor 就绪。
        pendingVoiceTraceId?.let { traceId ->
            pendingVoiceTraceId = null
            webBridge.startVoiceCaptureForTrigger(traceId)
        }
    }

    override fun onResume() {
        super.onResume()
        // 权限弹窗返回后 SPA 重新拉取 getPermissionStatus
        webBridge.emit("appResume", """{"source":"capture_host"}""")
    }

    override fun onDestroy() {
        if (webBridge.hostCloser === hostCloser) webBridge.hostCloser = null
        // 兜底：点外部/返回键关窗后不得留下幽灵录音（含 latched 场景），已录音频照常落 WAV。
        webBridge.stopVoiceCaptureIfActive()
        // 未走保存而关闭时丢弃未消费的录音产物，避免串挂到下一次无关的 saveCapsule。
        webBridge.discardPendingVoiceArtifact()
        super.onDestroy()
    }

    // ── intent → SPA 路由（与 MainActivity.handleTriggerIntent 同契约 + host=1） ──

    private fun handleTriggerIntent(intent: Intent?) {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return
        val traceId = ensureTriggerTraceId(intent)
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
 * 悬浮卡片容器：全屏透明点击层（点外部关窗）+ 圆角卡片（视觉参数同旧浮层 FlashNoteOverlayContent）。
 * 卡片内先渲染骨架（透明 WebView 加载 SPA 期间可见），SPA 首帧自绘后覆盖。
 */
@Composable
private fun CaptureHostCard(
    bridge: MindDumpWebBridge,
    initialHash: String,
    onHostExit: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val maxCardHeight = (configuration.screenHeightDp * 0.6f).dp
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
                .padding(horizontal = 12.dp, vertical = 48.dp)
                .fillMaxWidth()
                .heightIn(max = maxCardHeight)
                .clip(RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { /* 吃掉卡片内点击，避免冒泡到外部关闭层 */ },
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                BootSkeleton(modifier = Modifier.align(Alignment.Center))
                MindDumpWebView(
                    bridge = bridge,
                    initialHash = initialHash,
                    onHostExit = onHostExit,
                    transparentBackground = true,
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
