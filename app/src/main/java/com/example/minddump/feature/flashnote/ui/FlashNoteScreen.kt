package com.example.minddump.feature.flashnote.ui

import android.net.Uri
import android.widget.ImageView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.ui.components.CapsuleColorPickerRow
import com.example.minddump.feature.capsule.ui.components.CapsuleInputBar
import com.example.minddump.feature.capsule.ui.components.CapsuleRecordButton
import com.example.minddump.feature.capsule.ui.components.CapsuleRecordButtonState
import com.example.minddump.feature.capsule.ui.components.CapsuleCard
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTextStyleTokens
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.ReminderStatusValues
import com.example.minddump.feature.capsule.ui.ReminderListUi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FlashNoteScreen(
    titleText: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    todoRows: List<FlashTodoEditorRow> = emptyList(),
    onTodoRowTextChange: (Long, String) -> Unit = { _, _ -> },
    onTodoRowToggle: (Long) -> Unit = {},
    onAddTodoRow: () -> Unit = {},
    noteMediaItems: List<FlashMediaEditorItem> = emptyList(),
    onRemoveMedia: (FlashMediaEditorItem) -> Unit = {},
    isSaving: Boolean,
    errorMessage: String?,
    isOverlay: Boolean = false,
    /** When true (overlay only), hides voice UI and title for distraction-free typing. */
    pureEditMode: Boolean = false,
    onPureEditModeChange: ((Boolean) -> Unit)? = null,
    /** Mirrors quick capture content mode; orange maps to todo in the ViewModel. */
    editorMode: String = ContentModeValues.NOTE,
    capsuleQuickInput: CapsuleQuickInputUi? = null,
    reminders: List<ReminderListUi> = emptyList(),
    voiceWaveform: FloatArray = FloatArray(0),
    /** Envelope decoded from the saved capsule WAV, if any (edit screen). */
    voiceRecordingFileWaveform: FloatArray = FloatArray(0),
    voiceRecordingPlaybackPath: String? = null,
    showVoiceWaveformStrip: Boolean = false,
    requiresNoteToTodoMediaConfirm: Boolean = false,
    onConfirmNoteToTodoWithMedia: () -> Unit = {},
    onDismissNoteToTodoMediaConfirm: () -> Unit = {},
) {
    if (!isOverlay) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
        ) {
            FlashNoteContent(
                titleText = titleText,
                note = draft,
                onNoteChange = onDraftChange,
                todoRows = todoRows,
                onTodoRowTextChange = onTodoRowTextChange,
                onTodoRowToggle = onTodoRowToggle,
                onAddTodoRow = onAddTodoRow,
                noteMediaItems = noteMediaItems,
                onRemoveMedia = onRemoveMedia,
                isSaving = isSaving,
                errorMessage = errorMessage,
                editorMode = editorMode,
                isOverlay = isOverlay,
                pureEditMode = pureEditMode,
                onPureEditModeChange = onPureEditModeChange,
                capsuleQuickInput = capsuleQuickInput,
                reminders = reminders,
                voiceWaveform = voiceWaveform,
                voiceRecordingFileWaveform = voiceRecordingFileWaveform,
                voiceRecordingPlaybackPath = voiceRecordingPlaybackPath,
                showVoiceWaveformStrip = showVoiceWaveformStrip,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                textFieldExpandsInColumn = true,
            )
        }
        if (requiresNoteToTodoMediaConfirm) {
            NoteToTodoMediaConfirmDialog(
                onConfirm = onConfirmNoteToTodoWithMedia,
                onDismiss = onDismissNoteToTodoMediaConfirm,
            )
        }
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopEnd,
    ) {
        CapsuleCard(
            modifier = Modifier
                .padding(top = 48.dp)
                .padding(horizontal = 12.dp)
                .fillMaxWidth(),
        ) {
            FlashNoteContent(
                titleText = titleText,
                note = draft,
                onNoteChange = onDraftChange,
                todoRows = todoRows,
                onTodoRowTextChange = onTodoRowTextChange,
                onTodoRowToggle = onTodoRowToggle,
                onAddTodoRow = onAddTodoRow,
                noteMediaItems = noteMediaItems,
                onRemoveMedia = onRemoveMedia,
                isSaving = isSaving,
                errorMessage = errorMessage,
                editorMode = editorMode,
                isOverlay = true,
                pureEditMode = pureEditMode,
                onPureEditModeChange = onPureEditModeChange,
                capsuleQuickInput = capsuleQuickInput,
                reminders = reminders,
                voiceWaveform = voiceWaveform,
                voiceRecordingFileWaveform = voiceRecordingFileWaveform,
                voiceRecordingPlaybackPath = voiceRecordingPlaybackPath,
                showVoiceWaveformStrip = showVoiceWaveformStrip,
                modifier = Modifier,
                textFieldExpandsInColumn = false,
                textFieldModifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 280.dp),
            )
        }
    }
    if (requiresNoteToTodoMediaConfirm) {
        NoteToTodoMediaConfirmDialog(
            onConfirm = onConfirmNoteToTodoWithMedia,
            onDismiss = onDismissNoteToTodoMediaConfirm,
        )
    }
}

