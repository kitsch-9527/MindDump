package com.example.minddump.feature.editor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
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
import androidx.compose.ui.draw.alpha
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
import com.example.minddump.feature.capsule.ui.theme.HomeStyleAlpha
import com.example.minddump.feature.capsule.ui.theme.HomeStyleTopBarContainerArgb
import com.example.minddump.feature.capsule.ui.theme.capsuleSwatchIconTint
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeHintLabel
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeInputLeadingA11y
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Status bar ARGB for in-app editor; same source as [HomeStyleTopBarContainerArgb] / [CapsuleUiColorTokens.topBarBackground]. */
internal val EditorTopBarBrownArgb: Int
    get() = HomeStyleTopBarContainerArgb

private val EditorMetaChipShape = RoundedCornerShape(10.dp)

@Composable
private fun EditorMetaChipSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = EditorMetaChipShape,
        color = CapsuleUiColorTokens.surfaceMetaChip(),
        border = BorderStroke(1.dp, CapsuleUiColorTokens.borderSubtle()),
    ) {
        content()
    }
}

@Composable
fun EditorInAppChromeBars(
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    onPickImages: (() -> Unit)?,
    onExportNote: (() -> Unit)?,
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
    /** Note mode only: show 编辑 / 预览 switch for the Markdown body. */
    showMarkdownModeToggle: Boolean = false,
    isMarkdownPreview: Boolean = false,
    onMarkdownPreviewChange: (Boolean) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth()) {
        EditorInAppTopBar(
            onNavigateBack = onNavigateBack,
            onPickImages = onPickImages,
            onExportNote = onExportNote,
            onDoneClick = onDoneClick,
            isSaving = isSaving,
            canUseImagePick = canUseImagePick,
        )
        EditorRecordMetaBar(
            selectedCapsuleType = selectedCapsuleType,
            onCapsuleTypeSelected = onCapsuleTypeSelected,
            recordMetaUpdatedAtMs = recordMetaUpdatedAtMs,
            draftCharCount = draftCharCount,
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
    onExportNote: (() -> Unit)?,
    onDoneClick: () -> Unit,
    isSaving: Boolean,
    canUseImagePick: Boolean,
) {
    val iconTint = CapsuleUiColorTokens.topBarForeground()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CapsuleUiColorTokens.topBarBackground(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(CapsuleUiColorTokens.topBarHairline()),
            )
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
                        tint = iconTint.copy(alpha = HomeStyleAlpha.disabledOnStrongContent),
                    )
                }
                IconButton(
                    onClick = { },
                    enabled = false,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.editor_top_redo_cd),
                        tint = iconTint.copy(alpha = HomeStyleAlpha.disabledOnStrongContent),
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
                            tint = if (canUseImagePick && !isSaving) {
                                iconTint
                            } else {
                                iconTint.copy(alpha = HomeStyleAlpha.disabledOnStrongContent)
                            },
                        )
                    }
                }
                if (onExportNote != null) {
                    IconButton(
                        onClick = { if (!isSaving) onExportNote() },
                        enabled = !isSaving,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.editor_top_export_cd),
                            tint = iconTint,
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
}

@Composable
private fun EditorRecordMetaBar(
    selectedCapsuleType: String,
    onCapsuleTypeSelected: (String) -> Unit,
    recordMetaUpdatedAtMs: Long,
    draftCharCount: Int,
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
        color = CapsuleUiColorTokens.surfaceInput(),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Box(
                    modifier = Modifier
                        .semantics { contentDescription = typeStatusContentDescription }
                        .clickable { typeMenuExpanded = true },
                ) {
                    EditorMetaChipSurface {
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
                                tint = CapsuleUiColorTokens.textSecondary(),
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = typeMenuExpanded,
                    onDismissRequest = { typeMenuExpanded = false },
                    shape = EditorMetaChipShape,
                    containerColor = CapsuleUiColorTokens.backgroundCanvas(),
                    tonalElevation = 0.dp,
                    shadowElevation = 2.dp,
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
                            colors = MenuDefaults.itemColors(
                                textColor = CapsuleUiColorTokens.textPrimary(),
                                leadingIconColor = CapsuleUiColorTokens.textPrimary(),
                            ),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = timeCountDisplay,
                    fontSize = 12.sp,
                    color = CapsuleUiColorTokens.textSecondary(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showMarkdownModeToggle) {
                    EditorMarkdownModeToggle(
                        isPreview = isMarkdownPreview,
                        onPreviewSelected = onMarkdownPreviewChange,
                    )
                }
                val micEnabled = voiceAvailable && !isSaving
                val micTint = when {
                    !micEnabled -> CapsuleUiColorTokens.textSecondary()
                        .copy(alpha = HomeStyleAlpha.disabledOnStrongContent)
                    isVoiceListening -> CapsuleUiColorTokens.State.Recording
                    else -> CapsuleUiColorTokens.textSecondary()
                }
                val micCd = stringResource(R.string.capsule_voice_cd)
                EditorMetaChipSurface(
                    modifier = Modifier
                        .clip(EditorMetaChipShape)
                        .clickable(enabled = micEnabled, onClick = onVoiceToggle)
                        .semantics { contentDescription = micCd }
                        .alpha(if (micEnabled) 1f else 0.72f),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = micTint,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorMarkdownModeToggle(
    isPreview: Boolean,
    onPreviewSelected: (Boolean) -> Unit,
) {
    val editLabel = stringResource(R.string.editor_mode_edit)
    val previewLabel = stringResource(R.string.editor_mode_preview)
    val currentLabel = if (isPreview) previewLabel else editLabel
    val triggerCd = stringResource(R.string.editor_markdown_mode_cd)
    val contentDescription = "$triggerCd，$currentLabel"
    Box(
        modifier = Modifier
            .semantics { this.contentDescription = contentDescription }
            .clickable { onPreviewSelected(!isPreview) },
    ) {
        EditorMetaChipSurface {
            Text(
                text = currentLabel,
                fontSize = 12.sp,
                color = CapsuleUiColorTokens.textPrimary(),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
