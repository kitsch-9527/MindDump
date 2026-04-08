package com.example.minddump

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import com.example.minddump.app.navigation.AppNavHost
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.example.minddump.di.AppModule
import com.example.minddump.settings.OverlayPermissionHelper
import com.example.minddump.trigger.service.TriggerNotificationEntry
import com.example.minddump.trigger.service.VolumeKeyBroadcastForegroundService
import java.util.UUID
import com.example.minddump.ui.theme.MindDumpTheme

class MainActivity : ComponentActivity() {
    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppModule.init(applicationContext)
        updateLockscreenPresentation(intent)
        handleTriggerIntent(intent)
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
                    },
                    onStartVolumeFgService = {
                        VolumeKeyBroadcastForegroundService.start(this)
                    },
                    onStopVolumeFgService = {
                        VolumeKeyBroadcastForegroundService.stop(this)
                    },
                    onOpenBatteryOptimizationSettings = {
                        VolumeKeyBroadcastForegroundService.openBatteryOptimizationSettings(this)
                    },
                    onRequestNotificationPermission = {
                        requestNotificationPermissionIfNeeded()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        updateLockscreenPresentation(intent)
        handleTriggerIntent(intent)
    }

    private fun handleTriggerIntent(intent: Intent?) {
        val source = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE) ?: return
        val traceId = intent.getStringExtra(EXTRA_TRIGGER_TRACE_ID) ?: UUID.randomUUID().toString()
        AppModule.triggerRouter.routeFromTrigger(source = source, traceId = traceId)
    }

    private fun updateLockscreenPresentation(intent: Intent?) {
        val shouldShowOverLockscreen = intent?.hasExtra(EXTRA_TRIGGER_SOURCE) == true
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

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}