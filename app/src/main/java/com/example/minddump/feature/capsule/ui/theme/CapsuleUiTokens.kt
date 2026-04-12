package com.example.minddump.feature.capsule.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues

/** Fixed capsule accent colors (aligned with legacy overlay / list swatches). */
object CapsuleUiColors {
    val Red = Color(0xFFE57373)
    val Orange = Color(0xFFFFB74D)
    val Yellow = Color(0xFFFFF176)
    val Green = Color(0xFF81C784)
    val Blue = Color(0xFF64B5F6)
    val Gray = Color(0xFFB0BEC5)
}

/** Capsule types shown in color pickers (no [CapsuleTypeValues.ALL]). */
val CapsuleTypesForSelection: List<String> = listOf(
    CapsuleTypeValues.RED,
    CapsuleTypeValues.ORANGE,
    CapsuleTypeValues.YELLOW,
    CapsuleTypeValues.GREEN,
    CapsuleTypeValues.BLUE,
    CapsuleTypeValues.GRAY,
)

/**
 * Order for type filter UI: "all" first, then the same order as [CapsuleTypesForSelection].
 */
val CapsuleTypesForFilter: List<String> = listOf(CapsuleTypeValues.ALL) + CapsuleTypesForSelection

/**
 * Resolved [Color] for a capsule type or filter key.
 * [CapsuleTypeValues.ALL] uses the current theme outline (filter / neutral).
 */
@Composable
@ReadOnlyComposable
fun capsuleTypeColor(type: String): Color = when (type) {
    CapsuleTypeValues.ALL -> MaterialTheme.colorScheme.outline
    CapsuleTypeValues.RED -> CapsuleUiColors.Red
    CapsuleTypeValues.ORANGE -> CapsuleUiColors.Orange
    CapsuleTypeValues.YELLOW -> CapsuleUiColors.Yellow
    CapsuleTypeValues.GREEN -> CapsuleUiColors.Green
    CapsuleTypeValues.BLUE -> CapsuleUiColors.Blue
    CapsuleTypeValues.GRAY -> CapsuleUiColors.Gray
    else -> CapsuleUiColors.Gray
}
