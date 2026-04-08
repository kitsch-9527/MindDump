package com.example.minddump.app.navigation

import android.app.Application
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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.minddump.R
import com.example.minddump.di.AppModule
import com.example.minddump.feature.flashnote.ui.FlashCapsulePrototypeDemoScreen
import com.example.minddump.feature.flashnote.ui.FlashNoteListScreen
import com.example.minddump.feature.flashnote.ui.FlashNoteListViewModel
import com.example.minddump.feature.flashnote.ui.FlashNoteListViewModelFactory
import com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity
import com.example.minddump.feature.flashnote.ui.FlashNoteScreen
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModel
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModelFactory
import com.example.minddump.settings.AccessibilityStatusChecker
import com.example.minddump.settings.OverlayPermissionHelper
import com.example.minddump.settings.TriggerSettings
import com.example.minddump.settings.TriggerSettingsStore
import com.example.minddump.settings.ui.TriggerSettingsScreen
import com.example.minddump.trigger.service.VolumeKeyBroadcastForegroundService
import com.example.minddump.trigger.domain.TriggerRouter
import java.util.UUID
import kotlinx.coroutines.launch

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_FLASH_NOTE = "flash_note/{source}/{traceId}"
private const val ROUTE_FLASH_NOTE_LIST = "flash_note_list"
private const val ROUTE_FLASH_NOTE_EDIT = "flash_note_edit/{noteId}"
private const val ROUTE_FLASH_CAPSULE_PROTOTYPE = "flash_capsule_prototype"

