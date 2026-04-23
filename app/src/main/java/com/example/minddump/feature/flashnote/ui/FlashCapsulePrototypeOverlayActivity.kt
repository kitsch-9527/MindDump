package com.example.minddump.feature.flashnote.ui

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.util.Log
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
import com.example.minddump.app.navigation.EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT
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
 * Transparent window (full width) with the panel aligned to the end; taps on the transparent
 * area call [finishWithReason] via Compose (same path as back). [FLAG_NOT_TOUCH_MODAL] remains for
 * platform touch routing where applicable.
 */
class FlashCapsulePrototypeOverlayActivity : ComponentActivity() {

    private val overlayDemoVm: FlashCapsuleOverlayDemoViewModel by viewModels {
        FlashCapsuleOverlayDemoViewModelFactory(
            AppModule.flashCapsuleOverlayFeedRepository,
            AppModule.capsuleRepository,
        )
    }
    private var finishRequested = false
    private var duplicateFinishSkipLogged = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        logEntryEvent(stage = "onCreate.beforeValidate", intent = intent)

        if (!validateOverlayEntry(intent, stage = "onCreate")) {
            logEntryEvent(stage = "onCreate.reject.finish", intent = intent)
            finishWithReason("onCreate_validate_failed")
            return
        }
        logEntryEvent(stage = "onCreate.accept.continue", intent = intent)

