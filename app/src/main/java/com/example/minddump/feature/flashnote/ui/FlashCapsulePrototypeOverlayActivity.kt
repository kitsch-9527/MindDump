package com.example.minddump.feature.flashnote.ui

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import com.example.minddump.MainActivity
import com.example.minddump.app.navigation.EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_TRIGGER_TRACE_ID
import com.example.minddump.app.navigation.EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS
import com.example.minddump.app.navigation.EXTRA_VOLUME_HOLD_SESSION_ID
import com.example.minddump.app.navigation.EXTRA_VOLUME_HOLD_VOICE
import com.example.minddump.app.navigation.TRIGGER_SOURCE_APP_SHORTCUT_PANEL
import com.example.minddump.app.navigation.TRIGGER_SOURCE_CAPSULE_TOOLBAR
import com.example.minddump.di.AppModule
import com.example.minddump.ui.theme.MindDumpTheme
import java.util.UUID

/**
 * Transparent, right-edge window so the demo panel floats over the previous screen without a
 * full-screen scrim; touches outside the narrow window fall through to the app below.
 */
class FlashCapsulePrototypeOverlayActivity : ComponentActivity() {

    private val overlayDemoVm: FlashCapsuleOverlayDemoViewModel by viewModels {
        FlashCapsuleOverlayDemoViewModelFactory(
            AppModule.flashCapsuleOverlayFeedRepository,
            AppModule.capsuleRepository,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppModule.init(applicationContext)
        if (shouldRedirectLegacyShortcutLaunch(intent)) {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_APP_SHORTCUT_PANEL)
                },
            )
            finish()
            return
        }
        enableEdgeToEdge()
        configureFloatingWindowGeometry()
        applySystemBarStyleForUiMode()

        setContent {
            MindDumpTheme {
                val items by overlayDemoVm.overlayItems.collectAsState()
                FlashCapsulePrototypeDemoScreen(
                    items = items,
                    onTodoItemDoneChange = overlayDemoVm::setTodoItemDone,
                    onCapsuleOpenInApp = { capsuleId ->
                        startActivity(
                            Intent(this@FlashCapsulePrototypeOverlayActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra(MainActivity.EXTRA_OPEN_CAPSULE_DETAIL_ID, capsuleId)
                            },
                        )
                        finish()
                    },
                    rootModifier = Modifier
                        .fillMaxHeight()
                        .wrapContentWidth(Alignment.End)
                        .background(Color.Transparent),
                    onNavigateBack = { finish() },
                    onToolbarOpenMainApp = {
                        startActivity(
                            Intent(this@FlashCapsulePrototypeOverlayActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            },
                        )
                        finish()
                    },
                    onToolbarQuickInput = {
                        startActivity(
                            Intent(this, FlashNoteOverlayActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_CAPSULE_TOOLBAR)
                                putExtra(EXTRA_TRIGGER_TRACE_ID, UUID.randomUUID().toString())
                                putExtra(EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT, false)
                                putExtra(EXTRA_VOLUME_HOLD_VOICE, false)
                                putExtra(EXTRA_VOLUME_HOLD_SESSION_ID, -1L)
                                putExtra(EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS, 0L)
                            },
                        )
                    },
                )
            }
        }
    }

    private fun configureFloatingWindowGeometry() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        window.setLayout(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        )
        window.attributes = window.attributes.apply {
            gravity = Gravity.TOP or Gravity.END
        }
    }

    private fun applySystemBarStyleForUiMode() {
        val nightMode =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !nightMode
            isAppearanceLightNavigationBars = !nightMode
        }
    }

    private fun shouldRedirectLegacyShortcutLaunch(sourceIntent: Intent?): Boolean {
        // Old launcher shortcut versions opened this transparent activity directly from desktop,
        // which can look like "stuck on icon". Route through MainActivity instead.
        return sourceIntent?.action == Intent.ACTION_VIEW
    }
}
