package com.example.minddump.app.navigation

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.SpeechRecognizer
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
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
import com.example.minddump.core.ui.findActivityOrNull
import com.example.minddump.di.AppModule
import com.example.minddump.feature.capsule.ui.CapsuleDetailScreen
import com.example.minddump.feature.capsule.ui.CapsuleDetailViewModel
import com.example.minddump.feature.capsule.ui.CapsuleDetailViewModelFactory
import com.example.minddump.feature.capsule.ui.CapsuleTrashScreen
import com.example.minddump.feature.capsule.ui.CapsuleTrashViewModel
import com.example.minddump.feature.capsule.ui.CapsuleTrashViewModelFactory
import com.example.minddump.feature.flashnote.ui.FlashCapsuleOverlayDemoViewModel
import com.example.minddump.feature.flashnote.ui.FlashCapsuleOverlayDemoViewModelFactory
import com.example.minddump.feature.flashnote.ui.FlashCapsulePrototypeDemoScreen
import com.example.minddump.feature.flashnote.ui.FlashNoteListScreen
import com.example.minddump.feature.flashnote.ui.FlashNoteListViewModel
import com.example.minddump.feature.flashnote.ui.FlashNoteListViewModelFactory
import com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity
import com.example.minddump.feature.flashnote.ui.FlashNoteScreen
import com.example.minddump.feature.flashnote.domain.QuickCaptureBackend
import com.example.minddump.feature.flashnote.ui.CapsuleQuickInputUi
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModel
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModelFactory
import com.example.minddump.settings.AccessibilityStatusChecker
import com.example.minddump.settings.OverlayPermissionHelper
import com.example.minddump.settings.TriggerSettings
import com.example.minddump.settings.TriggerSettingsStore
import com.example.minddump.settings.ui.TriggerSettingsScreen
import com.example.minddump.trigger.domain.TriggerRouter
import java.util.UUID
import kotlinx.coroutines.launch

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_FLASH_NOTE = "flash_note/{source}/{traceId}"
private const val ROUTE_FLASH_NOTE_LIST = "flash_note_list"
private const val ROUTE_FLASH_NOTE_EDIT = "flash_note_edit/{noteId}"
private const val ROUTE_FLASH_CAPSULE_PROTOTYPE = "flash_capsule_prototype"
private const val ROUTE_CAPSULE_DETAIL = "capsule_detail/{capsuleId}"
private const val ROUTE_CAPSULE_TRASH = "capsule_trash"

