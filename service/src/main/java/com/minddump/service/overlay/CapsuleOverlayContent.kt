package com.minddump.service.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.editor.CapsuleTypeDelegate
import com.minddump.core.editor.MediaDelegate
import com.minddump.core.editor.VoiceDelegate

/** Capsule type display name pairs: (type, label). */
private val CAPSULE_TYPE_OPTIONS = listOf(
    CapsuleTypeValues.BLUE to "闪念",
    CapsuleTypeValues.RED to "待办",
    CapsuleTypeValues.YELLOW to "灵感",
    CapsuleTypeValues.GREEN to "聊天",
    CapsuleTypeValues.ORANGE to "笔记",
)

@Composable
fun CapsuleOverlayContent(
    state: CapsuleOverlayUiState,
    onNoteChange: (TextFieldValue) -> Unit,
    capsuleTypeDelegate: CapsuleTypeDelegate,
    todoRows: List<com.minddump.core.editor.TodoRow> = emptyList(),
    onTodoTextChange: (Int, String) -> Unit = { _, _ -> },
    onTodoToggle: (Int) -> Unit = {},
    onTodoRemove: (Int) -> Unit = {},
    onAddTodo: () -> Unit = {},
    mediaDelegate: MediaDelegate?,
    voiceDelegate: VoiceDelegate?,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val isTodoMode = capsuleTypeDelegate.selected == CapsuleTypeValues.ORANGE
    val sheetMaxHeight = with(LocalConfiguration.current) {
        (screenHeightDp * 0.6f).dp
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = sheetMaxHeight),
        ) {
            // Scrollable content — shrinks when keyboard opens
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Type picker row
                TypePickerRow(
                    options = CAPSULE_TYPE_OPTIONS,
                    selected = capsuleTypeDelegate.selected,
                    enabled = !state.isSaving,
                    onSelect = { capsuleTypeDelegate.onSelect(it) },
                )

                // Text input (always shown) — TextFieldValue for selection-aware formatting
                OutlinedTextField(
                    value = state.noteText,
                    onValueChange = onNoteChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 200.dp),
                    enabled = !state.isSaving,
                    placeholder = { Text("输入内容...") },
                    isError = state.errorMessage != null,
                    supportingText = state.errorMessage?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    keyboardActions = KeyboardActions(),
                )

                // Todo section (only when ORANGE type)
                if (isTodoMode && todoRows.isNotEmpty()) {
                    TodoSection(
                        rows = todoRows,
                        enabled = !state.isSaving,
                        onTextChange = onTodoTextChange,
                        onToggle = onTodoToggle,
                        onRemove = onTodoRemove,
                        onAdd = onAddTodo,
                    )
                }

                // Media preview row (when mediaDelegate available and NOT todo mode)
                if (!isTodoMode && mediaDelegate != null && mediaDelegate.items.isNotEmpty()) {
                    MediaPreviewRow(
                        items = mediaDelegate.items,
                        onRemove = { index -> mediaDelegate.onRemove(index) },
                    )
                }

                // Saving / error status
                if (state.isSaving) {
                    Text(
                        text = "处理中...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Fixed bottom bar — stays visible above keyboard
            FormattingToolbarRow(
                onBold = { onNoteChange(state.togglebold()) },
                onUnorderedList = { onNoteChange(state.insertUnorderedList()) },
                onOrderedList = { onNoteChange(state.insertOrderedList()) },
                enabled = !state.isSaving,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            ActionButtonsRow(
                hasMedia = mediaDelegate != null,
                isVoiceAvailable = voiceDelegate != null,
                isVoiceRecording = voiceDelegate?.isRecording == true,
                isSaving = state.isSaving,
                hasContent = state.noteText.text.isNotBlank() ||
                    todoRows.any { it.text.isNotBlank() },
                onMediaPick = { mediaDelegate?.onPickImages() },
                onMediaCamera = { mediaDelegate?.onTakePicture() },
                onVoice = { voiceDelegate?.onToggle() },
                onCancel = onCancel,
                onSave = onSave,
            )
        }
    }
}

