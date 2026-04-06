package com.example.minddump.feature.flashnote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun FlashNoteScreen(
    titleText: String,
    sourceLabel: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    primaryButtonLabel: String,
    isSaving: Boolean,
    errorMessage: String?,
    isOverlay: Boolean = false,
    onCancel: () -> Unit,
    onSaveClick: () -> Unit
) {
    if (!isOverlay) {
        Surface(modifier = Modifier.fillMaxSize()) {
            FlashNoteContent(
                titleText = titleText,
                sourceLabel = sourceLabel,
                note = draft,
                onNoteChange = onDraftChange,
                primaryButtonLabel = primaryButtonLabel,
                isSaving = isSaving,
                errorMessage = errorMessage,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                textFieldExpandsInColumn = true,
                onCancel = onCancel,
                onSave = onSaveClick
            )
        }
        return
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopEnd
    ) {
        Surface(
            modifier = Modifier
                .padding(top = 48.dp)
                .padding(horizontal = 12.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp
        ) {
            FlashNoteContent(
                titleText = titleText,
                sourceLabel = sourceLabel,
                note = draft,
                onNoteChange = onDraftChange,
                primaryButtonLabel = primaryButtonLabel,
                isSaving = isSaving,
                errorMessage = errorMessage,
                modifier = Modifier.padding(16.dp),
                textFieldExpandsInColumn = false,
                textFieldModifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 280.dp),
                onCancel = onCancel,
                onSave = onSaveClick
            )
        }
    }
}

@Composable
private fun FlashNoteContent(
    titleText: String,
    sourceLabel: String,
    note: String,
    onNoteChange: (String) -> Unit,
    primaryButtonLabel: String,
    isSaving: Boolean,
    errorMessage: String?,
    modifier: Modifier,
    textFieldExpandsInColumn: Boolean,
    textFieldModifier: Modifier = Modifier.fillMaxWidth(),
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = titleText,
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "来源: $sourceLabel",
            style = MaterialTheme.typography.bodySmall
        )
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
            label = { Text("输入闪念内容") },
            isError = errorMessage != null,
            supportingText = errorMessage?.let { { Text(it) } }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel, enabled = !isSaving) {
                Text("取消")
            }
            Button(
                onClick = onSave,
                enabled = !isSaving,
                modifier = Modifier.widthIn(min = 96.dp)
            ) {
                Text(primaryButtonLabel)
            }
        }
    }
}
