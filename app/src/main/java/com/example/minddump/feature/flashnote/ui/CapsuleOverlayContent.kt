package com.example.minddump.feature.flashnote.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.ui.components.CapsuleCard
import com.example.minddump.feature.capsule.ui.components.CapsuleColorPickerRow
import com.example.minddump.feature.capsule.ui.components.CapsuleInputBar
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTextStyleTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTokens
import com.example.minddump.feature.capsule.ui.theme.HomeStyleAlpha
import com.example.minddump.feature.capsule.ui.theme.HomeStylePalette
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor

@Composable
fun CapsuleOverlayContent(
    state: CapsuleOverlayUiState,
    visibleProgress: Float,
    onNoteChange: (String) -> Unit,
    onCapsuleTypeChange: (String) -> Unit,
    onTodoRowTextChange: (Long, String) -> Unit,
    onTodoRowToggle: (Long) -> Unit,
    onAddTodoRow: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
) {
    val slideProgress by animateFloatAsState(
        targetValue = visibleProgress,
        animationSpec = tween(
            durationMillis = CapsuleUiTokens.Motion.Duration.Medium,
            easing = CapsuleUiTokens.Motion.Curve.Decelerate,
        ),
        label = "capsuleSlide"
    )
    val density = LocalDensity.current
    val slidePx = with(density) { 56.dp.toPx() }

    CapsuleCard(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = (1f - slideProgress) * slidePx
                alpha = slideProgress
            }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.capsule_title),
                style = CapsuleUiTextStyleTokens.capsuleTitle(),
            )
            CapsuleColorPickerRow(
                selectedType = state.selectedCapsuleType,
                onTypeChange = onCapsuleTypeChange,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            val accent = capsuleTypeColor(state.selectedCapsuleType)
            val inputModifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 240.dp)
            if (state.selectedCapsuleType == CapsuleTypeValues.ORANGE) {
                FlashTodoChecklistSection(
                    rows = state.todoRows,
                    onRowTextChange = onTodoRowTextChange,
                    onRowToggle = onTodoRowToggle,
                    onAddRow = onAddTodoRow,
                    enabled = !state.isSaving,
                    accentColor = accent,
                    modifier = inputModifier,
                    errorMessage = state.errorMessage,
                )
            } else {
                CapsuleInputBar(
                    value = state.noteText,
                    onValueChange = onNoteChange,
                    label = stringResource(R.string.capsule_input_label),
                    modifier = inputModifier,
                    enabled = !state.isSaving,
                    minLines = 5,
                    accentColor = accent,
                    isError = state.errorMessage != null,
                    supportingText = state.errorMessage?.let { { Text(it) } },
                )
            }
            val statusText = when {
                state.isSaving -> stringResource(R.string.capsule_state_processing)
                state.errorMessage != null -> stringResource(R.string.capsule_state_error)
                else -> null
            }
            if (statusText != null) {
                Text(
                    text = statusText,
                    style = CapsuleUiTextStyleTokens.capsuleMeta(),
                    color = if (state.isSaving) {
                        HomeStylePalette.structuralAccent
                    } else {
                        HomeStylePalette.warmErrorOnPaper
                    },
                )
            }
            if (state.errorMessage != null && !state.isSaving) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onRetry,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = CapsuleUiColorTokens.textPrimary(),
                            disabledContentColor = CapsuleUiColorTokens.textDisabled(),
                        ),
                    ) {
                        Text(stringResource(R.string.capsule_retry))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCancel,
                    enabled = !state.isSaving,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = CapsuleUiColorTokens.textPrimary(),
                        disabledContentColor = CapsuleUiColorTokens.textDisabled(),
                    ),
                ) {
                    Text(stringResource(R.string.capsule_close))
                }
                Button(
                    onClick = onSave,
                    enabled = !state.isSaving,
                    modifier = Modifier.widthIn(min = 96.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CapsuleUiColorTokens.topBarBackground(),
                        contentColor = CapsuleUiColorTokens.topBarForeground(),
                        disabledContainerColor = CapsuleUiColorTokens.topBarBackground()
                            .copy(alpha = HomeStyleAlpha.emphasisSecondary),
                        disabledContentColor = CapsuleUiColorTokens.topBarForeground()
                            .copy(alpha = HomeStyleAlpha.disabledOnStrongContent),
                    ),
                ) {
                    Text(stringResource(R.string.capsule_save))
                }
            }
        }
    }
}
