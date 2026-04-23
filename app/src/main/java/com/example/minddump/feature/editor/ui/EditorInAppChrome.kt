package com.example.minddump.feature.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.minddump.R
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleTypesForSelection
import com.example.minddump.feature.capsule.ui.theme.capsuleSwatchIconTint
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeHintLabel
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeInputLeadingA11y
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val EditorTopBarBrown = Color(0xFF5D4D43)
private val EditorTopBarOnBrown = Color(0xFFF2F0EC)
private val EditorMetaBarBg = Color(0xFFF8F5F0)
private val EditorMetaMuted = Color(0xFF9E9E9E)
private val EditorRtfBadgeBg = Color(0xFFE8D5B5)
private val EditorRtfBadgeOn = Color(0xFF4A3B33)

@Composable
fun EditorInAppChromeBars(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    onPickImages: (() -> Unit)?,
    onDoneClick: () -> Unit,
    isSaving: Boolean,
    canUseImagePick: Boolean,
    onVoiceToggle: () -> Unit,
    voiceAvailable: Boolean,
    isVoiceListening: Boolean,
    selectedCapsuleType: String,
    onCapsuleTypeSelected: (String) -> Unit,
    recordMetaUpdatedAtMs: Long,
    draftCharCount: Int,
    isStarred: Boolean,
    onStarToggle: () -> Unit,
    /** Note mode only: show 编辑 / 预览 switch for the Markdown body. */
    showMarkdownModeToggle: Boolean = false,
    isMarkdownPreview: Boolean = false,
    onMarkdownPreviewChange: (Boolean) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        EditorInAppTopBar(
            onNavigateBack = onNavigateBack,
            onPickImages = onPickImages,
            onDoneClick = onDoneClick,
            isSaving = isSaving,
            canUseImagePick = canUseImagePick,
        )
        EditorRecordMetaBar(
            selectedCapsuleType = selectedCapsuleType,
            onCapsuleTypeSelected = onCapsuleTypeSelected,
            recordMetaUpdatedAtMs = recordMetaUpdatedAtMs,
            draftCharCount = draftCharCount,
            isStarred = isStarred,
            onStarToggle = onStarToggle,
            onVoiceToggle = onVoiceToggle,
            voiceAvailable = voiceAvailable,
            isVoiceListening = isVoiceListening,
            isSaving = isSaving,
            showMarkdownModeToggle = showMarkdownModeToggle,
            isMarkdownPreview = isMarkdownPreview,
            onMarkdownPreviewChange = onMarkdownPreviewChange,
        )
    }
}

