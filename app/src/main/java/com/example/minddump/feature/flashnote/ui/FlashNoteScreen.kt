package com.example.minddump.feature.flashnote.ui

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.ui.components.CapsuleColorPickerRow
import com.example.minddump.feature.capsule.ui.components.CapsuleInputBar
import com.example.minddump.feature.capsule.ui.components.CapsuleRecordButton
import com.example.minddump.feature.capsule.ui.components.CapsuleRecordButtonState
import com.example.minddump.feature.capsule.ui.components.CapsuleCard
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTextStyleTokens
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeInputLeadingA11y

@Composable
fun FlashNoteScreen(
    titleText: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    primaryButtonLabel: String,
    isSaving: Boolean,
    errorMessage: String?,
    isOverlay: Boolean = false,
    capsuleQuickInput: CapsuleQuickInputUi? = null,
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
                primaryButtonLabel = primaryButtonLabel,
                isSaving = isSaving,
                errorMessage = errorMessage,
                capsuleQuickInput = capsuleQuickInput,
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
                primaryButtonLabel = primaryButtonLabel,
                isSaving = isSaving,
                errorMessage = errorMessage,
                capsuleQuickInput = capsuleQuickInput,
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
    primaryButtonLabel: String,
    isSaving: Boolean,
    errorMessage: String?,
    capsuleQuickInput: CapsuleQuickInputUi?,
    modifier: Modifier,
    textFieldExpandsInColumn: Boolean,
    textFieldModifier: Modifier = Modifier.fillMaxWidth(),
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = titleText,
            style = MaterialTheme.typography.titleLarge,
        )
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
            )
        }
        val accent = selectedCapsuleType?.let { capsuleTypeColor(it) }
        CapsuleInputBar(
            value = note,
            onValueChange = onNoteChange,
            label = stringResource(R.string.flash_note_input_label),
            modifier = if (textFieldExpandsInColumn) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp)
            } else {
                textFieldModifier
            },
            enabled = !isSaving,
            minLines = if (textFieldExpandsInColumn) 4 else 5,
            leadingIcon = selectedCapsuleType?.let { t ->
                {
                    Icon(
                        imageVector = capsuleTypeIcon(t),
                        contentDescription = capsuleTypeInputLeadingA11y(t),
                        tint = capsuleTypeColor(t),
                    )
                }
            },
            accentColor = accent ?: CapsuleUiColorTokens.borderFocus(),
            isError = errorMessage != null,
            supportingText = errorMessage?.let { { Text(it) } },
        )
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
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CapsuleColorPickerRow(
                selectedType = selectedType,
                onTypeChange = onTypeChange,
                enabled = !isVoiceListening && !isSaving,
                modifier = Modifier.widthIn(min = 220.dp),
                circleSize = 32.dp,
            )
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
        if (isVoiceListening) {
            Text(
                text = stringResource(R.string.capsule_voice_listening),
                style = CapsuleUiTextStyleTokens.capsuleMeta(),
                color = CapsuleUiColorTokens.State.Recording,
            )
        } else if (!voiceAvailable) {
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
