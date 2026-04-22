package com.example.minddump.feature.flashnote.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.minddump.R
import com.example.minddump.app.navigation.EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT
import com.example.minddump.app.navigation.EXTRA_TRIGGER_SOURCE
import com.example.minddump.app.navigation.EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS
import com.example.minddump.app.navigation.EXTRA_VOLUME_HOLD_SESSION_ID
import com.example.minddump.app.navigation.EXTRA_VOLUME_HOLD_VOICE
import com.example.minddump.app.navigation.TRIGGER_SOURCE_CAPSULE_TOOLBAR
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.di.AppModule
import com.example.minddump.feature.capture.ui.CapsuleQuickInputUi
import com.example.minddump.feature.flashnote.domain.QuickCaptureBackend
import com.example.minddump.settings.speech.SherpaOnnxModelInstaller
import com.example.minddump.ui.theme.MindDumpTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Translucent activity that presents [FlashNoteScreen] over the current task (same UI as the
 * volume-key quick-capture path). Used for triggers and for the settings "test floating input" action.
 */
class FlashNoteOverlayActivity : ComponentActivity() {

    private lateinit var sourceLabel: String
    private var overlayIntentTick by mutableIntStateOf(0)

    private val vm: FlashNoteViewModel by viewModels {
        FlashNoteViewModelFactory(
            application,
            QuickCaptureBackend.Capsules(AppModule.capsuleRepository),
            null,
            sourceLabel,
            enableOverlayAutoSave = true,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppModule.init(applicationContext)
        sourceLabel = intent?.getStringExtra(EXTRA_TRIGGER_SOURCE)
            ?: getString(R.string.overlay_test_source_label)

        vm.setVolumeHoldAutoRecordArmMs(
            intent?.getLongExtra(EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS, 0L) ?: 0L,
        )
        vm.bindVolumeHoldSession(
            intent?.getBooleanExtra(EXTRA_VOLUME_HOLD_VOICE, false) == true,
            intent?.getLongExtra(EXTRA_VOLUME_HOLD_SESSION_ID, -1L) ?: -1L,
        )

        applySystemBarStyleForUiMode()
        configureLockscreenBehavior()

        if (intent?.getBooleanExtra(EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT, false) == true) {
            Toast.makeText(
                this,
                getString(R.string.capsule_overlay_attach_failed),
                Toast.LENGTH_SHORT
            ).show()
        }

        vm.setSpeechRecognizerHost(this)
        if (savedInstanceState == null) {
            pulseQuickCaptureTriggerFeedback()
        }

        setContent {
            MindDumpTheme {
                val context = LocalContext.current
                val draft by vm.draft.collectAsState()
                val todoRows by vm.todoRows.collectAsState()
                val isSaving by vm.isSaving.collectAsState()
                val error by vm.errorMessage.collectAsState()
                val selectedCapsuleType by vm.selectedCapsuleType.collectAsState()
                val editorMode by vm.editorMode.collectAsState()
                val markdownSurfaceMode by vm.markdownSurfaceMode.collectAsState()
                val requiresNoteToTodoMediaConfirm by vm.requiresNoteToTodoMediaConfirm.collectAsState()
                val noteMediaItems by vm.noteMediaItems.collectAsState()
                val isVoiceListening by vm.isVoiceListening.collectAsState()
                val voiceWaveform by vm.voiceWaveform.collectAsState()
                val voiceRecordingFileWaveform by vm.voiceRecordingFileWaveform.collectAsState()
                val voiceRecordingPlaybackPath by vm.voiceRecordingPlaybackPath.collectAsState()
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
                val requestHoldMic = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    if (granted) {
                        vm.startVolumeHoldVoiceCapture()
                    } else {
                        Toast.makeText(
                            this@FlashNoteOverlayActivity,
                            getString(R.string.volume_hold_mic_denied),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }

                val activity = this@FlashNoteOverlayActivity
                val volumeHold by vm.volumeHoldParams.collectAsState()
                LaunchedEffect(volumeHold) {
                    val (req, sid) = volumeHold
                    if (!req || sid <= 0L) return@LaunchedEffect
                    when (
                        ContextCompat.checkSelfPermission(
                            activity,
                            Manifest.permission.RECORD_AUDIO,
                        )
                    ) {
                        PackageManager.PERMISSION_GRANTED -> vm.startVolumeHoldVoiceCapture()
                        else -> requestHoldMic.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }

                LaunchedEffect(vm) {
                    vm.saveSucceeded.collect {
                        Toast.makeText(
                            activity,
                            activity.getString(R.string.flash_note_saved_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                        activity.finish()
                    }
                }

                val titleText = stringResource(R.string.flash_note_title_new)
                val tick = overlayIntentTick
                val holdVoiceCapture =
                    remember(tick) { intent.getBooleanExtra(EXTRA_VOLUME_HOLD_VOICE, false) }
                val isVolumeTrigger =
                    remember(tick) { sourceLabel == TRIGGER_SOURCE_VOLUME_KEY }
                val isCapsuleToolbarQuickInput =
                    remember(tick) { sourceLabel == TRIGGER_SOURCE_CAPSULE_TOOLBAR }
                var pureEditMode by remember(tick) {
                    mutableStateOf(
                        (isVolumeTrigger && !holdVoiceCapture) || isCapsuleToolbarQuickInput,
                    )
                }

                LaunchedEffect(vm, tick) {
                    vm.volumeHoldPureEditRequests.collect {
                        pureEditMode = true
                    }
                }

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
                    presentation = FlashNoteFlowPresentation.QuickCapture,
                    editorMode = editorMode,
                    isOverlay = true,
                    pureEditMode = pureEditMode,
                    onPureEditModeChange = { pureEditMode = it },
                    capsuleQuickInput = CapsuleQuickInputUi(
                        selectedType = selectedCapsuleType,
                        onTypeChange = vm::onSelectedCapsuleTypeChange,
                        isVoiceListening = isVoiceListening,
                        voiceAvailable = voiceAvailable,
                        onVoiceToggle = {
                            when {
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED -> vm.onVoiceToggle()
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
                    voiceWaveform = voiceWaveform,
                    voiceRecordingFileWaveform = voiceRecordingFileWaveform,
                    voiceRecordingPlaybackPath = voiceRecordingPlaybackPath,
                    showVoiceWaveformStrip = true,
                    requiresNoteToTodoMediaConfirm = requiresNoteToTodoMediaConfirm,
                    onConfirmNoteToTodoWithMedia = vm::confirmSwitchNoteToTodoAndClearMedia,
                    onDismissNoteToTodoMediaConfirm = vm::dismissSwitchNoteToTodoConfirm,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        overlayIntentTick++
        sourceLabel = intent.getStringExtra(EXTRA_TRIGGER_SOURCE)
            ?: getString(R.string.overlay_test_source_label)
        vm.setVolumeHoldAutoRecordArmMs(
            intent.getLongExtra(EXTRA_VOLUME_HOLD_AUTORECORD_ARM_MS, 0L),
        )
        runBlocking {
            vm.resetOverlaySessionForNewTrigger()
        }
        vm.bindVolumeHoldSession(
            intent.getBooleanExtra(EXTRA_VOLUME_HOLD_VOICE, false),
            intent.getLongExtra(EXTRA_VOLUME_HOLD_SESSION_ID, -1L),
        )
        if (intent.getBooleanExtra(EXTRA_FLASH_NOTE_OVERLAY_FALLBACK_HINT, false)) {
            Toast.makeText(
                this,
                getString(R.string.capsule_overlay_attach_failed),
                Toast.LENGTH_SHORT
            ).show()
        }
        pulseQuickCaptureTriggerFeedback()
    }

    override fun onDestroy() {
        vm.setSpeechRecognizerHost(null)
        super.onDestroy()
    }

    override fun onStop() {
        runBlocking {
            vm.flushOverlayDraftNow(sourceLabel)
        }
        super.onStop()
    }

    private fun configureLockscreenBehavior() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            return
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
    }

    private fun pulseQuickCaptureTriggerFeedback() {
        val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE),
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(45)
        }
    }

    /**
     * Translucent overlay sits on top of arbitrary apps; the status bar still reflects this window.
     * Without an explicit appearance, some devices draw light (white) clock/icons in day mode, so
     * the time disappears on bright backgrounds. [android.view.WindowInsetsController]
     * light-appearance = dark icons on the status bar.
     */
    private fun applySystemBarStyleForUiMode() {
        val nightMode =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !nightMode
            isAppearanceLightNavigationBars = !nightMode
        }
    }
}
