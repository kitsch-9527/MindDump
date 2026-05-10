package com.minddump.service.overlay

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.editor.CapsuleTypeDelegate
import com.minddump.core.editor.MediaDelegate
import com.minddump.core.editor.VoiceDelegate

/** Capsule type display name pairs: (type, label). */
private val CAPSULE_TYPE_OPTIONS = listOf(
    CapsuleType.IMPORTANT.name to "重要",
    CapsuleType.TODO.name to "待办",
    CapsuleType.FLASH.name to "闪念",
    CapsuleType.CHAT.name to "聊天",
    CapsuleType.INSPIRATION.name to "灵感",
)

private val CAPSULE_DOT_COLORS = mapOf(
    CapsuleType.IMPORTANT.name to Color(CapsuleType.IMPORTANT.colorArgb),
    CapsuleType.TODO.name to Color(CapsuleType.TODO.colorArgb),
    CapsuleType.FLASH.name to Color(CapsuleType.FLASH.colorArgb),
    CapsuleType.CHAT.name to Color(CapsuleType.CHAT.colorArgb),
    CapsuleType.INSPIRATION.name to Color(CapsuleType.INSPIRATION.colorArgb),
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
    val isTodoMode = capsuleTypeDelegate.selected == CapsuleType.TODO.name
    val sheetMaxHeight = with(LocalConfiguration.current) {
        (screenHeightDp * 0.6f).dp
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)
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
                        .heightIn(min = 72.dp, max = 200.dp),
                    enabled = !state.isSaving,
                    placeholder = { Text("输入内容...") },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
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
private fun TypePickerRow(
    options: List<Pair<String, String>>,
    selected: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    val selectedLabel = options.find { it.first == selected }?.second ?: ""
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (type, _) ->
            val dotColor = CAPSULE_DOT_COLORS[type] ?: Color.Gray
            val isSelected = type == selected
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clickable(enabled = enabled) { onSelect(type) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(
                            width = if (isSelected) 3.dp else 2.dp,
                            color = dotColor.copy(alpha = if (isSelected) 1f else 0.3f),
                            shape = CircleShape,
                        ),
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = selectedLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasMedia) {
            IconButton(
                onClick = onMediaPick,
                enabled = !isSaving,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Icon(Icons.Outlined.Image, contentDescription = "相册",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(
                onClick = onMediaCamera,
                enabled = !isSaving,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = "拍照",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (isVoiceAvailable) {
            IconButton(
                onClick = onVoice,
                enabled = !isSaving,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isVoiceRecording) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
            ) {
                Icon(Icons.Outlined.Mic,
                    contentDescription = if (isVoiceRecording) "停止录音" else "录音",
                    modifier = Modifier.size(18.dp),
                    tint = if (isVoiceRecording) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        TextButton(onClick = onCancel, enabled = !isSaving) {
            Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        val saveEnabled = hasContent && !isSaving
        IconButton(
            onClick = onSave,
            enabled = saveEnabled,
            modifier = Modifier
                .size(40.dp)
                .background(
                    if (saveEnabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
                    CircleShape,
                ),
        ) {
            Icon(Icons.Outlined.Send, contentDescription = "保存",
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}