@Composable
private fun EditorInAppTopBar(
    onNavigateBack: () -> Unit,
    onPickImages: (() -> Unit)?,
    onDoneClick: () -> Unit,
    isSaving: Boolean,
    canUseImagePick: Boolean,
) {
    val iconTint = EditorTopBarOnBrown
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = EditorTopBarBrown,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onNavigateBack,
                    enabled = !isSaving,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.editor_top_back_cd),
                        tint = iconTint,
                    )
                }
                IconButton(
                    onClick = { },
                    enabled = false,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.editor_top_undo_cd),
                        tint = iconTint.copy(alpha = 0.38f),
                    )
                }
                IconButton(
                    onClick = { },
                    enabled = false,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.editor_top_redo_cd),
                        tint = iconTint.copy(alpha = 0.38f),
                    )
                }
                Surface(
                    modifier = Modifier.padding(start = 4.dp),
                    color = EditorTopBarOnBrown.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.editor_top_ai_label),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = iconTint.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onPickImages != null) {
                    IconButton(
                        onClick = { if (canUseImagePick && !isSaving) onPickImages() },
                        enabled = canUseImagePick && !isSaving,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = stringResource(R.string.editor_top_insert_image_cd),
                            tint = if (canUseImagePick && !isSaving) iconTint else iconTint.copy(alpha = 0.38f),
                        )
                    }
                }
                IconButton(
                    onClick = onDoneClick,
                    enabled = !isSaving,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.editor_top_done_cd),
                        tint = iconTint,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorRecordMetaBar(
    selectedCapsuleType: String,
    onCapsuleTypeSelected: (String) -> Unit,
    recordMetaUpdatedAtMs: Long,
    draftCharCount: Int,
    isStarred: Boolean,
    onStarToggle: () -> Unit,
    onVoiceToggle: () -> Unit,
    voiceAvailable: Boolean,
    isVoiceListening: Boolean,
    isSaving: Boolean,
    showMarkdownModeToggle: Boolean,
    isMarkdownPreview: Boolean,
    onMarkdownPreviewChange: (Boolean) -> Unit,
) {
    var typeMenuExpanded by remember { mutableStateOf(false) }
    val typeStatusContentDescription = capsuleTypeInputLeadingA11y(selectedCapsuleType)
    val zone = remember { ZoneId.systemDefault() }
    val todayWord = stringResource(R.string.capsule_list_header_today)
    val timeCountDisplay = remember(recordMetaUpdatedAtMs, draftCharCount, zone, todayWord) {
        formatEditorRecordMetaLine(
            updatedAtMs = recordMetaUpdatedAtMs,
            charCount = draftCharCount,
            zone = zone,
            todayLabel = todayWord,
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = EditorMetaBarBg,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box {
                Box(
                    modifier = Modifier
                        .semantics { contentDescription = typeStatusContentDescription }
                        .clickable { typeMenuExpanded = true },
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, EditorMetaMuted.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EditorCapsuleTypeStatusSwatch(type = selectedCapsuleType)
                            Icon(
                                imageVector = Icons.Filled.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = EditorMetaMuted,
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = typeMenuExpanded,
                    onDismissRequest = { typeMenuExpanded = false },
                ) {
                    CapsuleTypesForSelection.forEach { typeKey ->
                        DropdownMenuItem(
                            text = {
                                Text(capsuleTypeHintLabel(typeKey))
                            },
                            onClick = {
                                typeMenuExpanded = false
                                onCapsuleTypeSelected(typeKey)
                            },
                            leadingIcon = {
                                EditorCapsuleTypeStatusSwatch(type = typeKey, size = 20.dp)
                            },
                        )
                    }
                }
            }
            Text(
                text = timeCountDisplay,
                fontSize = 12.sp,
                color = EditorMetaMuted,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onStarToggle) {
                    Icon(
                        imageVector = if (isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = stringResource(R.string.editor_meta_star_cd),
                        tint = EditorMetaMuted,
                    )
                }
                if (showMarkdownModeToggle) {
                    EditorMarkdownModeDropdown(
                        isPreview = isMarkdownPreview,
                        onPreviewSelected = onMarkdownPreviewChange,
                    )
                }
                IconButton(
                    onClick = onVoiceToggle,
                    enabled = voiceAvailable && !isSaving,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = stringResource(R.string.capsule_voice_cd),
                        tint = when {
                            !voiceAvailable || isSaving -> EditorMetaMuted.copy(alpha = 0.38f)
                            isVoiceListening -> CapsuleUiColorTokens.State.Recording
                            else -> EditorMetaMuted
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorMarkdownModeDropdown(
    isPreview: Boolean,
    onPreviewSelected: (Boolean) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val editLabel = stringResource(R.string.editor_mode_edit)
    val previewLabel = stringResource(R.string.editor_mode_preview)
    val currentLabel = if (isPreview) previewLabel else editLabel
    val triggerCd = stringResource(R.string.editor_markdown_mode_cd)
    Box {
        Box(
            modifier = Modifier
                .semantics { contentDescription = triggerCd }
                .clickable { expanded = true },
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, EditorMetaMuted.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = currentLabel,
                        fontSize = 12.sp,
                        color = EditorRtfBadgeOn,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = EditorMetaMuted,
                    )
                }
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(editLabel) },
                onClick = {
                    expanded = false
                    onPreviewSelected(false)
                },
            )
            DropdownMenuItem(
                text = { Text(previewLabel) },
                onClick = {
                    expanded = false
                    onPreviewSelected(true)
                },
            )
        }
    }
}

@Composable
private fun EditorCapsuleTypeStatusSwatch(
    type: String,
    size: Dp = 22.dp,
) {
    val iconInSwatch = size * 0.5f
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(capsuleTypeColor(type)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = capsuleTypeIcon(type),
            contentDescription = null,
            modifier = Modifier.size(iconInSwatch),
            tint = capsuleSwatchIconTint(type),
        )
    }
}

private fun formatEditorRecordMetaLine(
    updatedAtMs: Long,
    charCount: Int,
    zone: ZoneId,
    todayLabel: String,
): String {
    val instant = Instant.ofEpochMilli(updatedAtMs)
    val local = instant.atZone(zone).toLocalDateTime()
    val day = local.toLocalDate()
    val today = LocalDate.now(zone)
    val timePart = if (day == today) {
        val hm = DateTimeFormatter.ofPattern("HH:mm").format(local)
        "$todayLabel $hm".trim()
    } else {
        DateTimeFormatter.ofPattern("MM-dd HH:mm").format(local)
    }
    return "$timePart | $charCount"
}
