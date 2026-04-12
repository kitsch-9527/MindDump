package com.example.minddump.feature.flashnote.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.ui.components.CapsuleColorPickerRow
import com.example.minddump.feature.capsule.ui.components.CapsuleInputBar
import com.example.minddump.feature.capsule.ui.components.CapsuleRecordButton
import com.example.minddump.feature.capsule.ui.components.CapsuleRecordButtonState
import com.example.minddump.feature.capsule.ui.components.CapsuleCard
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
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
    primaryButtonLabel: String,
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
    onScheduleReminderAt: ((Long) -> Unit)? = null,
    onCancel: () -> Unit,
    onSaveClick: () -> Unit,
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
                primaryButtonLabel = primaryButtonLabel,
                isSaving = isSaving,
                errorMessage = errorMessage,
                editorMode = editorMode,
                isOverlay = isOverlay,
                pureEditMode = pureEditMode,
                onPureEditModeChange = onPureEditModeChange,
                capsuleQuickInput = capsuleQuickInput,
                reminders = reminders,
                onScheduleReminderAt = onScheduleReminderAt,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                textFieldExpandsInColumn = true,
                onCancel = onCancel,
                onSave = onSaveClick,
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
                primaryButtonLabel = primaryButtonLabel,
                isSaving = isSaving,
                errorMessage = errorMessage,
                editorMode = editorMode,
                isOverlay = true,
                pureEditMode = pureEditMode,
                onPureEditModeChange = onPureEditModeChange,
                capsuleQuickInput = capsuleQuickInput,
                reminders = reminders,
                onScheduleReminderAt = onScheduleReminderAt,
                modifier = Modifier,
                textFieldExpandsInColumn = false,
                textFieldModifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 280.dp),
                onCancel = onCancel,
                onSave = onSaveClick,
            )
        }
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
    primaryButtonLabel: String,
    isSaving: Boolean,
    errorMessage: String?,
    editorMode: String,
    isOverlay: Boolean,
    pureEditMode: Boolean,
    onPureEditModeChange: ((Boolean) -> Unit)?,
    capsuleQuickInput: CapsuleQuickInputUi?,
    reminders: List<ReminderListUi>,
    onScheduleReminderAt: ((Long) -> Unit)?,
    modifier: Modifier,
    textFieldExpandsInColumn: Boolean,
    textFieldModifier: Modifier = Modifier.fillMaxWidth(),
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val activity = LocalContext.current as? ComponentActivity
    val reminderDateFormat = rememberFlashNoteReminderDateFormat()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (isOverlay && onPureEditModeChange != null) {
            if (pureEditMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { onPureEditModeChange(false) },
                        enabled = !isSaving,
                    ) {
                        Text(stringResource(R.string.flash_note_pure_edit_exit))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.flash_note_pure_edit_hint),
                        style = CapsuleUiTextStyleTokens.capsuleMeta(),
                        color = CapsuleUiColorTokens.textSecondary(),
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    TextButton(
                        onClick = { onPureEditModeChange(true) },
                        enabled = !isSaving,
                    ) {
                        Text(stringResource(R.string.flash_note_pure_edit_enter))
                    }
                }
            }
        }
        if (!pureEditMode || !isOverlay) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        val selectedCapsuleType = capsuleQuickInput?.selectedType
        capsuleQuickInput?.let { q ->
            CapsuleQuickInputRow(
                selectedType = q.selectedType,
                onTypeChange = q.onTypeChange,
                isVoiceListening = q.isVoiceListening,
                voiceAvailable = q.voiceAvailable,
                onVoiceToggle = q.onVoiceToggle,
                onOpenVoiceSettings = q.onOpenVoiceSettings,
                isSaving = isSaving,
                voiceControlsVisible = !pureEditMode || !isOverlay,
            )
        }
        if (!isOverlay && onScheduleReminderAt != null) {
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
                    if (reminders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.capsule_detail_reminder_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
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
                    if (activity != null) {
                        OutlinedButton(
                            onClick = {
                                openFlashNoteReminderDateTimePicker(activity) { millis ->
                                    onScheduleReminderAt(millis)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isSaving,
                        ) {
                            Text(stringResource(R.string.reminder_set))
                        }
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel, enabled = !isSaving) {
                Text(stringResource(R.string.flash_note_cancel))
            }
            Spacer(modifier = Modifier.size(8.dp))
            Button(
                onClick = onSave,
                enabled = !isSaving,
                modifier = Modifier.widthIn(min = 96.dp),
            ) {
                Text(primaryButtonLabel)
            }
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
    isSaving: Boolean,
    voiceControlsVisible: Boolean = true,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (voiceControlsVisible) Arrangement.SpaceBetween else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CapsuleColorPickerRow(
                selectedType = selectedType,
                onTypeChange = onTypeChange,
                enabled = !isVoiceListening && !isSaving,
                modifier = Modifier
                    .then(if (voiceControlsVisible) Modifier.weight(1f) else Modifier.fillMaxWidth())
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
    }
}

@Composable
private fun rememberFlashNoteReminderDateFormat(): SimpleDateFormat {
    return remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    }
}
