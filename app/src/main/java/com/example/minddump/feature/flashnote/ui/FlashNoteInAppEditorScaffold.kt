package com.example.minddump.feature.flashnote.ui

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.widget.Toast
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.example.minddump.R
import com.example.minddump.app.navigation.TRIGGER_SOURCE_NOTIFICATION
import com.example.minddump.core.ui.findActivityOrNull
import com.example.minddump.feature.capture.ui.CapsuleQuickInputUi
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.editor.ui.EditorInAppChromeBars
import com.example.minddump.feature.editor.ui.EditorTopBarBrownArgb
import com.example.minddump.settings.speech.SherpaOnnxModelInstaller

/**
 * In-app capture / editor: permissions, autosave wiring, and [CapsuleNoteEditorLayout].
 */
@Composable
fun FlashNoteInAppEditorScaffold(
    vm: FlashNoteViewModel,
    routeKey: String,
    source: String,
    isNewNoteRoute: Boolean,
    startInMarkdownPreview: Boolean = false,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    DisposableEffect(context) {
        val activity = context.findActivityOrNull()
        val window = activity?.window
        if (window != null) {
            window.statusBarColor = EditorTopBarBrownArgb
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (window != null) {
                val nightMode =
                    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                window.statusBarColor = AndroidColor.TRANSPARENT
                WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = !nightMode
            }
        }
    }
    val draft by vm.draft.collectAsState()
    val todoRows by vm.todoRows.collectAsState()
    val isSaving by vm.isSaving.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val selectedCapsuleType by vm.selectedCapsuleType.collectAsState()
    val isVoiceListening by vm.isVoiceListening.collectAsState()
    val editorMode by vm.editorMode.collectAsState()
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

    val recordMetaUpdatedAtMs by vm.recordMetaUpdatedAtMs.collectAsState()
    var isNoteMarkdownPreview by remember(routeKey, startInMarkdownPreview) {
        mutableStateOf(startInMarkdownPreview)
    }
    LaunchedEffect(routeKey, startInMarkdownPreview) {
        isNoteMarkdownPreview = startInMarkdownPreview
    }
    LaunchedEffect(editorMode) {
        if (editorMode == ContentModeValues.TODO) {
            isNoteMarkdownPreview = false
        }
    }
    LaunchedEffect(isNoteMarkdownPreview) {
        if (isNoteMarkdownPreview) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
    val draftCharCount = remember(draft, todoRows, editorMode) {
        if (editorMode == ContentModeValues.TODO) {
            todoRows.sumOf { it.text.length }
        } else {
            draft.length
        }
    }
    val imagePickAction: (() -> Unit)? = remember(editorMode, selectedCapsuleType) {
        if (editorMode != ContentModeValues.TODO && selectedCapsuleType != CapsuleTypeValues.ORANGE) {
            {
                pickVisualMedia.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly,
                    ),
                )
            }
        } else {
            null
        }
    }
    val voiceToggle: () -> Unit = {
        when {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED -> vm.onVoiceToggle()
            else -> requestRecordAudio.launch(Manifest.permission.RECORD_AUDIO)
        }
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

    CapsuleNoteEditorLayout(
        draft = draft,
        onDraftChange = vm::onDraftChange,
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
            onVoiceToggle = voiceToggle,
            onOpenVoiceSettings = {
                val appSettingsIntent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                )
                context.startActivity(appSettingsIntent)
            },
            onPickImages = imagePickAction,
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
        isNoteMarkdownPreview = isNoteMarkdownPreview,
        inAppLeadingChrome = {
            EditorInAppChromeBars(
                onNavigateBack = onNavigateBack,
                onPickImages = imagePickAction,
                onExportNote = {
                    if (draft.isBlank()) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.editor_export_empty_note),
                            Toast.LENGTH_SHORT,
                        ).show()
                        return@EditorInAppChromeBars
                    }
                    MarkdownNoteExportBundle.buildZipAndGetUri(
                        context = context,
                        markdown = draft,
                        mediaItems = noteMediaItems,
                    ).fold(
                        onSuccess = { uri ->
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/zip"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                clipData = ClipData.newUri(context.contentResolver, "note_bundle", uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(
                                    shareIntent,
                                    context.getString(R.string.editor_export_share_chooser),
                                ),
                            )
                        },
                        onFailure = {
                            Toast.makeText(
                                context,
                                context.getString(R.string.editor_export_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                },
                onDoneClick = onNavigateBack,
                isSaving = isSaving,
                canUseImagePick = imagePickAction != null && !isSaving,
                onVoiceToggle = voiceToggle,
                voiceAvailable = voiceAvailable,
                isVoiceListening = isVoiceListening,
                selectedCapsuleType = selectedCapsuleType,
                onCapsuleTypeSelected = vm::onSelectedCapsuleTypeChange,
                recordMetaUpdatedAtMs = recordMetaUpdatedAtMs,
                draftCharCount = draftCharCount,
                showMarkdownModeToggle = editorMode == ContentModeValues.NOTE,
                isMarkdownPreview = isNoteMarkdownPreview,
                onMarkdownPreviewChange = { isNoteMarkdownPreview = it },
            )
        },
        hideCapsuleQuickInputRow = true,
    )
}
