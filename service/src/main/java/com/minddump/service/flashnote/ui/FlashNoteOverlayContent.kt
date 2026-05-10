package com.minddump.service.flashnote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.editor.TodoRow

private val CAPSULE_TYPE_OPTIONS = listOf(
    CapsuleTypeValues.BLUE to "闪念",
    CapsuleTypeValues.RED to "待办",
    CapsuleTypeValues.YELLOW to "灵感",
    CapsuleTypeValues.GREEN to "聊天",
    CapsuleTypeValues.ORANGE to "笔记",
)

@Composable
fun FlashNoteOverlayContent(
    noteText: String,
    onNoteChange: (String) -> Unit,
    selectedCapsuleType: String,
    onCapsuleTypeChange: (String) -> Unit,
    todoRows: List<FlashTodoEditorRow>,
    onTodoRowTextChange: (Long, String) -> Unit,
    onTodoRowToggle: (Long) -> Unit,
    onAddTodoRow: () -> Unit,
    mediaItems: List<FlashMediaEditorItem>,
    onRemoveMedia: (FlashMediaEditorItem) -> Unit,
    isVoiceAvailable: Boolean,
    isVoiceRecording: Boolean,
    onVoiceToggle: () -> Unit,
    onMediaPick: (() -> Unit)?,
    onMediaCamera: (() -> Unit)?,
    errorMessage: String?,
    isCompact: Boolean = false,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val isTodoMode = selectedCapsuleType == CapsuleTypeValues.ORANGE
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
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Capsule type picker
                TypePickerRow(
                    options = CAPSULE_TYPE_OPTIONS,
                    selected = selectedCapsuleType,
                    enabled = true,
                    onSelect = onCapsuleTypeChange,
                )

                // Text input (always visible)
                OutlinedTextField(
                    value = noteText,
                    onValueChange = onNoteChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = if (isCompact) 160.dp else 200.dp),
                    enabled = true,
                    placeholder = { Text("输入内容...") },
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    keyboardActions = KeyboardActions(),
                )

                // Todo section (ORANGE type)
                if (isTodoMode) {
                    TodoSection(
                        rows = todoRows,
                        enabled = true,
                        onTextChange = { rowId, text -> onTodoRowTextChange(rowId, text) },
                        onToggle = { rowId -> onTodoRowToggle(rowId) },
                        onAdd = { onAddTodoRow() },
                    )
                }

                // Media preview
                if (!isTodoMode && mediaItems.isNotEmpty()) {
                    MediaPreviewRow(
                        items = mediaItems,
                        onRemove = onRemoveMedia,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Formatting toolbar
            FormattingToolbarRow(
                onBold = { /* TextFieldValue not used; bold handled by TextView */ },
                onUnorderedList = { /* placeholder */ },
                onOrderedList = { /* placeholder */ },
                enabled = true,
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Action buttons
            ActionButtonsRow(
                hasMedia = onMediaPick != null,
                isVoiceAvailable = isVoiceAvailable,
                isVoiceRecording = isVoiceRecording,
                hasContent = noteText.isNotBlank() || todoRows.any { it.text.isNotBlank() },
                onMediaPick = onMediaPick ?: {},
                onMediaCamera = onMediaCamera ?: {},
                onVoice = onVoiceToggle,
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
        IconButton(onClick = onBold, enabled = enabled, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.FormatBold, contentDescription = "粗体",
                tint = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
        }
        IconButton(onClick = onUnorderedList, enabled = enabled, modifier = Modifier.size(36.dp)) {
            Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "无序列表",
                tint = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
        }
        IconButton(onClick = onOrderedList, enabled = enabled, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.FormatListNumbered, contentDescription = "有序列表",
                tint = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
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
                label = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall) },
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
    rows: List<FlashTodoEditorRow>,
    enabled: Boolean,
    onTextChange: (Long, String) -> Unit,
    onToggle: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("待办事项", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        rows.forEachIndexed { _, row ->
            TodoRowItem(row = row, enabled = enabled,
                onTextChange = { onTextChange(row.rowId, it) },
                onToggle = { onToggle(row.rowId) })
        }
        TextButton(onClick = onAdd, enabled = enabled) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("添加待办")
        }
    }
}

@Composable
private fun TodoRowItem(
    row: FlashTodoEditorRow,
    enabled: Boolean,
    onTextChange: (String) -> Unit,
    onToggle: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = row.isDone, onCheckedChange = { onToggle() }, enabled = enabled)
        OutlinedTextField(
            value = row.text, onValueChange = onTextChange,
            modifier = Modifier.weight(1f), enabled = enabled, singleLine = true,
            textStyle = if (row.isDone) MaterialTheme.typography.bodyMedium.copy(
                textDecoration = TextDecoration.LineThrough,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            ) else MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun MediaPreviewRow(
    items: List<FlashMediaEditorItem>,
    onRemove: (FlashMediaEditorItem) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { image ->
            Box {
                androidx.compose.foundation.Image(
                    painter = rememberAsyncImagePainter(
                        ImageRequest.Builder(LocalContext.current).data(image.uri).crossfade(true).build(),
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(72.dp).clip(MaterialTheme.shapes.small),
                    contentScale = ContentScale.Crop,
                )
                IconButton(
                    onClick = { onRemove(image) },
                    modifier = Modifier.align(Alignment.TopEnd).size(20.dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), CircleShape),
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
        if (hasMedia) {
            IconButton(onClick = onMediaPick, enabled = true) {
                Icon(Icons.Default.Image, contentDescription = "图片")
            }
            IconButton(onClick = onMediaCamera, enabled = true) {
                Icon(Icons.Default.CameraAlt, contentDescription = "拍照")
            }
        }
        if (isVoiceAvailable) {
            IconButton(onClick = onVoice, enabled = true) {
                Icon(Icons.Default.Mic, contentDescription = if (isVoiceRecording) "停止录音" else "录音",
                    tint = if (isVoiceRecording) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onCancel, enabled = true) { Text("取消") }
        Button(onClick = onSave, enabled = hasContent,
            modifier = Modifier.widthIn(min = 80.dp)) { Text("保存") }
    }
}
