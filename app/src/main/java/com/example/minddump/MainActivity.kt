package com.example.minddump

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.minddump.app.navigation.AppNavHost
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.example.minddump.app.navigation.TRIGGER_SOURCE_APP_SHORTCUT_PANEL
import com.example.minddump.app.navigation.TRIGGER_SOURCE_NOTIFICATION
import com.example.minddump.app.navigation.TRIGGER_SOURCE_TILE
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.di.AppModule
import com.example.minddump.feature.flashnote.ui.FlashCapsulePrototypeOverlayActivity
import com.example.minddump.settings.OverlayPermissionHelper
import com.example.minddump.trigger.service.TriggerNotificationEntry
import java.util.UUID
import kotlinx.coroutines.launch
import com.example.minddump.ui.theme.MindDumpTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppModule.init(applicationContext)
        if (redirectAppShortcutPanelIntent(intent)) return
        updateLockscreenPresentation(intent)
        handleTriggerIntent(intent)
        handleOpenCapsuleDetail(intent)
        enableEdgeToEdge()
        setContent {
            MindDumpTheme {
                AppNavHost(
                    router = AppModule.triggerRouter,
                    settingsStore = AppModule.settingsStore,
                    statusChecker = AppModule.accessibilityStatusChecker,
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onOpenOverlaySettings = {
                        OverlayPermissionHelper.openManageOverlayPermission(this)
                    },
                    onShowFallbackEntry = {
                        TriggerNotificationEntry.show(this)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (redirectAppShortcutPanelIntent(intent)) return
        updateLockscreenPresentation(intent)
        handleTriggerIntent(intent)
        handleOpenCapsuleDetail(intent)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            AppModule.bootRecoveryCoordinator.onAppForeground(this@MainActivity)
        }
    }

    private fun handleTriggerIntent(intent: Intent?) {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return
        val traceId = intent.getStringExtra(EXTRA_TRIGGER_TRACE_ID) ?: UUID.randomUUID().toString()
        AppModule.triggerRouter.routeFromTrigger(source = source, traceId = traceId)
    }

    private fun handleOpenCapsuleDetail(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_OPEN_CAPSULE_DETAIL_ID, -1L) ?: -1L
        if (id < 0L) return
        AppModule.triggerRouter.requestOpenCapsuleDetail(id)
        intent?.removeExtra(EXTRA_OPEN_CAPSULE_DETAIL_ID)
    }

    companion object {
        const val EXTRA_OPEN_CAPSULE_DETAIL_ID = "com.example.minddump.extra.OPEN_CAPSULE_DETAIL_ID"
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
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        } else {
            @Suppress("DEPRECATION")
            window.clearFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun redirectAppShortcutPanelIntent(intent: Intent?): Boolean {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return false
        if (source != TRIGGER_SOURCE_APP_SHORTCUT_PANEL) return false
        startActivity(
            Intent(this, FlashCapsulePrototypeOverlayActivity::class.java).apply {
                putExtra(EXTRA_TRIGGER_SOURCE, source)
                putExtra(
                    EXTRA_TRIGGER_TRACE_ID,
                    intent.getStringExtra(EXTRA_TRIGGER_TRACE_ID) ?: UUID.randomUUID().toString(),
                )
            },
        )
        finish()
        return true
    }
}