        AppModule.init(applicationContext)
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
                                putExtra(MainActivity.EXTRA_OPEN_CAPSULE_DETAIL_PREVIEW, true)
                            },
                        )
                        finishWithReason("open_capsule_in_app")
                    },
                    rootModifier = Modifier
                        .fillMaxHeight()
                        .wrapContentWidth(Alignment.End)
                        .background(Color.Transparent),
                    onNavigateBack = { finishWithReason("onNavigateBack") },
                    onToolbarOpenMainApp = {
                        startActivity(
                            Intent(this@FlashCapsulePrototypeOverlayActivity, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                            },
                        )
                        finishWithReason("toolbar_open_main_app")
                    },
                    onToolbarQuickInput = {
                        startActivity(
                            Intent(this@FlashCapsulePrototypeOverlayActivity, FlashNoteOverlayActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(EXTRA_TRIGGER_SOURCE, TRIGGER_SOURCE_CAPSULE_TOOLBAR)
                                putExtra(EXTRA_TRIGGER_TRACE_ID, UUID.randomUUID().toString())
                                putExtra(EXTRA_CAPSULE_OVERLAY_FALLBACK_HINT, false)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        logEntryEvent(stage = "onNewIntent.beforeValidate", intent = intent)
        if (!validateOverlayEntry(intent, stage = "onNewIntent")) {
            logEntryEvent(stage = "onNewIntent.reject.finish", intent = intent)
            finishWithReason("onNewIntent_validate_failed")
            return
        }
        logEntryEvent(stage = "onNewIntent.accept.continue", intent = intent)
    }

    override fun onStart() {
        super.onStart()
        logEntryEvent(stage = "onStart", intent = intent)
    }

    override fun onResume() {
        super.onResume()
        logEntryEvent(stage = "onResume", intent = intent)
    }

    override fun onPause() {
        logEntryEvent(stage = "onPause", intent = intent)
        super.onPause()
    }

    override fun onStop() {
        logEntryEvent(stage = "onStop", intent = intent)
        super.onStop()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        logEntryEvent(stage = "onUserLeaveHint", intent = intent)
    }

    override fun onDestroy() {
        logEntryEvent(stage = "onDestroy", intent = intent)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        logEntryEvent(stage = "onWindowFocusChanged.hasFocus=$hasFocus", intent = intent)
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        logEntryEvent(stage = "onTopResumedActivityChanged.isTop=$isTopResumedActivity", intent = intent)
    }

    private fun validateOverlayEntry(intent: Intent?, stage: String): Boolean {
        val source = resolveEntrySource(intent)
        val detail = buildIntentDetail(intent = intent, source = source)
        val isActionView = detail.action == Intent.ACTION_VIEW
        val isExpectedUri = detail.isExpectedUri

        if (!isActionView || !isExpectedUri) {
            Log.w(
                TAG,
                "Reject overlay entry stage=$stage reason=${detail.rejectionReason} ${detail.fullLog}",
            )
            return false
        }

        Log.i(
            TAG,
            "Accept overlay entry stage=$stage ${detail.fullLog}",
        )
        return true
    }

    private fun resolveEntrySource(intent: Intent?): String {
        val triggerSource = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE)
        return when {
            triggerSource == TRIGGER_SOURCE_APP_SHORTCUT_PANEL -> ENTRY_SOURCE_SHORTCUT
            intent?.action == Intent.ACTION_VIEW && intent.data != null -> ENTRY_SOURCE_EXTERNAL_URI
            else -> ENTRY_SOURCE_UNKNOWN
        }
    }

    private fun isExpectedOverlayUri(data: android.net.Uri?): Boolean {
        if (data == null) return false
        val hasNoPath = data.path.isNullOrEmpty() || data.path == "/"
        return data.scheme == EXPECTED_SCHEME &&
            data.host == EXPECTED_HOST &&
            hasNoPath
    }

    private fun logEntryEvent(stage: String, intent: Intent?) {
        val source = resolveEntrySource(intent)
        val detail = buildIntentDetail(intent = intent, source = source)
        val activityState =
            "lifecycle=${lifecycle.currentState} isFinishing=$isFinishing " +
                "isChangingConfigurations=$isChangingConfigurations isDestroyed=$isDestroyed"
        Log.i(TAG, "Lifecycle stage=$stage $activityState ${detail.fullLog}")
    }

    private fun finishWithReason(reason: String) {
        if (finishRequested || isFinishing || isDestroyed) {
            if (!duplicateFinishSkipLogged) {
                duplicateFinishSkipLogged = true
                val source = resolveEntrySource(intent)
                val detail = buildIntentDetail(intent = intent, source = source)
                Log.w(
                    TAG,
                    "Skip duplicate finish reason=$reason " +
                        "lifecycle=${lifecycle.currentState} isFinishing=$isFinishing " +
                        "isDestroyed=$isDestroyed taskId=$taskId isTaskRoot=$isTaskRoot " +
                        "windowFocus=${hasWindowFocus()} ${detail.fullLog}",
                )
            }
            return
        }
        finishRequested = true
        val source = resolveEntrySource(intent)
        val detail = buildIntentDetail(intent = intent, source = source)
        val finishState =
            "reason=$reason lifecycle=${lifecycle.currentState} isFinishing=$isFinishing " +
                "isChangingConfigurations=$isChangingConfigurations isDestroyed=$isDestroyed " +
                "taskId=$taskId isTaskRoot=$isTaskRoot windowFocus=${hasWindowFocus()}"
        Log.i(TAG, "Finish overlay $finishState ${detail.fullLog}")
        finish()
    }

    private fun buildIntentDetail(intent: Intent?, source: String): IntentDebugDetail {
        val action = intent?.action
        val data = intent?.data
        val scheme = data?.scheme
        val host = data?.host
        val path = data?.path
        val hasNoPath = path.isNullOrEmpty() || path == "/"
        val isExpectedScheme = scheme == EXPECTED_SCHEME
        val isExpectedHost = host == EXPECTED_HOST
        val isExpectedUri = isExpectedScheme && isExpectedHost && hasNoPath
        val categories = intent?.categories?.joinToString(prefix = "[", postfix = "]") ?: "[]"
        val flagsHex = "0x${(intent?.flags ?: 0).toString(16)}"
        val extrasSummary = bundleToSummary(intent?.extras)
        val taskInfo = "taskId=$taskId isTaskRoot=$isTaskRoot"
        val callerInfo = "referrer=$referrer callingActivity=$callingActivity"
        val rejectionReason = when {
            action != Intent.ACTION_VIEW -> "unexpected-action($action)"
            data == null -> "missing-uri"
            !isExpectedScheme -> "unexpected-scheme($scheme)"
            !isExpectedHost -> "unexpected-host($host)"
            !hasNoPath -> "unexpected-path($path)"
            else -> "none"
        }

        val fullLog =
            "source=$source action=$action data=$data scheme=$scheme host=$host path=$path " +
                "categories=$categories flags=$flagsHex extras=$extrasSummary " +
                "uriMatch={scheme=$isExpectedScheme host=$isExpectedHost path=$hasNoPath all=$isExpectedUri} " +
                "$taskInfo $callerInfo"
        return IntentDebugDetail(
            action = action,
            isExpectedUri = isExpectedUri,
            rejectionReason = rejectionReason,
            fullLog = fullLog,
        )
    }

    private fun bundleToSummary(bundle: Bundle?): String {
        if (bundle == null || bundle.isEmpty) return "{}"
        return buildString {
            append("{")
            bundle.keySet().sorted().forEachIndexed { index, key ->
                if (index > 0) append(", ")
                val value = bundle.get(key)
                append(key)
                append("=")
                append(value)
            }
            append("}")
        }
    }

    private data class IntentDebugDetail(
        val action: String?,
        val isExpectedUri: Boolean,
        val rejectionReason: String,
        val fullLog: String,
    )

    private fun configureFloatingWindowGeometry() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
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

    companion object {
        private const val TAG = "FlashCapsuleOverlay"
        private const val EXPECTED_SCHEME = "minddump"
        private const val EXPECTED_HOST = "flash-capsule-prototype-overlay"
        private const val ENTRY_SOURCE_SHORTCUT = "shortcut"
        private const val ENTRY_SOURCE_EXTERNAL_URI = "external-uri"
        private const val ENTRY_SOURCE_UNKNOWN = "unknown"
    }
}
