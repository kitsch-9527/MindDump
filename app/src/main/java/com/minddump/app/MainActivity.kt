package com.minddump.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.minddump.service.CAPTURE_MODE_KEYBOARD
import com.minddump.service.EXTRA_CAPTURE_MODE
import com.minddump.service.EXTRA_OPEN_CAPSULE_DETAIL_ID
import com.minddump.service.EXTRA_OPEN_ROUTE
import com.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.minddump.app.navigation.TRIGGER_SOURCE_NOTIFICATION
import com.minddump.app.navigation.TRIGGER_SOURCE_TILE
import com.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.minddump.app.ui.theme.MindDumpTheme
import com.minddump.app.web.MindDumpWebBridge
import com.minddump.app.web.MindDumpWebView
import com.minddump.service.a11y.recovery.BootRecoveryCoordinator
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import org.json.JSONObject
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var webBridge: MindDumpWebBridge
    @Inject lateinit var bootRecoveryCoordinator: BootRecoveryCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialOpenCapsuleDetail = consumeOpenCapsuleDetailArgs(intent)
        val initialOpenRoute = consumeOpenRoute(intent)
        updateLockscreenPresentation(intent)
        val initialCaptureHash = captureHashFromIntent(intent)
        handleTriggerIntent(intent)

        val initialHash = initialOpenRoute
            ?: initialCaptureHash
            ?: initialOpenCapsuleDetail?.let { "#/editor/${it.id}" }
            ?: "#/home"

        setContent {
            MindDumpTheme {
                MindDumpWebView(
                    bridge = webBridge,
                    initialHash = initialHash,
                )
            }
        }

        // PostureBus 喂入（16 号 §2：MainActivity 是 SPA 姿态源）
        lifecycle.addObserver(
            com.minddump.app.ui.fold.PostureBus.attach(this, source = "main")
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateLockscreenPresentation(intent)
        handleTriggerIntent(intent)
        handleOpenCapsuleDetail(intent)
        handleOpenRoute(intent)
    }

    override fun onResume() {
        super.onResume()
        // 权限设置/运行时弹窗返回后，SPA 依赖此事件重新拉取 getPermissionStatus。
        webBridge.emit("appResume", """{"source":"main"}""")
        lifecycleScope.launch {
            bootRecoveryCoordinator.onAppForeground(this@MainActivity)
        }
    }

    private fun handleTriggerIntent(intent: Intent?) {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return
        val traceId = ensureTriggerTraceId(intent)
        val mode = intent.getStringExtra(EXTRA_CAPTURE_MODE) ?: CAPTURE_MODE_KEYBOARD
        // R-08：握手前 Native 缓存、握手后重放（Bridge v2）
        webBridge.emit(
            "trigger",
            """{"source":${JSONObject.quote(source)},"traceId":${JSONObject.quote(traceId)},"mode":${JSONObject.quote(mode)}}""",
        )
    }

    /** 冷启动直接落 Capture，避免先渲染 Home 再跳转的闪屏。 */
    private fun captureHashFromIntent(intent: Intent?): String? {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return null
        val traceId = ensureTriggerTraceId(intent)
        val mode = intent.getStringExtra(EXTRA_CAPTURE_MODE) ?: CAPTURE_MODE_KEYBOARD
        return "#/capture?source=${Uri.encode(source)}&traceId=${Uri.encode(traceId)}&mode=${Uri.encode(mode)}"
    }

    private fun ensureTriggerTraceId(intent: Intent?): String {
        val existing = intent?.getStringExtra(EXTRA_TRIGGER_TRACE_ID)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        intent?.putExtra(EXTRA_TRIGGER_TRACE_ID, generated)
        return generated
    }

    private fun handleOpenCapsuleDetail(intent: Intent?) {
        val args = consumeOpenCapsuleDetailArgs(intent) ?: return
        webBridge.emit(
            "dataChanged",
            """{"reason":"openDetail","capsuleIds":["${args.id}"]}""",
        )
    }

    private fun handleOpenRoute(intent: Intent?) {
        val route = consumeOpenRoute(intent) ?: return
        webBridge.emit("openRoute", """{"hash":${JSONObject.quote(route)}}""")
    }

    private fun consumeOpenRoute(intent: Intent?): String? {
        val route = intent?.getStringExtra(EXTRA_OPEN_ROUTE)?.trim().orEmpty()
        if (route.isEmpty()) return null
        intent?.removeExtra(EXTRA_OPEN_ROUTE)
        return route
    }

    private fun consumeOpenCapsuleDetailArgs(intent: Intent?): OpenCapsuleDetailArgs? {
        val id = intent?.getStringExtra(EXTRA_OPEN_CAPSULE_DETAIL_ID)?.trim().orEmpty()
        if (id.isEmpty()) return null
        intent?.removeExtra(EXTRA_OPEN_CAPSULE_DETAIL_ID)
        return OpenCapsuleDetailArgs(id = id)
    }

    private fun updateLockscreenPresentation(intent: Intent?) {
        val triggerSource = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE)
        val shouldShowOverLockscreen = triggerSource == TRIGGER_SOURCE_VOLUME_KEY ||
            triggerSource == TRIGGER_SOURCE_TILE ||
            triggerSource == TRIGGER_SOURCE_NOTIFICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(shouldShowOverLockscreen)
            setTurnScreenOn(shouldShowOverLockscreen)
            return
        }
        if (shouldShowOverLockscreen) {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        } else {
            @Suppress("DEPRECATION")
            window.clearFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    private data class OpenCapsuleDetailArgs(val id: String)
}
