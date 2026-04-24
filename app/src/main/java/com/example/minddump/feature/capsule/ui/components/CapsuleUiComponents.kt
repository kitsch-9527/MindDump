@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.minddump.feature.capsule.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTextStyleTokens
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiTokens
import com.example.minddump.feature.capsule.ui.theme.HomeStyleAlpha
import com.example.minddump.feature.capsule.ui.theme.HomeStylePalette
import com.example.minddump.feature.capsule.ui.theme.CapsuleTypesForSelection
import com.example.minddump.feature.capsule.ui.theme.capsuleSwatchIconTint
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeColor
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeIcon
import com.example.minddump.feature.capsule.ui.theme.capsuleTypePickerChipA11y
import com.example.minddump.feature.capsule.ui.theme.capsuleTypeSwatchTooltipText

private val DefaultPickerCircleSize = 28.dp
private val DefaultPickerSpacing = 8.dp
private val DefaultStripWidth = 4.dp

@Composable
fun CapsuleColorPickerRow(
    selectedType: String,
    onTypeChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    types: List<String> = CapsuleTypesForSelection,
    enabled: Boolean = true,
    circleSize: Dp = DefaultPickerCircleSize,
    horizontalSpacing: Dp = DefaultPickerSpacing,
) {
    Row(
        modifier = modifier.alpha(if (enabled) 1f else HomeStyleAlpha.disabledOnStrongContent),
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        types.forEach { type ->
            key(type) {
                val selected = type == selectedType
                val chipA11y = capsuleTypePickerChipA11y(type)
                val iconSize = circleSize * 0.5f
                val tooltipState = rememberTooltipState()
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                        TooltipAnchorPosition.Above,
                    ),
                    tooltip = {
                        PlainTooltip {
                            Text(
                                text = capsuleTypeSwatchTooltipText(type),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    },
                    state = tooltipState,
                ) {
                    Box(
                        modifier = Modifier
                            .size(circleSize)
                            .clip(CircleShape)
                            .semantics { contentDescription = chipA11y }
                            .background(capsuleTypeColor(type))
                            .then(
                                if (selected) {
                                    Modifier.border(2.dp, HomeStylePalette.structuralAccent, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(enabled = enabled) { onTypeChange(type) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = capsuleTypeIcon(type),
                            contentDescription = null,
                            modifier = Modifier.size(iconSize),
                            tint = capsuleSwatchIconTint(type),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CapsuleStripCard(
    stripColor: Color,
    modifier: Modifier = Modifier,
    stripWidth: Dp = DefaultStripWidth,
    content: @Composable RowScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = CapsuleUiTokens.Shape.Capsule,
        colors = CardDefaults.cardColors(containerColor = CapsuleUiColorTokens.surfaceCard()),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(stripWidth.coerceAtLeast(CapsuleUiTokens.Size.ColorStripeWidth))
                    .fillMaxHeight()
                    .background(stripColor),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
fun CapsuleCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 16.dp,
    /** Use 0 when the card sits above another surface (e.g. IME toolbar) to avoid a shadow band. */
    elevation: Dp = 2.dp,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier,
        shape = CapsuleUiTokens.Shape.Panel,
        colors = CardDefaults.cardColors(containerColor = CapsuleUiColorTokens.surfacePanel()),
        elevation = CardDefaults.cardElevation(defaultElevation = elevation),
        content = { Box(modifier = Modifier.padding(contentPadding)) { content() } },
    )
}

@Composable
fun CapsuleInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minLines: Int = 4,
    leadingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    accentColor: Color = CapsuleUiColorTokens.borderFocus(),
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CapsuleUiTokens.Size.CapsuleMinHeight),
        enabled = enabled,
        minLines = minLines,
        textStyle = CapsuleUiTextStyleTokens.input(),
        shape = CapsuleUiTokens.Shape.Panel,
        leadingIcon = leadingIcon,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = CapsuleUiColorTokens.surfaceInput(),
            unfocusedContainerColor = CapsuleUiColorTokens.surfaceInput(),
            disabledContainerColor = CapsuleUiColorTokens.surfaceInput()
                .copy(alpha = HomeStyleAlpha.emphasisSecondary),
            focusedBorderColor = accentColor,
            unfocusedBorderColor = accentColor.copy(alpha = HomeStyleAlpha.borderOnAccent),
            disabledBorderColor = HomeStylePalette.metaMuted.copy(
                alpha = HomeStyleAlpha.chipBorderMuted,
            ),
            cursorColor = accentColor,
            focusedLeadingIconColor = accentColor,
            unfocusedLeadingIconColor = accentColor.copy(alpha = 0.78f),
            disabledTextColor = HomeStylePalette.emphasisOnPaper.copy(
                alpha = HomeStyleAlpha.disabledOnStrongContent,
            ),
            disabledLabelColor = HomeStylePalette.emphasisOnPaper.copy(
                alpha = HomeStyleAlpha.disabledOnStrongContent,
            ),
            disabledLeadingIconColor = HomeStylePalette.emphasisOnPaper.copy(
                alpha = HomeStyleAlpha.disabledOnStrongContent,
            ),
        ),
        label = { Text(label) },
        isError = isError,
        supportingText = supportingText,
    )
}

enum class CapsuleRecordButtonState {
    Idle,
    Recording,
    Paused,
    Disabled,
}

@Composable
fun CapsuleRecordButton(
    state: CapsuleRecordButtonState,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val icon: ImageVector
    val tint: Color
    val enabled = state != CapsuleRecordButtonState.Disabled
    when (state) {
        CapsuleRecordButtonState.Idle -> {
            icon = Icons.Filled.Mic
            tint = CapsuleUiColorTokens.textSecondary()
        }
        CapsuleRecordButtonState.Recording -> {
            icon = Icons.Filled.Stop
            tint = CapsuleUiColorTokens.State.Recording
        }
        CapsuleRecordButtonState.Paused -> {
            icon = Icons.Filled.Pause
            tint = CapsuleUiColorTokens.State.Processing
        }
        CapsuleRecordButtonState.Disabled -> {
            icon = Icons.Filled.Mic
            tint = CapsuleUiColorTokens.textDisabled()
        }
    }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .widthIn(min = CapsuleUiTokens.Size.TouchMin)
            .size(CapsuleUiTokens.Size.TouchMin),
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = tint)
    }
}
