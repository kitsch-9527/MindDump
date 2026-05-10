package com.minddump.service.overlay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minddump.core.data.local.CapsuleTypeValues

/** Capsule type display name pairs: (type, label). */
private val CAPSULE_TYPE_OPTIONS = listOf(
    CapsuleTypeValues.BLUE to "闪念",
    CapsuleTypeValues.RED to "待办",
    CapsuleTypeValues.YELLOW to "灵感",
    CapsuleTypeValues.GREEN to "聊天",
    CapsuleTypeValues.ORANGE to "笔记",
)

/**
 * Simplified capsule overlay content.
 * Single text input + type picker row + action buttons (save, voice, cancel).
 */
@Composable
fun CapsuleOverlayContent(
    state: CapsuleOverlayUiState,
    visibleProgress: Float,
    onNoteChange: (String) -> Unit,
    onCapsuleTypeChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onVoice: () -> Unit,
) {
    val slideProgress by animateFloatAsState(
        targetValue = visibleProgress,
        animationSpec = tween(durationMillis = 200),
        label = "capsuleSlide",
    )
    val density = LocalDensity.current
    val slidePx = with(density) { 56.dp.toPx() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = (1f - slideProgress) * slidePx
                alpha = slideProgress
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Type picker row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CAPSULE_TYPE_OPTIONS.forEach { (type, label) ->
                    FilterChip(
                        selected = state.selectedCapsuleType == type,
                        onClick = { onCapsuleTypeChange(type) },
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        enabled = !state.isSaving,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }

            // Text input
            OutlinedTextField(
                value = state.noteText,
                onValueChange = onNoteChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 240.dp),
                enabled = !state.isSaving,
                placeholder = { Text("输入内容...") },
                isError = state.errorMessage != null,
                supportingText = state.errorMessage?.let { msg -> { Text(msg) } },
            )

            // Error / saving status
            if (state.isSaving) {
                Text(
                    text = "处理中...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Action buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Voice recording button
                OutlinedButton(
                    onClick = onVoice,
                    enabled = !state.isSaving,
                ) {
                    Text("录音")
                }

                Spacer(modifier = Modifier.weight(1f))

                // Cancel button
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !state.isSaving,
                ) {
                    Text("取消")
                }

                // Save button
                Button(
                    onClick = onSave,
                    enabled = !state.isSaving && state.noteText.isNotBlank(),
                    modifier = Modifier.widthIn(min = 80.dp),
                ) {
                    Text("保存")
                }
            }
        }
    }
}
