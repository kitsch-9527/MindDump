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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.ui.components.CapsuleColorPickerRow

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
        Surface(
            modifier = Modifier
                .padding(top = 48.dp)
                .padding(horizontal = 12.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
        ) {
            FlashNoteContent(
                titleText = titleText,
                note = draft,
                onNoteChange = onDraftChange,
                primaryButtonLabel = primaryButtonLabel,
                isSaving = isSaving,
                errorMessage = errorMessage,
                capsuleQuickInput = capsuleQuickInput,
                modifier = Modifier.padding(16.dp),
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
        capsuleQuickInput?.let { q ->
            CapsuleQuickInputRow(
                selectedType = q.selectedType,
                onTypeChange = q.onTypeChange,
                isVoiceListening = q.isVoiceListening,
                voiceAvailable = q.voiceAvailable,
                onVoiceToggle = q.onVoiceToggle,
            )
        }
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChange,
            modifier = if (textFieldExpandsInColumn) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                textFieldModifier
            },
            enabled = !isSaving,
            label = { Text(stringResource(R.string.flash_note_input_label)) },
            isError = errorMessage != null,
            supportingText = errorMessage?.let { { Text(it) } },
        )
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
) {
    val rowCd = stringResource(R.string.capsule_color_row_cd)
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = rowCd },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CapsuleColorPickerRow(
                selectedType = selectedType,
                onTypeChange = onTypeChange,
                enabled = !isVoiceListening,
                modifier = Modifier.weight(1f),
                circleSize = 32.dp,
            )
            IconButton(
                onClick = onVoiceToggle,
                enabled = voiceAvailable || isVoiceListening,
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.capsule_voice_cd),
                )
            }
        }
        if (isVoiceListening) {
            Text(
                text = stringResource(R.string.capsule_voice_listening),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
