package com.example.minddump.feature.capsule.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.example.minddump.R
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues

fun capsuleTypeIcon(type: String): ImageVector = when (type) {
    CapsuleTypeValues.RED -> Icons.Filled.PriorityHigh
    CapsuleTypeValues.ORANGE -> Icons.AutoMirrored.Filled.EventNote
    CapsuleTypeValues.YELLOW -> Icons.Filled.Lightbulb
    CapsuleTypeValues.GREEN -> Icons.Filled.Park
    CapsuleTypeValues.BLUE -> Icons.AutoMirrored.Filled.MenuBook
    CapsuleTypeValues.GRAY, CapsuleTypeValues.ALL -> Icons.AutoMirrored.Filled.Notes
    else -> Icons.AutoMirrored.Filled.Notes
}

/** Icon tint on top of the solid color swatches in the picker. */
@Composable
@ReadOnlyComposable
fun capsuleSwatchIconTint(type: String): Color = when (type) {
    CapsuleTypeValues.RED, CapsuleTypeValues.GREEN, CapsuleTypeValues.BLUE ->
        Color.White.copy(alpha = 0.92f)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
@ReadOnlyComposable
fun capsuleTypeHintLabel(type: String): String = when (type) {
    CapsuleTypeValues.RED -> stringResource(R.string.capsule_type_hint_red)
    CapsuleTypeValues.ORANGE -> stringResource(R.string.capsule_type_hint_orange)
    CapsuleTypeValues.YELLOW -> stringResource(R.string.capsule_type_hint_yellow)
    CapsuleTypeValues.GREEN -> stringResource(R.string.capsule_type_hint_green)
    CapsuleTypeValues.BLUE -> stringResource(R.string.capsule_type_hint_blue)
    CapsuleTypeValues.GRAY -> stringResource(R.string.capsule_type_hint_gray)
    else -> stringResource(R.string.capsule_type_hint_gray)
}

@Composable
@ReadOnlyComposable
fun capsuleTypeColorWord(type: String): String = when (type) {
    CapsuleTypeValues.RED -> stringResource(R.string.capsule_color_word_red)
    CapsuleTypeValues.ORANGE -> stringResource(R.string.capsule_color_word_orange)
    CapsuleTypeValues.YELLOW -> stringResource(R.string.capsule_color_word_yellow)
    CapsuleTypeValues.GREEN -> stringResource(R.string.capsule_color_word_green)
    CapsuleTypeValues.BLUE -> stringResource(R.string.capsule_color_word_blue)
    CapsuleTypeValues.GRAY -> stringResource(R.string.capsule_color_word_gray)
    else -> stringResource(R.string.capsule_color_word_gray)
}

@Composable
@ReadOnlyComposable
fun capsuleTypePickerChipA11y(type: String): String = stringResource(
    R.string.capsule_type_chip_a11y,
    capsuleTypeColorWord(type),
    capsuleTypeHintLabel(type),
)

@Composable
@ReadOnlyComposable
fun capsuleTypeInputLeadingA11y(type: String): String = stringResource(
    R.string.capsule_input_type_a11y,
    capsuleTypeColorWord(type),
    capsuleTypeHintLabel(type),
)

@Composable
@ReadOnlyComposable
fun capsuleTypeFilterChipA11y(type: String): String = stringResource(
    R.string.capsule_type_filter_chip_a11y,
    capsuleTypeColorWord(type),
    capsuleTypeHintLabel(type),
)