// ===== Sub-composables =====

@Composable
private fun FormattingToolbarRow(
    onBold: () -> Unit,
    onUnorderedList: () -> Unit,
    onOrderedList: () -> Unit,
    enabled: Boolean,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBold,
            enabled = enabled,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                Icons.Filled.FormatBold,
                contentDescription = "粗体",
                tint = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
        }
        IconButton(
            onClick = onUnorderedList,
            enabled = enabled,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.FormatListBulleted,
                contentDescription = "无序列表",
                tint = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
        }
        IconButton(
            onClick = onOrderedList,
            enabled = enabled,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                Icons.Filled.FormatListNumbered,
                contentDescription = "有序列表",
                tint = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
        }
    }
}

@Composable
private fun TypePickerRow(
    options: List<Pair<String, String>>,
    selected: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { (type, label) ->
            FilterChip(
                selected = selected == type,
                onClick = { onSelect(type) },
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                enabled = enabled,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@Composable
private fun TodoSection(
    rows: List<com.minddump.core.editor.TodoRow>,
    enabled: Boolean,
    onTextChange: (Int, String) -> Unit,
    onToggle: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "待办事项",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        rows.forEachIndexed { index, row ->
            TodoRowItem(
                row = row,
                index = index,
                enabled = enabled,
                onTextChange = { onTextChange(index, it) },
                onToggle = { onToggle(index) },
                onRemove = { onRemove(index) },
            )
        }
        TextButton(
            onClick = onAdd,
            enabled = enabled,
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("添加待办")
        }
    }
}

@Composable
private fun TodoRowItem(
    row: com.minddump.core.editor.TodoRow,
    index: Int,
    enabled: Boolean,
    onTextChange: (String) -> Unit,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Checkbox(
            checked = row.isDone,
            onCheckedChange = { onToggle() },
            enabled = enabled,
        )
        OutlinedTextField(
            value = row.text,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f),
            enabled = enabled,
            singleLine = true,
            textStyle = if (row.isDone) {
                MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = TextDecoration.LineThrough,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
            } else {
                MaterialTheme.typography.bodyMedium
            },
        )
        if (enabled) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, contentDescription = "删除", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MediaPreviewRow(
    items: List<com.minddump.core.editor.NoteImage>,
    onRemove: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { index, image ->
            Box {
                androidx.compose.foundation.Image(
                    painter = rememberAsyncImagePainter(
                        ImageRequest.Builder(LocalContext.current)
                            .data(image.uri)
                            .crossfade(true)
                            .build(),
                    ),
                    contentDescription = null,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.small),
                    contentScale = ContentScale.Crop,
                )
                IconButton(
                    onClick = { onRemove(index) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            CircleShape,
                        ),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "移除", modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun ActionButtonsRow(
    hasMedia: Boolean,
    isVoiceAvailable: Boolean,
    isVoiceRecording: Boolean,
    isSaving: Boolean,
    hasContent: Boolean,
    onMediaPick: () -> Unit,
    onMediaCamera: () -> Unit,
    onVoice: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Media attachment buttons
        if (hasMedia) {
            IconButton(onClick = onMediaPick, enabled = !isSaving) {
                Icon(Icons.Default.Image, contentDescription = "图片")
            }
            IconButton(onClick = onMediaCamera, enabled = !isSaving) {
                Icon(Icons.Default.CameraAlt, contentDescription = "拍照")
            }
        }

        // Voice recording button
        if (isVoiceAvailable) {
            IconButton(onClick = onVoice, enabled = !isSaving) {
                Icon(
                    Icons.Default.Mic,
                    contentDescription = if (isVoiceRecording) "停止录音" else "录音",
                    tint = if (isVoiceRecording) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Cancel
        OutlinedButton(onClick = onCancel, enabled = !isSaving) {
            Text("取消")
        }

        // Save
        Button(
            onClick = onSave,
            enabled = !isSaving && hasContent,
            modifier = Modifier.widthIn(min = 80.dp),
        ) {
            Text("保存")
        }
    }
}
