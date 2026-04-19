package com.example.minddump.app.navigation

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.minddump.R
import com.example.minddump.a11y.recovery.model.BootRecoveryState
import com.example.minddump.a11y.recovery.model.RecoveryState
import com.example.minddump.core.ui.findActivityOrNull
import com.example.minddump.di.AppModule
import com.example.minddump.feature.capsule.ui.CapsuleTrashScreen
import com.example.minddump.feature.capsule.ui.CapsuleTrashViewModel
import com.example.minddump.feature.capsule.ui.CapsuleTrashViewModelFactory
import com.example.minddump.feature.flashnote.ui.FlashCapsulePrototypeOverlayActivity
import com.example.minddump.feature.flashnote.ui.FlashNoteListScreen
import com.example.minddump.feature.flashnote.ui.FlashNoteListViewModel
import com.example.minddump.feature.flashnote.ui.FlashNoteListViewModelFactory
import com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity
import com.example.minddump.feature.flashnote.ui.FlashNoteScreen
import com.example.minddump.feature.flashnote.domain.QuickCaptureBackend
import com.example.minddump.feature.flashnote.ui.CapsuleQuickInputUi
import com.example.minddump.feature.flashnote.ui.FlashNoteMarkdownSurfaceMode
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModel
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModelFactory
import com.example.minddump.settings.AccessibilityStatusChecker
import com.example.minddump.settings.AutostartPermissionHelper
import com.example.minddump.settings.AutostartPermissionStatus
import com.example.minddump.settings.speech.SherpaOnnxModelInstaller
import com.example.minddump.settings.OverlayPermissionHelper
import com.example.minddump.settings.TriggerSettings
import com.example.minddump.settings.TriggerSettingsStore
import com.example.minddump.settings.ui.SpeechRecognitionTestScreen
import com.example.minddump.settings.ui.TriggerSettingsScreen
import com.example.minddump.trigger.domain.TriggerRouter
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.launch

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_SPEECH_RECOGNITION_TEST = "speech_recognition_test"
private const val ROUTE_FLASH_NOTE = "flash_note/{source}/{traceId}"
private const val ROUTE_FLASH_NOTE_LIST = "flash_note_list"
private const val ROUTE_FLASH_NOTE_EDIT = "flash_note_edit/{noteId}?markdownSurface={markdownSurface}"
private const val ROUTE_CAPSULE_TRASH = "capsule_trash"