private const val THIRTY_DAYS_MS: Long = 30L * 24 * 60 * 60 * 1000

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
    val resources = LocalResources.current
    val lifecycleOwner = context as LifecycleOwner
    val coroutineScope = rememberCoroutineScope()
    val settings by settingsStore.settingsFlow.collectAsState(initial = TriggerSettings())
    val latestIntent by router.latestIntent.collectAsState()
    val pendingCapsuleDetailId by router.pendingCapsuleDetailId.collectAsState()

    LaunchedEffect(latestIntent?.traceId, lifecycleOwner) {
        val intent = latestIntent ?: return@LaunchedEffect
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            return@LaunchedEffect
        }
        val source = intent.source.name.lowercase()
        if (source == TRIGGER_SOURCE_APP_SHORTCUT_PANEL) {
            navController.navigate(ROUTE_FLASH_CAPSULE_PROTOTYPE) {
                launchSingleTop = true
            }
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
        navController.navigate("capsule_detail/$id") { launchSingleTop = true }
        router.consumePendingCapsuleDetail()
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
                    navController.navigate(ROUTE_FLASH_CAPSULE_PROTOTYPE)
                }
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
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onOpenOverlaySettings = onOpenOverlaySettings,
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                onOpenNote = { id ->
                    navController.navigate("capsule_detail/$id")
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
        composable(
            route = ROUTE_CAPSULE_DETAIL,
            arguments = listOf(navArgument("capsuleId") { type = NavType.LongType }),
        ) { entry ->
            val capsuleId = entry.arguments?.getLong("capsuleId") ?: return@composable
            val reminderScheduledText = stringResource(R.string.reminder_scheduled)
            val saveFailedText = stringResource(R.string.flash_note_error_save_failed)
            val deleteDoneText = stringResource(R.string.capsule_detail_delete_done)
            val detailVm: CapsuleDetailViewModel = viewModel(
                key = "capsule-detail-$capsuleId",
                factory = CapsuleDetailViewModelFactory(
                    AppModule.capsuleRepository,
                    AppModule.reminderRepository,
                    capsuleId,
                ),
            )
            val capsule by detailVm.capsule.collectAsState()
            val reminders by detailVm.reminders.collectAsState()
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, detailVm) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        detailVm.refresh()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            CapsuleDetailScreen(
                capsule = capsule,
                reminders = reminders,
                onScheduleReminderAt = { millis ->
                    detailVm.scheduleReminderAt(millis) { result ->
                        if (result.isSuccess) {
                            Toast.makeText(
                                context,
                                reminderScheduledText,
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            val key = result.exceptionOrNull()?.message.orEmpty()
                            val msgRes = when (key) {
                                "time_too_soon" -> R.string.reminder_error_time_too_soon
                                "capsule_deleted" -> R.string.reminder_error_capsule_deleted
                                "capsule_missing" -> R.string.reminder_error_capsule_missing
                                else -> R.string.flash_note_error_save_failed
                            }
                            Toast.makeText(
                                context,
                                resources.getString(msgRes),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate("flash_note_edit/$capsuleId") },
                onSoftDelete = {
                    detailVm.softDelete { result ->
                        if (result.isSuccess) {
                            Toast.makeText(
                                context,
                                deleteDoneText,
                                Toast.LENGTH_SHORT,
                            ).show()
                            navController.popBackStack()
                        } else {
                            Toast.makeText(
                                context,
                                saveFailedText,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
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
        composable(ROUTE_FLASH_CAPSULE_PROTOTYPE) {
            val overlayDemoVm: FlashCapsuleOverlayDemoViewModel = viewModel(
                factory = FlashCapsuleOverlayDemoViewModelFactory(
                    AppModule.flashCapsuleOverlayFeedRepository,
                ),
            )
            val overlayItems by overlayDemoVm.overlayItems.collectAsState()
            FlashCapsulePrototypeDemoScreen(
                items = overlayItems,
                onNavigateBack = { navController.popBackStack() },
                onOpenCapsuleDetail = { id ->
                    navController.navigate("capsule_detail/$id") { launchSingleTop = true }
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
            val savedToastText = stringResource(R.string.flash_note_saved_toast)
            FlashNoteEditorRoute(
                source = source,
                traceId = traceId,
                editNoteId = null,
                onCancel = { navController.popBackStack() },
                onSaveSuccess = {
                    Toast.makeText(
                        context,
                        savedToastText,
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
            val savedToastText = stringResource(R.string.flash_note_saved_toast)
            FlashNoteEditorRoute(
                source = "",
                traceId = "edit-$noteId",
                editNoteId = noteId,
                onCancel = { navController.popBackStack() },
                onSaveSuccess = {
                    Toast.makeText(
                        context,
                        savedToastText,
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
            newNoteDisplaySource
        )
    )
    val draft by vm.draft.collectAsState()
    val isSaving by vm.isSaving.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val selectedCapsuleType by vm.selectedCapsuleType.collectAsState()
    val isVoiceListening by vm.isVoiceListening.collectAsState()
    val voiceAvailable = remember(context) { SpeechRecognizer.isRecognitionAvailable(context) }
    val requestRecordAudio = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) vm.onVoiceToggle()
    }

    LaunchedEffect(vm) {
        vm.saveSucceeded.collect {
            onSaveSuccess()
        }
    }

    DisposableEffect(vm) {
        val act = context.findActivityOrNull()
        if (act != null) vm.setSpeechRecognizerHost(act)
        onDispose { vm.setSpeechRecognizerHost(null) }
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
        ),
        onCancel = onCancel,
        onSaveClick = {
            vm.saveForNavSource(source.ifBlank { TRIGGER_SOURCE_NOTIFICATION })
        }
    )
}