@Composable
fun AppNavHost(
    router: TriggerRouter,
    settingsStore: TriggerSettingsStore,
    statusChecker: AccessibilityStatusChecker,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onShowFallbackEntry: () -> Unit,
    onStartVolumeFgService: () -> Unit,
    onStopVolumeFgService: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val lifecycleOwner = context as LifecycleOwner
    val coroutineScope = rememberCoroutineScope()
    val settings by settingsStore.settingsFlow.collectAsState(initial = TriggerSettings())
    val latestIntent by router.latestIntent.collectAsState()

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
        startDestination = ROUTE_FLASH_NOTE_LIST
    ) {
        composable(ROUTE_SETTINGS) {
            var hasOverlayPermission by remember {
                mutableStateOf(OverlayPermissionHelper.canDrawOverlays(context))
            }
            var isAccessibilityEnabled by remember {
                mutableStateOf(
                    statusChecker.isServiceEnabled() && statusChecker.canAccessKeyEvents()
                )
            }
            var isVolumeFgServiceRunning by remember {
                mutableStateOf(VolumeKeyBroadcastForegroundService.isRunning())
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasOverlayPermission = OverlayPermissionHelper.canDrawOverlays(context)
                        isAccessibilityEnabled =
                            statusChecker.isServiceEnabled() && statusChecker.canAccessKeyEvents()
                        isVolumeFgServiceRunning = VolumeKeyBroadcastForegroundService.isRunning()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            TriggerSettingsScreen(
                onBack = { navController.popBackStack() },
                settings = settings,
                isAccessibilityEnabled = isAccessibilityEnabled,
                onTriggerEnableChanged = { enabled ->
                    coroutineScope.launch {
                        settingsStore.setVolumeTriggerEnabled(enabled)
                    }
                },
                onTriggerKeyChanged = { triggerKey ->
                    coroutineScope.launch {
                        settingsStore.setVolumeTriggerKey(triggerKey)
                    }
                },
                onThresholdChanged = { thresholdMs ->
                    coroutineScope.launch {
                        settingsStore.setLongPressThresholdMs(thresholdMs)
                    }
                },
                onVolumeIdleAutosaveMinutesChanged = { minutes ->
                    coroutineScope.launch {
                        settingsStore.setVolumeIdleAutosaveMs(minutes * 60_000L)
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
                },
                isVolumeFgServiceRunning = isVolumeFgServiceRunning,
                onStartVolumeFgService = {
                    onStartVolumeFgService()
                    isVolumeFgServiceRunning = true
                },
                onStopVolumeFgService = {
                    onStopVolumeFgService()
                    isVolumeFgServiceRunning = false
                },
                onOpenBatteryOptimizationSettings = onOpenBatteryOptimizationSettings,
                onRequestNotificationPermission = onRequestNotificationPermission
            )
        }
        composable(ROUTE_FLASH_NOTE_LIST) {
            var hasOverlayPermission by remember {
                mutableStateOf(OverlayPermissionHelper.canDrawOverlays(context))
            }
            var isAccessibilityEnabled by remember {
                mutableStateOf(
                    statusChecker.isServiceEnabled() && statusChecker.canAccessKeyEvents()
                )
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasOverlayPermission = OverlayPermissionHelper.canDrawOverlays(context)
                        isAccessibilityEnabled =
                            statusChecker.isServiceEnabled() && statusChecker.canAccessKeyEvents()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            val listVm: FlashNoteListViewModel = viewModel(
                factory = FlashNoteListViewModelFactory(AppModule.flashNoteRepository)
            )
            val items by listVm.items.collectAsState()
            FlashNoteListScreen(
                items = items,
                isAccessibilityEnabled = isAccessibilityEnabled,
                hasOverlayPermission = hasOverlayPermission,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onOpenOverlaySettings = onOpenOverlaySettings,
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                onOpenNote = { id ->
                    navController.navigate("flash_note_edit/$id")
                },
                onDeleteNote = { id -> listVm.deleteNote(id) },
                onAddNote = {
                    navController.navigate("flash_note/$TRIGGER_SOURCE_HOME_LIST/${UUID.randomUUID()}")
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
            val traceId = entry.arguments?.getString("traceId") ?: UUID.randomUUID().toString()
            FlashNoteEditorRoute(
                source = source,
                traceId = traceId,
                editNoteId = null,
                onCancel = { navController.popBackStack() },
                onSaveSuccess = {
                    Toast.makeText(
                        context,
                        context.getString(R.string.flash_note_saved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                    navController.popBackStack()
                }
            )
        }
        composable(
            route = ROUTE_FLASH_NOTE_EDIT,
            arguments = listOf(navArgument("noteId") { type = NavType.LongType })
        ) { entry ->
            val noteId = entry.arguments?.getLong("noteId") ?: return@composable
            FlashNoteEditorRoute(
                source = "",
                traceId = "edit-$noteId",
                editNoteId = noteId,
                onCancel = { navController.popBackStack() },
                onSaveSuccess = {
                    Toast.makeText(
                        context,
                        context.getString(R.string.flash_note_saved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                    navController.popBackStack()
                }
            )
        }
    }
}

@Composable
private fun FlashNoteEditorRoute(
    source: String,
    traceId: String,
    editNoteId: Long?,
    onCancel: () -> Unit,
    onSaveSuccess: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val key = if (editNoteId != null) "edit-$editNoteId" else "new-$traceId"
    val newNoteDisplaySource =
        if (editNoteId != null) {
            null
        } else if (source == TRIGGER_SOURCE_HOME_LIST) {
            context.getString(R.string.flash_note_source_home)
        } else {
            source
        }
    val vm: FlashNoteViewModel = viewModel(
        key = key,
        factory = FlashNoteViewModelFactory(
            app,
            AppModule.flashNoteRepository,
            editNoteId,
            newNoteDisplaySource
        )
    )
    val draft by vm.draft.collectAsState()
    val isSaving by vm.isSaving.collectAsState()
    val error by vm.errorMessage.collectAsState()

    LaunchedEffect(vm) {
        vm.saveSucceeded.collect {
            onSaveSuccess()
        }
    }

    val titleText = stringResource(
        if (vm.isEditMode) R.string.flash_note_title_edit else R.string.flash_note_title_new
    )
    val primaryLabel = stringResource(
        if (vm.isEditMode) R.string.flash_note_save_update else R.string.flash_note_save
    )

    FlashNoteScreen(
        titleText = titleText,
        draft = draft,
        onDraftChange = vm::onDraftChange,
        primaryButtonLabel = primaryLabel,
        isSaving = isSaving,
        errorMessage = error,
        isOverlay = false,
        onCancel = onCancel,
        onSaveClick = {
            vm.saveForNavSource(source.ifBlank { TRIGGER_SOURCE_NOTIFICATION })
        }
    )
}
