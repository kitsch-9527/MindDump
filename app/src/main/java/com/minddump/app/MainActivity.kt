package com.minddump.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.minddump.app.navigation.TRIGGER_SOURCE_NOTIFICATION
import com.minddump.app.navigation.TRIGGER_SOURCE_TILE
import com.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.minddump.app.ui.theme.MindDumpTheme
import com.minddump.app.web.MindDumpWebBridge
import com.minddump.app.web.MindDumpWebView
import com.minddump.core.trigger.domain.TriggerRouter
import com.minddump.service.a11y.recovery.BootRecoveryCoordinator
import dagger.hilt.android.AndroidEntryPoint
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var webBridge: MindDumpWebBridge
    @Inject lateinit var triggerRouter: TriggerRouter
    @Inject lateinit var bootRecoveryCoordinator: BootRecoveryCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialOpenCapsuleDetail = consumeOpenCapsuleDetailArgs(intent)
        updateLockscreenPresentation(intent)
        handleTriggerIntent(intent)

        val initialHash = initialOpenCapsuleDetail?.let { "#/editor/${it.id}" } ?: "#/home"

        setContent {
            MindDumpTheme {
                MindDumpWebView(
                    bridge = webBridge,
                    initialHash = initialHash,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        updateLockscreenPresentation(intent)
        handleTriggerIntent(intent)
        handleOpenCapsuleDetail(intent)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            bootRecoveryCoordinator.onAppForeground(this@MainActivity)
        }
    }

    private fun handleTriggerIntent(intent: Intent?) {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return
        val traceId = intent.getStringExtra(EXTRA_TRIGGER_TRACE_ID) ?: UUID.randomUUID().toString()
        webBridge.emit("trigger", """{"source":"$source","traceId":"$traceId"}""")
        triggerRouter.routeFromTrigger(source = source, traceId = traceId)
    }

    private fun handleOpenCapsuleDetail(intent: Intent?) {
        val args = consumeOpenCapsuleDetailArgs(intent) ?: return
        webBridge.emit("dataChanged", """{"reason":"openDetail"}""")
        triggerRouter.requestOpenCapsuleDetail(args.id)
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

    companion object {
        const val EXTRA_OPEN_CAPSULE_DETAIL_ID = "com.minddump.app.extra.OPEN_CAPSULE_DETAIL_ID"
        const val EXTRA_OPEN_CAPSULE_DETAIL_PREVIEW =
            "com.minddump.app.extra.OPEN_CAPSULE_DETAIL_PREVIEW"
    }

    private data class OpenCapsuleDetailArgs(val id: String)
}