@Composable
private fun FlashNoteContent(
    titleText: String,
    note: String,
    onNoteChange: (String) -> Unit,
    todoRows: List<FlashTodoEditorRow>,
    onTodoRowTextChange: (Long, String) -> Unit,
    onTodoRowToggle: (Long) -> Unit,
    onAddTodoRow: () -> Unit,
    noteMediaItems: List<FlashMediaEditorItem>,
    onRemoveMedia: (FlashMediaEditorItem) -> Unit,
    isSaving: Boolean,
    errorMessage: String?,
    editorMode: String,
    isOverlay: Boolean,
    pureEditMode: Boolean,
    onPureEditModeChange: ((Boolean) -> Unit)?,
    capsuleQuickInput: CapsuleQuickInputUi?,
    reminders: List<ReminderListUi>,
    voiceWaveform: FloatArray,
    voiceRecordingFileWaveform: FloatArray,
    voiceRecordingPlaybackPath: String?,
    showVoiceWaveformStrip: Boolean,
    modifier: Modifier,
    textFieldExpandsInColumn: Boolean,
    textFieldModifier: Modifier = Modifier.fillMaxWidth(),
) {
    val reminderDateFormat = rememberFlashNoteReminderDateFormat()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!isOverlay) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        val selectedCapsuleType = capsuleQuickInput?.selectedType
        capsuleQuickInput?.let { q ->
            val pureEditExit =
                if (isOverlay && pureEditMode && onPureEditModeChange != null) {
                    { onPureEditModeChange(false) }
                } else {
                    null
                }
            CapsuleQuickInputRow(
                selectedType = q.selectedType,
                onTypeChange = q.onTypeChange,
                isVoiceListening = q.isVoiceListening,
                voiceAvailable = q.voiceAvailable,
                onVoiceToggle = q.onVoiceToggle,
                onOpenVoiceSettings = q.onOpenVoiceSettings,
                onPickImages = q.onPickImages,
                mediaCount = q.mediaCount,
                isSaving = isSaving,
                voiceControlsVisible = !pureEditMode || !isOverlay,
                onPureEditExit = pureEditExit,
            )
        }
        if (!isOverlay && reminders.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.capsule_detail_reminder_section),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    reminders.forEach { r ->
                        val label = when (r.status) {
                            ReminderStatusValues.ACTIVE ->
                                stringResource(R.string.reminder_status_active)
                            ReminderStatusValues.TRIGGERED ->
                                stringResource(R.string.reminder_status_triggered)
                            ReminderStatusValues.INACTIVE ->
                                stringResource(R.string.reminder_status_inactive)
                            ReminderStatusValues.DISMISSED ->
                                stringResource(R.string.reminder_status_dismissed)
                            else -> r.status
                        }
                        Text(
                            text = stringResource(
                                R.string.capsule_detail_reminder_row,
                                label,
                                reminderDateFormat.format(Date(r.remindAtMillis)),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
        val accent = selectedCapsuleType?.let { capsuleTypeColor(it) }
        // Always use the checklist when in todo mode. Hiding it during overlay "pure edit"
        // left CapsuleInputBar visible while [onDraftChange] is ignored in the ViewModel.
        val showTodoListEditorChrome = editorMode == ContentModeValues.TODO
        val inputModifier = if (textFieldExpandsInColumn) {
            Modifier
                .fillMaxWidth()
                .heightIn(min = 220.dp)
        } else {
            textFieldModifier
        }
        val inputMinLines = if (textFieldExpandsInColumn) 4 else 5
        val supporting: (@Composable () -> Unit)? =
            errorMessage?.let { msg ->
                @Composable { Text(msg) }
            }
        if (showTodoListEditorChrome) {
            FlashTodoChecklistSection(
                rows = todoRows,
                onRowTextChange = onTodoRowTextChange,
                onRowToggle = onTodoRowToggle,
                onAddRow = onAddTodoRow,
                enabled = !isSaving,
                accentColor = accent ?: capsuleTypeColor(CapsuleTypeValues.ORANGE),
                modifier = inputModifier,
                errorMessage = errorMessage,
            )
        } else {
            CapsuleInputBar(
                value = note,
                onValueChange = onNoteChange,
                label = stringResource(R.string.flash_note_input_label),
                modifier = inputModifier,
                enabled = !isSaving,
                minLines = inputMinLines,
                accentColor = accent ?: CapsuleUiColorTokens.borderFocus(),
                isError = errorMessage != null,
                supportingText = supporting,
            )
            if (noteMediaItems.isNotEmpty() || capsuleQuickInput?.onPickImages != null) {
                FlashNoteMediaSection(
                    items = noteMediaItems,
                    enabled = !isSaving,
                    onRemoveItem = onRemoveMedia,
                )
            }
        }
        val quickInput = capsuleQuickInput
        if (quickInput != null &&
            showVoiceWaveformStrip &&
            (!isOverlay || !pureEditMode)
        ) {
            val listening = quickInput.isVoiceListening
            val levelsForStrip = when {
                listening -> voiceWaveform
                voiceRecordingFileWaveform.isNotEmpty() -> voiceRecordingFileWaveform
                else -> null
            }
            if (levelsForStrip != null) {
                val waveAccent = accent ?: MaterialTheme.colorScheme.primary
                FlashNoteVoiceWaveform(
                    samples = levelsForStrip,
                    isListening = listening,
                    barColor = waveAccent,
                    playbackFilePath = voiceRecordingPlaybackPath?.takeIf { !listening },
                )
            }
        }
        val statusText = when {
            isSaving -> stringResource(R.string.capsule_state_processing)
            errorMessage != null -> stringResource(R.string.capsule_state_error)
            else -> null
        }
        if (statusText != null) {
            Text(
                text = statusText,
                style = CapsuleUiTextStyleTokens.capsuleMeta(),
                color = if (isSaving) {
                    CapsuleUiColorTokens.State.Processing
                } else {
                    CapsuleUiColorTokens.State.Error
                },
            )
        }
    }
}

@Composable
private fun CapsuleQuickInputRow(
    selectedType: String,
    onTypeChange: (String) -> Unit,
    isVoiceListening: Boolean,
    voiceAvailable: Boolean,
    onVoiceToggle: () -> Unit,
    onOpenVoiceSettings: (() -> Unit)?,
    onPickImages: (() -> Unit)?,
    mediaCount: Int,
    isSaving: Boolean,
    voiceControlsVisible: Boolean = true,
    /** Overlay pure-edit: same slot as the mic; restores full chrome when tapped. */
    onPureEditExit: (() -> Unit)? = null,
) {
    val trailingForVoiceOrExit = voiceControlsVisible || onPureEditExit != null
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (trailingForVoiceOrExit) {
                Arrangement.SpaceBetween
            } else {
                Arrangement.Start
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CapsuleColorPickerRow(
                selectedType = selectedType,
                onTypeChange = onTypeChange,
                enabled = !isVoiceListening && !isSaving,
                modifier = Modifier
                    .then(if (trailingForVoiceOrExit) Modifier.weight(1f) else Modifier.fillMaxWidth())
                    .widthIn(min = 220.dp),
                circleSize = 32.dp,
            )
            if (voiceControlsVisible) {
                val recordState = when {
                    isSaving -> CapsuleRecordButtonState.Disabled
                    isVoiceListening -> CapsuleRecordButtonState.Recording
                    voiceAvailable -> CapsuleRecordButtonState.Idle
                    else -> CapsuleRecordButtonState.Paused
                }
                CapsuleRecordButton(
                    state = recordState,
                    onClick = onVoiceToggle,
                    contentDescription = stringResource(R.string.capsule_voice_cd),
                )
            } else if (onPureEditExit != null) {
                val exitCd = stringResource(R.string.flash_note_pure_edit_exit)
                IconButton(
                    onClick = onPureEditExit,
                    enabled = !isSaving,
                    modifier = Modifier
                        .widthIn(min = CapsuleUiTokens.Size.TouchMin)
                        .size(CapsuleUiTokens.Size.TouchMin),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = exitCd,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (voiceControlsVisible && isVoiceListening) {
            Text(
                text = stringResource(R.string.capsule_voice_listening),
                style = CapsuleUiTextStyleTokens.capsuleMeta(),
                color = CapsuleUiColorTokens.State.Recording,
            )
        } else if (voiceControlsVisible && !voiceAvailable) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.capsule_voice_unavailable),
                    style = CapsuleUiTextStyleTokens.capsuleMeta(),
                    color = CapsuleUiColorTokens.textSecondary(),
                )
                onOpenVoiceSettings?.let { open ->
                    TextButton(onClick = open, enabled = !isSaving) {
                        Text(stringResource(R.string.capsule_voice_open_settings))
                    }
                }
            }
        }
        if (onPickImages != null && selectedType != CapsuleTypeValues.ORANGE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onPickImages,
                    enabled = !isSaving && !isVoiceListening,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(
                            R.string.flash_note_media_add_button,
                            mediaCount,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun FlashNoteMediaSection(
    items: List<FlashMediaEditorItem>,
    enabled: Boolean,
    onRemoveItem: (FlashMediaEditorItem) -> Unit,
) {
    if (items.isEmpty()) return
    val context = LocalContext.current
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(R.string.flash_note_media_section_title),
            style = MaterialTheme.typography.labelLarge,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { item -> item.id ?: item.tempRef ?: item.uri }) { item ->
                Card(
                    modifier = Modifier.size(92.dp),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            factory = {
                                ImageView(context).apply {
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            update = { imageView ->
                                imageView.contentDescription = item.altText
                                imageView.setImageURI(Uri.parse(item.uri))
                            },
                        )
                        IconButton(
                            onClick = { onRemoveItem(item) },
                            enabled = enabled,
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.flash_note_media_remove_cd),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteToTodoMediaConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.note_to_todo_media_confirm_title)) },
        text = { Text(stringResource(R.string.note_to_todo_media_confirm_message)) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.note_to_todo_media_confirm_positive))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
private fun rememberFlashNoteReminderDateFormat(): SimpleDateFormat {
    return remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    }
}
