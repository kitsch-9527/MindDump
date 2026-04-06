package com.example.minddump.feature.flashnote.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun FlashNoteScreen(
    sourceLabel: String,
    isOverlay: Boolean = false,
    onCancel: () -> Unit,
    onSave: (String) -> Unit
) {
    val note = remember { mutableStateOf("") }
    if (!isOverlay) {
        Surface(modifier = Modifier.fillMaxSize()) {
            FlashNoteContent(
                sourceLabel = sourceLabel,
                note = note.value,
                onNoteChange = { note.value = it },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                textFieldExpandsInColumn = true,
                onCancel = onCancel,
                onSave = { onSave(note.value) }
            )
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 560.dp),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp
        ) {
            FlashNoteContent(
                sourceLabel = sourceLabel,
                note = note.value,
                onNoteChange = { note.value = it },
                modifier = Modifier.padding(16.dp),
                textFieldExpandsInColumn = false,
                textFieldModifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 280.dp),
                onCancel = onCancel,
                onSave = { onSave(note.value) }
            )
        }
    }
}

@Composable
private fun FlashNoteContent(
    sourceLabel: String,
    note: String,
    onNoteChange: (String) -> Unit,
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
            text = "快速记录",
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
            label = { Text("输入闪念内容") }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) {
                Text("取消")
            }
            Button(
                onClick = onSave,
                modifier = Modifier.widthIn(min = 96.dp)
            ) {
                Text("保存")
            }
        }
    }
}
