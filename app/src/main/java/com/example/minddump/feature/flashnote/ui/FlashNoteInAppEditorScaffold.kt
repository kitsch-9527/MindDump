package com.example.minddump.feature.flashnote.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.example.minddump.R
import com.example.minddump.app.navigation.TRIGGER_SOURCE_NOTIFICATION
import com.example.minddump.core.ui.findActivityOrNull
import com.example.minddump.feature.capture.ui.CapsuleQuickInputUi
import com.example.minddump.settings.speech.SherpaOnnxModelInstaller

/**
 * In-app flash note editor: VM wiring, permissions, and [FlashNoteScreen] presentation.
 */
@Composable
fun FlashNoteInAppEditorScaffold(
    vm: FlashNoteViewModel,
    routeKey: String,
    presentation: FlashNoteFlowPresentation,
    source: String,
    isNewNoteRoute: Boolean,
    initialMarkdownSurfaceNav: String?,
) {
    val context = LocalContext.current
    LaunchedEffect(routeKey, initialMarkdownSurfaceNav) {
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

    DisposableEffect(vm, isNewNoteRoute, source) {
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
        if (vm.isEditMode) R.string.flash_note_title_edit else R.string.flash_note_title_new,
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
        presentation = presentation,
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
