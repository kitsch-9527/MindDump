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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.minddump.core.data.local.CapsuleType
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.PathEffect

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
    voiceWaveform: FloatArray = FloatArray(0),
    onMediaPick: (() -> Unit)?,
    onMediaCamera: (() -> Unit)?,
    errorMessage: String?,
    isCompact: Boolean = false,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val isTodoMode = selectedCapsuleType == CapsuleType.TODO.name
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
                        .heightIn(min = 72.dp, max = if (isCompact) 160.dp else 200.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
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

            // Voice waveform bar (only when recording)
            if (isVoiceRecording && voiceWaveform.isNotEmpty()) {
                VoiceWaveformBar(
                    samples = voiceWaveform,
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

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

// ===== Voice waveform bar =====

/**
 * Renders a waveform visualization using the provided PCM sample array.
 * Samples are normalized to [-1, 1] and drawn as a filled waveform path.
 */
@Composable
private fun VoiceWaveformBar(
    samples: FloatArray,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant

    Canvas(modifier = modifier.background(surfaceVariant, RoundedCornerShape(8.dp))) {
        if (samples.isEmpty()) return@Canvas

        val w = size.width
        val h = size.height
        val midY = h / 2f
        val barCount = samples.size.coerceIn(1, (w / 3f).toInt())
        val step = samples.size / barCount
        val strokeWidth = (w / barCount) * 0.6f

        val path = Path()
        var first = true

        for (i in 0 until barCount) {
            val idx = (i * step).coerceAtMost(samples.size - 1)
            val v = samples[idx].coerceIn(-1f, 1f)
            val barHeight = (kotlin.math.abs(v) * (h * 0.8f)).coerceAtLeast(1f)
            val x = i * (w / barCount) + strokeWidth / 2f
            val topY = midY - barHeight / 2f
            val bottomY = midY + barHeight / 2f

            if (first) {
                path.moveTo(x, topY)
                first = false
            } else {
                path.lineTo(x, topY)
            }
            path.lineTo(x, bottomY)
        }

        drawPath(
            path = path,
            color = primary,
            style = Stroke(width = strokeWidth.coerceAtLeast(1f), cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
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
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Image pick
        if (hasMedia) {
            IconButton(
                onClick = onMediaPick,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Icon(
                    Icons.Outlined.Image,
                    contentDescription = "相册",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Camera
        if (hasMedia) {
            IconButton(
                onClick = onMediaCamera,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Icon(
                    Icons.Outlined.CameraAlt,
                    contentDescription = "拍照",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Voice
        if (isVoiceAvailable) {
            IconButton(
                onClick = onVoice,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isVoiceRecording) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
            ) {
                Icon(
                    Icons.Outlined.Mic,
                    contentDescription = if (isVoiceRecording) "停止录音" else "录音",
                    modifier = Modifier.size(18.dp),
                    tint = if (isVoiceRecording) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Cancel (text only)
        TextButton(onClick = onCancel) {
            Text(
                "取消",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Save (paper plane)
        val saveEnabled = hasContent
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
            Icon(
                Icons.AutoMirrored.Filled.Send,
                contentDescription = "保存",
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}
