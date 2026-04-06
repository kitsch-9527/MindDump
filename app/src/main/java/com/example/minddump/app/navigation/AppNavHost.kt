package com.example.minddump.app.navigation

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.minddump.R
import com.example.minddump.feature.flashnote.ui.FlashCapsulePrototypeDemoScreen
import com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity
import com.example.minddump.feature.flashnote.ui.FlashNoteScreen
import com.example.minddump.settings.AccessibilityStatusChecker
import com.example.minddump.settings.OverlayPermissionHelper
import com.example.minddump.settings.TriggerSettings
import com.example.minddump.settings.TriggerSettingsStore
import com.example.minddump.settings.ui.TriggerSettingsScreen
import com.example.minddump.trigger.domain.TriggerRouter
import com.example.minddump.trigger.service.AccessibilityEventBridge
import java.util.UUID
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_FLASH_NOTE = "flash_note/{source}/{traceId}"
private const val ROUTE_FLASH_CAPSULE_PROTOTYPE = "flash_capsule_prototype"

@Composable
fun AppNavHost(
    router: TriggerRouter,
    settingsStore: TriggerSettingsStore,
    statusChecker: AccessibilityStatusChecker,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onShowFallbackEntry: () -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val lifecycleOwner = context as LifecycleOwner
    val coroutineScope = rememberCoroutineScope()
    val settings by settingsStore.settingsFlow.collectAsState(initial = TriggerSettings())
    val latestIntent by router.latestIntent.collectAsState()

    LaunchedEffect(router, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            AccessibilityEventBridge.events.collectLatest { event ->
                router.routeFromTrigger(TRIGGER_SOURCE_VOLUME_KEY, event.traceId)
            }
        }
    }

    LaunchedEffect(latestIntent?.traceId, lifecycleOwner) {
        val intent = latestIntent ?: return@LaunchedEffect
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            return@LaunchedEffect
        }
        val source = intent.source.name.lowercase()
        navController.navigate("flash_note/$source/${intent.traceId}") {
            launchSingleTop = true
        }
        router.consumeCurrentIntent()
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_SETTINGS
    ) {
        composable(ROUTE_SETTINGS) {
            var hasOverlayPermission by remember {
                mutableStateOf(OverlayPermissionHelper.canDrawOverlays(context))
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasOverlayPermission = OverlayPermissionHelper.canDrawOverlays(context)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            val isAccessibilityEnabled = statusChecker.isServiceEnabled() && statusChecker.canAccessKeyEvents()
            TriggerSettingsScreen(
                settings = settings,
                isAccessibilityEnabled = isAccessibilityEnabled,
                onTriggerEnableChanged = { enabled ->
                    coroutineScope.launch {
                        settingsStore.setVolumeTriggerEnabled(enabled)
                    }
                },
                onThresholdChanged = { thresholdMs ->
                    coroutineScope.launch {
                        settingsStore.setLongPressThresholdMs(thresholdMs)
                    }
                },
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onShowFallbackEntry = onShowFallbackEntry,
                hasOverlayPermission = hasOverlayPermission,
                onOpenOverlaySettings = onOpenOverlaySettings,
                onTestOverlayClick = {
                    val intent = Intent(context, FlashNoteOverlayActivity::class.java).apply {
                        putExtra(
                            EXTRA_TRIGGER_SOURCE,
                            context.getString(R.string.overlay_test_source_label)
                        )
                        putExtra(EXTRA_TRIGGER_TRACE_ID, UUID.randomUUID().toString())
                        putExtra(EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT, false)
                    }
                    context.startActivity(intent)
                },
                onTestOverlayOnDesktopClick = {
                    val appContext = context.applicationContext
                    val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    appContext.startActivity(homeIntent)
                    val overlayIntent = Intent(appContext, FlashNoteOverlayActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(
                            EXTRA_TRIGGER_SOURCE,
                            appContext.getString(R.string.overlay_desktop_test_source_label)
                        )
                        putExtra(EXTRA_TRIGGER_TRACE_ID, UUID.randomUUID().toString())
                        putExtra(EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT, false)
                    }
                    Handler(Looper.getMainLooper()).postDelayed(
                        { appContext.startActivity(overlayIntent) },
                        120L
                    )
                },
                onOpenFlashCapsulePrototype = {
                    navController.navigate(ROUTE_FLASH_CAPSULE_PROTOTYPE)
                }
            )
        }
        composable(ROUTE_FLASH_CAPSULE_PROTOTYPE) {
            FlashCapsulePrototypeDemoScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable(
            route = ROUTE_FLASH_NOTE,
            arguments = listOf(
                navArgument("source") { type = NavType.StringType },
                navArgument("traceId") { type = NavType.StringType }
            )
        ) { entry ->
            val source = entry.arguments?.getString("source") ?: TRIGGER_SOURCE_NOTIFICATION
            FlashNoteScreen(
                sourceLabel = source,
                onCancel = { navController.navigate(ROUTE_SETTINGS) },
                onSave = {
                    Toast.makeText(
                        context,
                        context.getString(R.string.flash_note_saved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                    navController.navigate(ROUTE_SETTINGS) {
                        popUpTo(ROUTE_SETTINGS) { inclusive = true }
                    }
                }
            )
        }
    }
}