private const val THIRTY_DAYS_MS: Long = 30L * 24 * 60 * 60 * 1000
private const val ONE_DAY_MS: Long = 24L * 60 * 60 * 1000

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
    val pendingCapsuleDetailId by router.pendingCapsuleDetailId.collectAsState()
    val bootRecoveryState by AppModule.bootRecoveryStateStore.stateFlow.collectAsState(
        initial = BootRecoveryState()
    )
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    var showRecoveryPrompt by remember { mutableStateOf(false) }

    LaunchedEffect(latestIntent?.traceId, lifecycleOwner) {
        val intent = latestIntent ?: return@LaunchedEffect
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            return@LaunchedEffect
        }
        val source = intent.source.name.lowercase()
        if (source == TRIGGER_SOURCE_APP_SHORTCUT_PANEL) {
            context.startActivity(Intent(context, FlashCapsulePrototypeOverlayActivity::class.java))
        } else {
            navController.navigate("flash_note/$source/${intent.traceId}") {
                launchSingleTop = true
            }
        }
        router.consumeCurrentIntent()
    }

    LaunchedEffect(pendingCapsuleDetailId, lifecycleOwner) {
        val id = pendingCapsuleDetailId ?: return@LaunchedEffect
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            return@LaunchedEffect
        }
        navController.navigate("flash_note_edit/$id") { launchSingleTop = true }
        router.consumePendingCapsuleDetail()
    }

    val canShowRecoveryPromptOnCurrentRoute =
        currentRoute == ROUTE_SETTINGS || currentRoute == ROUTE_FLASH_NOTE_LIST
    val shouldShowRecoveryPrompt =
        canShowRecoveryPromptOnCurrentRoute &&
            bootRecoveryState.pendingInAppPrompt &&
            bootRecoveryState.lastRecoveryState != RecoveryState.HEALTHY &&
            (System.currentTimeMillis() - bootRecoveryState.lastPromptAt >= ONE_DAY_MS)
    LaunchedEffect(shouldShowRecoveryPrompt) {
        if (!shouldShowRecoveryPrompt) return@LaunchedEffect
        AppModule.bootRecoveryStateStore.markPromptShown(System.currentTimeMillis())
        showRecoveryPrompt = true
    }

    if (showRecoveryPrompt && canShowRecoveryPromptOnCurrentRoute) {
        AlertDialog(
            onDismissRequest = {
                showRecoveryPrompt = false
                coroutineScope.launch {
                    AppModule.bootRecoveryCoordinator.dismissCurrentRecoveryPrompt()
                }
            },
            title = { Text(text = stringResource(R.string.boot_recovery_prompt_title)) },
            text = {
                Text(
                    text = bootRecoveryPromptMessage(
                        state = bootRecoveryState.lastRecoveryState,
                        context = context,
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRecoveryPrompt = false
                        openBootRecoveryAction(
                            state = bootRecoveryState.lastRecoveryState,
                            context = context,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                        )
                        coroutineScope.launch {
                            AppModule.bootRecoveryCoordinator.dismissCurrentRecoveryPrompt()
                        }
                    }
                ) {
                    Text(text = stringResource(R.string.boot_recovery_prompt_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRecoveryPrompt = false
                        coroutineScope.launch {
                            AppModule.bootRecoveryCoordinator.dismissCurrentRecoveryPrompt()
                        }
                    }
                ) {
                    Text(text = stringResource(R.string.boot_recovery_prompt_dismiss))
                }
            }
        )
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_FLASH_NOTE_LIST
    ) {
        composable(ROUTE_SETTINGS) {
            val overlayTestSourceLabel = stringResource(R.string.overlay_test_source_label)
            val overlayDesktopTestSourceLabel = stringResource(R.string.overlay_desktop_test_source_label)
            var hasOverlayPermission by remember {
                mutableStateOf(OverlayPermissionHelper.canDrawOverlays(context))
            }
            var isAccessibilityEnabled by remember {
                mutableStateOf(
                    statusChecker.isServiceEnabled() && statusChecker.canAccessKeyEvents()
                )
            }
            var autostartCheckResult by remember {
                mutableStateOf(AutostartPermissionHelper.check(context))
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasOverlayPermission = OverlayPermissionHelper.canDrawOverlays(context)
                        isAccessibilityEnabled =
                            statusChecker.isServiceEnabled() && statusChecker.canAccessKeyEvents()
                        autostartCheckResult = AutostartPermissionHelper.check(context)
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
                onVolumeHoldAutorecordArmChanged = { armMs ->
                    coroutineScope.launch {
                        settingsStore.setVolumeHoldAutorecordArmMs(armMs)
                    }
                },
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onShowFallbackEntry = onShowFallbackEntry,
                bootRecoveryState = bootRecoveryState,
                bootRecoveryLastCheckLabel = formatBootRecoveryLastCheckLabel(
                    context = context,
                    lastCheckAt = bootRecoveryState.lastBootCheckAt,
                ),
                onOpenBootRecoveryAction = {
                    openBootRecoveryAction(
                        state = bootRecoveryState.lastRecoveryState,
                        context = context,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    )
                },
                hasOverlayPermission = hasOverlayPermission,
                onOpenOverlaySettings = onOpenOverlaySettings,
                onTestOverlayClick = {
                    val intent = Intent(context, FlashNoteOverlayActivity::class.java).apply {
                        putExtra(
                            EXTRA_TRIGGER_SOURCE,
                            overlayTestSourceLabel,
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
                            overlayDesktopTestSourceLabel,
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
                    context.startActivity(Intent(context, FlashCapsulePrototypeOverlayActivity::class.java))
                },
                onOpenSpeechRecognitionTest = {
                    navController.navigate(ROUTE_SPEECH_RECOGNITION_TEST)
                },
                autostartPermissionStatus = autostartCheckResult.status,
                canOpenAutostartSettings = autostartCheckResult.canOpenAutostartSettings,
                onOpenAutostartSettings = {
                    AutostartPermissionHelper.openAutostartSettings(context)
                },
            )
        }
        composable(ROUTE_SPEECH_RECOGNITION_TEST) {
            SpeechRecognitionTestScreen(
                onBack = { navController.popBackStack() },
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
            var autostartCheckResult by remember {
                mutableStateOf(AutostartPermissionHelper.check(context))
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasOverlayPermission = OverlayPermissionHelper.canDrawOverlays(context)
                        isAccessibilityEnabled =
                            statusChecker.isServiceEnabled() && statusChecker.canAccessKeyEvents()
                        autostartCheckResult = AutostartPermissionHelper.check(context)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            val listVm: FlashNoteListViewModel = viewModel(
                factory = FlashNoteListViewModelFactory(
                    QuickCaptureBackend.Capsules(AppModule.capsuleRepository),
                    AppModule.reminderRepository,
                )
            )
            val items by listVm.items.collectAsState()
            val searchQuery by listVm.searchQuery.collectAsState()
            val typeFilter by listVm.capsuleTypeFilter.collectAsState()
            FlashNoteListScreen(
                items = items,
                isAccessibilityEnabled = isAccessibilityEnabled,
                hasOverlayPermission = hasOverlayPermission,
                autostartNeedsAttention =
                    autostartCheckResult.status == AutostartPermissionStatus.NEEDS_ATTENTION,
                canOpenAutostartSettings = autostartCheckResult.canOpenAutostartSettings,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onOpenOverlaySettings = onOpenOverlaySettings,
                onOpenAutostartSettings = {
                    AutostartPermissionHelper.openAutostartSettings(context)
                },
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                onOpenNote = { id ->
                    navController.navigate("flash_note_edit/$id")
                },
                onDeleteNote = { id -> listVm.deleteNote(id) },
                onAddNote = {
                    navController.navigate("flash_note/$TRIGGER_SOURCE_HOME_LIST/${UUID.randomUUID()}")
                },
                searchQuery = searchQuery,
                onSearchQueryChange = listVm::setSearchQuery,
                typeFilter = typeFilter,
                onTypeFilterChange = listVm::setCapsuleTypeFilter,
                showCapsuleManagement = true,
                onOpenTrash = { navController.navigate(ROUTE_CAPSULE_TRASH) },
            )
        }
        composable(ROUTE_CAPSULE_TRASH) {
            val purgeDoneText = stringResource(R.string.capsule_trash_purge_done)
            val trashVm: CapsuleTrashViewModel = viewModel(
                factory = CapsuleTrashViewModelFactory(AppModule.capsuleRepository),
            )
            val deleted by trashVm.deletedItems.collectAsState()
            CapsuleTrashScreen(
                items = deleted,
                onBack = { navController.popBackStack() },
                onRestore = { id -> trashVm.restore(id) },
                onPurgeExpired = {
                    trashVm.purgeSoftDeletedOlderThan(THIRTY_DAYS_MS)
                    Toast.makeText(
                        context,
                        purgeDoneText,
                        Toast.LENGTH_SHORT,
                    ).show()
                },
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
            )
        }
        composable(
            route = ROUTE_FLASH_NOTE_EDIT,
            arguments = listOf(
                navArgument("noteId") { type = NavType.LongType },
                navArgument("markdownSurface") {
                    type = NavType.StringType
                    defaultValue = "edit"
                },
            ),
        ) { entry ->
            val noteId = entry.arguments?.getLong("noteId") ?: return@composable
            val markdownSurfaceArg = entry.arguments?.getString("markdownSurface")
            FlashNoteEditorRoute(
                source = "",
                traceId = "edit-$noteId",
                editNoteId = noteId,
                initialMarkdownSurfaceNav = markdownSurfaceArg,
            )
        }
    }
}

private fun bootRecoveryPromptMessage(
    state: RecoveryState,
    context: android.content.Context,
): String {
    return when (state) {
        RecoveryState.A11Y_DISABLED ->
            context.getString(R.string.boot_recovery_prompt_message_a11y_disabled)
        RecoveryState.A11Y_ENABLED_BUT_NO_KEY_FILTER ->
            context.getString(R.string.boot_recovery_prompt_message_a11y_filter_missing)
        RecoveryState.NOTIFICATION_BLOCKED ->
            context.getString(R.string.boot_recovery_prompt_message_notification_blocked)
        RecoveryState.HEALTHY ->
            context.getString(R.string.boot_recovery_prompt_message_healthy)
    }
}

private fun openBootRecoveryAction(
    state: RecoveryState,
    context: android.content.Context,
    onOpenAccessibilitySettings: () -> Unit,
) {
    when (state) {
        RecoveryState.A11Y_DISABLED,
        RecoveryState.A11Y_ENABLED_BUT_NO_KEY_FILTER -> onOpenAccessibilitySettings()
        RecoveryState.NOTIFICATION_BLOCKED -> {
            val intent =
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                } else {
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                }
            context.startActivity(intent)
        }
        RecoveryState.HEALTHY -> Unit
    }
}

private fun formatBootRecoveryLastCheckLabel(
    context: android.content.Context,
    lastCheckAt: Long,
): String {
    if (lastCheckAt <= 0L) {
        return context.getString(R.string.boot_recovery_status_unknown_time)
    }
    return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(lastCheckAt))
}

@Composable
private fun FlashNoteEditorRoute(
    source: String,
    traceId: String,
    editNoteId: Long?,
    initialMarkdownSurfaceNav: String? = null,
) {
    val context = LocalContext.current
    val sourceHomeText = stringResource(R.string.flash_note_source_home)
    val app = context.applicationContext as Application
    val captureBackend = remember { QuickCaptureBackend.Capsules(AppModule.capsuleRepository) }
    val key = if (editNoteId != null) "edit-$editNoteId" else "new-$traceId"
    val newNoteDisplaySource =
        if (editNoteId != null) {
            null
        } else if (source == TRIGGER_SOURCE_HOME_LIST) {
            sourceHomeText
        } else {
            source
        }
    val vm: FlashNoteViewModel = viewModel(
        key = key,
        factory = FlashNoteViewModelFactory(
            app,
            captureBackend,
            editNoteId,
            newNoteDisplaySource,
            reminderRepository = AppModule.reminderRepository,
        )
    )
    LaunchedEffect(key, initialMarkdownSurfaceNav) {
        vm.onMarkdownSurfaceModeChange(
            FlashNoteMarkdownSurfaceMode.fromNavArgument(initialMarkdownSurfaceNav),
        )
    }
    val draft by vm.draft.collectAsState()
    val todoRows by vm.todoRows.collectAsState()
    val isSaving by vm.isSaving.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val selectedCapsuleType by vm.selectedCapsuleType.collectAsState()
    val isVoiceListening by vm.isVoiceListening.collectAsState()
    val editorMode by vm.editorMode.collectAsState()
    val markdownSurfaceMode by vm.markdownSurfaceMode.collectAsState()
    val requiresNoteToTodoMediaConfirm by vm.requiresNoteToTodoMediaConfirm.collectAsState()
    val noteMediaItems by vm.noteMediaItems.collectAsState()
    val reminders by vm.reminders.collectAsState()
    val voiceWaveform by vm.voiceWaveform.collectAsState()
    val voiceRecordingFileWaveform by vm.voiceRecordingFileWaveform.collectAsState()
    val voiceRecordingPlaybackPath by vm.voiceRecordingPlaybackPath.collectAsState()
    val isNewNoteRoute = !vm.isEditMode
    val voiceAvailable = remember(context) {
        SpeechRecognizer.isRecognitionAvailable(context) ||
            SherpaOnnxModelInstaller.isModelInstalled(context)
    }
    val requestRecordAudio = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) vm.onVoiceToggle()
    }
    val pickVisualMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        vm.onAddPickedMedia(uris)
    }

    DisposableEffect(vm) {
        val act = context.findActivityOrNull()
        if (act != null) vm.setSpeechRecognizerHost(act)
        vm.configureNavAutoSaveSource(
            if (isNewNoteRoute) source.ifBlank { TRIGGER_SOURCE_NOTIFICATION } else null,
        )
        onDispose {
            vm.flushNavEditAutosaveNow()
            vm.configureNavAutoSaveSource(null)
            vm.setSpeechRecognizerHost(null)
        }
    }

    val titleText = stringResource(
        if (vm.isEditMode) R.string.flash_note_title_edit else R.string.flash_note_title_new
    )
    FlashNoteScreen(
        titleText = titleText,
        draft = draft,
        onDraftChange = vm::onDraftChange,
        markdownSurfaceMode = markdownSurfaceMode,
        onMarkdownSurfaceModeChange = vm::onMarkdownSurfaceModeChange,
        todoRows = todoRows,
        onTodoRowTextChange = vm::onTodoRowTextChange,
        onTodoRowToggle = vm::onTodoRowToggle,
        onAddTodoRow = vm::onAddTodoRow,
        noteMediaItems = noteMediaItems,
        onRemoveMedia = vm::onRemoveMedia,
        onMoveMediaUp = vm::onMoveMediaUp,
        onMoveMediaDown = vm::onMoveMediaDown,
        isSaving = isSaving,
        errorMessage = error,
        editorMode = editorMode,
        isOverlay = false,
        capsuleQuickInput = CapsuleQuickInputUi(
            selectedType = selectedCapsuleType,
            onTypeChange = vm::onSelectedCapsuleTypeChange,
            isVoiceListening = isVoiceListening,
            voiceAvailable = voiceAvailable,
            onVoiceToggle = {
                when {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED -> vm.onVoiceToggle()
                    else -> requestRecordAudio.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onOpenVoiceSettings = {
                val appSettingsIntent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
                context.startActivity(appSettingsIntent)
            },
            onPickImages = {
                pickVisualMedia.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly,
                    ),
                )
            },
            mediaCount = noteMediaItems.size,
        ),
        reminders = reminders,
        voiceWaveform = voiceWaveform,
        voiceRecordingFileWaveform = voiceRecordingFileWaveform,
        voiceRecordingPlaybackPath = voiceRecordingPlaybackPath,
        showVoiceWaveformStrip = true,
        requiresNoteToTodoMediaConfirm = requiresNoteToTodoMediaConfirm,
        onConfirmNoteToTodoWithMedia = vm::confirmSwitchNoteToTodoAndClearMedia,
        onDismissNoteToTodoMediaConfirm = vm::dismissSwitchNoteToTodoConfirm,
    )
}
