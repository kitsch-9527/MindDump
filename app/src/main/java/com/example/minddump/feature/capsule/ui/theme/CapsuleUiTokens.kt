package com.example.minddump.feature.capsule.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing as ComposeEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues

/**
 * Centralized design tokens for capsule UI.
 *
 * Naming mirrors the UI refactor plan to prevent "magic values" spreading
 * across input / overlay / list / detail surfaces.
 */
object CapsuleUiTokens {
    object Size {
        val TouchMin: Dp = 44.dp
        val CapsuleMinHeight: Dp = 52.dp
        val ColorStripeWidth: Dp = 4.dp
    }

    object Shape {
        val Capsule = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)
        val Panel = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
    }

    object Motion {
        object Duration {
            const val Fast: Int = 140
            const val Medium: Int = 240
            const val Slow: Int = 320
        }

        object Curve {
            // Material-like "standard"
            val Standard: ComposeEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
            // Decelerate emphasis for edge-slide entering.
            val Decelerate: ComposeEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
            val Emphasized: ComposeEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
        }
    }
}

/**
 * Color tokens resolved from theme at runtime.
 */
object CapsuleUiColorTokens {
    object Intent {
        val Memo = Color(0xFFB0BEC5)
        val Idea = Color(0xFFFFF176)
        val Todo = Color(0xFF64B5F6)
        val Urgent = Color(0xFFE57373)
        val Share = Color(0xFF81C784)
        val Default = Color(0xFFFFB74D)
    }

    object State {
        val Recording = Color(0xFFE53935)
        val Processing = Color(0xFF1E88E5)
        val Error = Color(0xFFD32F2F)
        val Success = Color(0xFF2E7D32)
    }

    @Composable
    @ReadOnlyComposable
    fun backgroundCanvas(): Color = MaterialTheme.colorScheme.background

    @Composable
    @ReadOnlyComposable
    fun surfacePanel(): Color = MaterialTheme.colorScheme.surface

    @Composable
    @ReadOnlyComposable
    fun surfaceCard(): Color = MaterialTheme.colorScheme.surface

    @Composable
    @ReadOnlyComposable
    fun surfaceInput(): Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

    @Composable
    @ReadOnlyComposable
    fun textPrimary(): Color = MaterialTheme.colorScheme.onSurface

    @Composable
    @ReadOnlyComposable
    fun textSecondary(): Color = MaterialTheme.colorScheme.onSurfaceVariant

    @Composable
    @ReadOnlyComposable
    fun textDisabled(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)

    @Composable
    @ReadOnlyComposable
    fun borderSubtle(): Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    @Composable
    @ReadOnlyComposable
    fun borderFocus(): Color = MaterialTheme.colorScheme.primary
}

object CapsuleUiTextStyleTokens {
    @Composable
    @ReadOnlyComposable
    fun capsuleTitle(): TextStyle = MaterialTheme.typography.titleSmall

    @Composable
    @ReadOnlyComposable
    fun capsuleMeta(): TextStyle = MaterialTheme.typography.labelSmall

    @Composable
    @ReadOnlyComposable
    fun input(): TextStyle = MaterialTheme.typography.bodyLarge
}

/** Fixed capsule accent colors (aligned with legacy overlay / list swatches). */
object CapsuleUiColors {
    val Red: Color = CapsuleUiColorTokens.Intent.Urgent
    val Orange: Color = CapsuleUiColorTokens.Intent.Default
    val Yellow: Color = CapsuleUiColorTokens.Intent.Idea
    val Green: Color = CapsuleUiColorTokens.Intent.Share
    val Blue: Color = CapsuleUiColorTokens.Intent.Todo
    val Gray: Color = CapsuleUiColorTokens.Intent.Memo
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
