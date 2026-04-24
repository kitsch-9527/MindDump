package com.example.minddump.feature.capsule.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing as ComposeEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues

/**
 * Fixed “home / paper” palette shared by list, in-app editor chrome, and capsule surfaces.
 * Source: product baseline aligned with [FlashNoteListScreen] warm paper / brown chrome; presentation only (no behavior).
 * Call sites should prefer these names (or [CapsuleUiColorTokens]) instead of duplicating hex values.
 */
object HomeStylePalette {
    val canvas: Color = Color(0xFFFDFBF7)
    val paper: Color = Color(0xFFFDFBF7)
    val metaBarSurface: Color = Color(0xFFF8F5F0)
    val dropdownSurface: Color = canvas
    val topBarContainer: Color = Color(0xFF5D4D43)
    val topBarContent: Color = Color(0xFFF2F0EC)
    val emphasisOnPaper: Color = Color(0xFF4A3B33)
    val secondaryMuted: Color = Color(0xFF90887E)
    val metaMuted: Color = Color(0xFF9E9E9E)
    val notepadInk: Color = Color(0xFF5D5046)
    val notepadHint: Color = Color(0xFF90887E)
    val chipSurfaceOnPaper: Color = Color.White.copy(alpha = 0.55f)
    val inputContainer: Color = metaBarSurface
    val structuralAccent: Color = topBarContainer

    /** List rules / section separators on warm paper (主页分割线，对齐便签横线色). */
    val divider: Color = Color(0xFFE4DDD2)

    /** Extra-faint hairline when a softer break than [divider] is needed. */
    val dividerHairline: Color = metaMuted.copy(alpha = 0.32f)

    /**
     * Muted error / danger line on warm paper (overlay status, inline errors).
     * Visual only; does not replace domain error handling or [CapsuleUiColorTokens.State.Error] for recording states.
     */
    val warmErrorOnPaper: Color = Color(0xFFC06052)
}

/**
 * Alpha rules for home-style strokes and overlays (avoid scattering magic alphas).
 */
object HomeStyleAlpha {
    const val borderOnAccent: Float = 0.42f
    const val topBarHairlineOnContent: Float = 0.18f
    const val chipBorderMuted: Float = 0.45f
    const val emphasisSecondary: Float = 0.55f
    const val emptyStateSecondary: Float = 0.65f
    const val iconOnStrongSurface: Float = 0.88f
    const val disabledOnStrongContent: Float = 0.38f
    const val placeholderOnStrongForeground: Float = 0.65f
}

/**
 * Stable names for the home / paper visual system (see implementation plan: 画布、纸面、顶栏、输入区).
 * Aliases [HomeStylePalette] for API clarity; use for non-Composable call sites. Style-only.
 * New screens should use these (or [CapsuleUiColorTokens] composable tokens) instead of ad-hoc [Color] literals.
 */
object HomeStyleTokens {
    val canvas: Color get() = HomeStylePalette.canvas
    val paper: Color get() = HomeStylePalette.paper
    /** Primary “ink” on paper: titles, list first line, emphasis. */
    val primaryOnPaper: Color get() = HomeStylePalette.emphasisOnPaper
    /** Muted copy: meta, timestamps, secondary labels. */
    val secondaryOnPaper: Color get() = HomeStylePalette.secondaryMuted
    /** Main UI accent for chrome (structural, filter rings); distinct from per-capsule type chips. */
    val structuralAccent: Color get() = HomeStylePalette.structuralAccent
    val divider: Color get() = HomeStylePalette.divider
    val dividerHairline: Color get() = HomeStylePalette.dividerHairline
    val topBarBackground: Color get() = HomeStylePalette.topBarContainer
    val topBarForeground: Color get() = HomeStylePalette.topBarContent
    val metaBarSurface: Color get() = HomeStylePalette.metaBarSurface
    val inputContainer: Color get() = HomeStylePalette.inputContainer
    val dropdownSurface: Color get() = HomeStylePalette.dropdownSurface
    object Border {
        const val onAccent: Float = HomeStyleAlpha.borderOnAccent
        const val chipMuted: Float = HomeStyleAlpha.chipBorderMuted
    }
}

/** ARGB for [android.view.Window.setStatusBarColor] — matches [HomeStylePalette.topBarContainer]. */
val HomeStyleTopBarContainerArgb: Int
    get() = HomeStylePalette.topBarContainer.toArgb()

/**
 * Overlay / floating prototype chrome (colored capsule cards): toolbar scrim and light foreground.
 * Style-only; does not imply behavior.
 */
object CapsuleOverlayStylePalette {
    val toolbarBackground: Color = Color(0xEB2E3E57)
    val onToolbar: Color = Color.White
    val onToolbarSecondary: Color = Color.White.copy(alpha = HomeStyleAlpha.iconOnStrongSurface)
    val capsuleHairlineOnTint: Color = Color.White.copy(alpha = 0.32f)
    val todoCheckmarkOnLightFill: Color = Color(0xFF2A3142)
    val shadowToolbar: Color = Color.Black.copy(alpha = 0.24f)
    val shadowCard: Color = Color.Black.copy(alpha = 0.22f)
    val onTintedCapsuleStrongText: Color = Color.White.copy(alpha = 0.92f)
    val onTintedCapsuleCheckboxBorder: Color = Color.White.copy(alpha = 0.82f)
    val onTintedCapsuleCheckboxFill: Color = Color.White.copy(alpha = 0.92f)
    /** Secondary meta text on type-tinted cards; warm off-white from [HomeStylePalette.topBarContent]. Style-only. */
    val onTintedCapsuleSecondaryLabelWarm: Color =
        HomeStylePalette.topBarContent.copy(alpha = 0.92f)
}

/** Notepad-line editor: syntax highlight keys used by Android [android.widget.EditText] styling. */
object NotepadMarkdownSyntaxColors {
    val heading: Color = Color(0xFF47627F)
    val marker: Color = Color(0xFF8B6B4E)
    val emphasis: Color = Color(0xFF8D4A57)
    val quote: Color = Color(0xFF5A7A68)
    val link: Color = Color(0xFF3D6C9A)
    val code: Color = Color(0xFF7A5B2A)
}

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
 * Lightweight display-mode → palette mapping for future phases (style only).
 * [CapsuleDisplaySurfaceMode] is intentionally UI-facing, not domain state.
 */
enum class CapsuleDisplaySurfaceMode {
    HomePaper,
    OverlayFloating,
}

data class CapsuleModeVisualTokens(
    val canvas: Color,
    val paper: Color,
    val topBarBackground: Color,
    val topBarForeground: Color,
    val inputContainer: Color,
    val primaryOnPaper: Color,
    val secondaryOnPaper: Color,
    val divider: Color,
    val cardShadow: Color,
)

/** Maps overlay vs home paper surfaces to a coherent token set; style-only (no navigation or mode logic). */
fun capsuleModeVisualTokens(mode: CapsuleDisplaySurfaceMode): CapsuleModeVisualTokens = when (mode) {
    CapsuleDisplaySurfaceMode.HomePaper -> CapsuleModeVisualTokens(
        canvas = HomeStylePalette.canvas,
        paper = HomeStylePalette.paper,
        topBarBackground = HomeStylePalette.topBarContainer,
        topBarForeground = HomeStylePalette.topBarContent,
        inputContainer = HomeStylePalette.inputContainer,
        primaryOnPaper = HomeStylePalette.emphasisOnPaper,
        secondaryOnPaper = HomeStylePalette.secondaryMuted,
        divider = HomeStylePalette.divider,
        cardShadow = Color.Black.copy(alpha = 0.12f),
    )
    CapsuleDisplaySurfaceMode.OverlayFloating -> CapsuleModeVisualTokens(
        canvas = Color.Transparent,
        paper = HomeStylePalette.paper,
        topBarBackground = CapsuleOverlayStylePalette.toolbarBackground,
        topBarForeground = CapsuleOverlayStylePalette.onToolbar,
        inputContainer = HomeStylePalette.inputContainer,
        primaryOnPaper = CapsuleOverlayStylePalette.onToolbar,
        secondaryOnPaper = CapsuleOverlayStylePalette.onToolbarSecondary,
        divider = CapsuleOverlayStylePalette.capsuleHairlineOnTint,
        cardShadow = CapsuleOverlayStylePalette.shadowCard,
    )
}

/**
 * NOTE / TODO / preview / edit 等「表面态」仅样式映射（后续 Phase 可细化差异；当前各态同一套纸面语言）。
 */
enum class CapsuleEditorSurfaceKind {
    NoteEditing,
    TodoEditing,
    MarkdownEditing,
    MarkdownPreview,
}

data class CapsuleEditorSurfaceVisual(
    val panelSurface: Color,
    val primaryInk: Color,
    val secondaryInk: Color,
    val divider: Color,
)

/** Editor/preview surface ink colors; derived from [HomeStylePalette] / notepad tokens; style-only. */
fun capsuleEditorSurfaceVisual(kind: CapsuleEditorSurfaceKind): CapsuleEditorSurfaceVisual {
    val paper = HomeStylePalette.paper
    val divider = HomeStylePalette.divider
    return when (kind) {
        CapsuleEditorSurfaceKind.MarkdownEditing,
        CapsuleEditorSurfaceKind.MarkdownPreview,
        -> CapsuleEditorSurfaceVisual(
            panelSurface = paper,
            primaryInk = HomeStylePalette.notepadInk,
            secondaryInk = HomeStylePalette.notepadHint,
            divider = divider,
        )
        CapsuleEditorSurfaceKind.NoteEditing,
        CapsuleEditorSurfaceKind.TodoEditing,
        -> CapsuleEditorSurfaceVisual(
            panelSurface = paper,
            primaryInk = HomeStylePalette.emphasisOnPaper,
            secondaryInk = HomeStylePalette.secondaryMuted,
            divider = divider,
        )
    }
}

/**
 * Compose-time color accessors for capsule surfaces (mostly fixed [HomeStylePalette], not dynamic Material roles).
 * For presentation only; do not use for branching on app state.
 */
object CapsuleUiColorTokens {
    /** Semantic intents aligned with flash-capsule color row (蓝笔记 / 红重要 / 橙待办 / 绿对话 / 紫灵感). */
    object Intent {
        val Idea = Color(0xFF9D7CF7)
        val Todo = Color(0xFFFF9A3C)
        val Urgent = Color(0xFFFF5C5C)
        val Chat = Color(0xFF52C49A)
        val Note = Color(0xFF4A8CFF)
    }

    object State {
        val Recording = Color(0xFFE53935)
        val Processing = Color(0xFF1E88E5)
        val Error = Color(0xFFD32F2F)
        val Success = Color(0xFF2E7D32)
    }

    @Composable
    @ReadOnlyComposable
    fun backgroundCanvas(): Color = HomeStylePalette.canvas

    @Composable
    @ReadOnlyComposable
    fun surfacePanel(): Color = HomeStylePalette.paper

    @Composable
    @ReadOnlyComposable
    fun surfaceCard(): Color = HomeStylePalette.paper

    @Composable
    @ReadOnlyComposable
    fun surfaceInput(): Color = HomeStylePalette.inputContainer

    /** Translucent chip wells on the meta bar (type / mic). */
    @Composable
    @ReadOnlyComposable
    fun surfaceMetaChip(): Color = HomeStylePalette.chipSurfaceOnPaper

    /** Permission / info callout cards on the home list. */
    @Composable
    @ReadOnlyComposable
    fun surfacePermissionCallout(): Color = HomeStylePalette.metaBarSurface

    @Composable
    @ReadOnlyComposable
    fun topBarBackground(): Color = HomeStylePalette.topBarContainer

    @Composable
    @ReadOnlyComposable
    fun topBarForeground(): Color = HomeStylePalette.topBarContent

    @Composable
    @ReadOnlyComposable
    fun topBarHairline(): Color =
        HomeStylePalette.topBarContent.copy(alpha = HomeStyleAlpha.topBarHairlineOnContent)

    @Composable
    @ReadOnlyComposable
    fun textPrimary(): Color = HomeStylePalette.emphasisOnPaper

    @Composable
    @ReadOnlyComposable
    fun textSecondary(): Color = HomeStylePalette.secondaryMuted

    @Composable
    @ReadOnlyComposable
    fun textDisabled(): Color = HomeStylePalette.emphasisOnPaper.copy(alpha = HomeStyleAlpha.disabledOnStrongContent)

    @Composable
    @ReadOnlyComposable
    fun textPlaceholderMuted(): Color =
        HomeStylePalette.emphasisOnPaper.copy(alpha = HomeStyleAlpha.emptyStateSecondary)

    @Composable
    @ReadOnlyComposable
    fun borderSubtle(): Color = HomeStylePalette.metaMuted.copy(alpha = HomeStyleAlpha.chipBorderMuted)

    /** Dividers, keyboard toolbars, list separators on home paper. */
    @Composable
    @ReadOnlyComposable
    fun dividerLine(): Color = HomeStylePalette.divider

    /**
     * Structural / chrome accent (顶栏、默认输入描边、工具条焦点色) — 主页语义，而非 Material surfaceVariant 或动态胶囊色。
     */
    @Composable
    @ReadOnlyComposable
    fun borderFocus(): Color = HomeStylePalette.structuralAccent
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

/** Fixed capsule accent colors (type chips + list/detail strips). */
object CapsuleUiColors {
    val Red: Color = CapsuleUiColorTokens.Intent.Urgent
    val Orange: Color = CapsuleUiColorTokens.Intent.Todo
    val Yellow: Color = CapsuleUiColorTokens.Intent.Idea
    val Green: Color = CapsuleUiColorTokens.Intent.Chat
    val Blue: Color = CapsuleUiColorTokens.Intent.Note
}

/** Capsule types shown in color pickers (no [CapsuleTypeValues.ALL]); urgency-first order. */
val CapsuleTypesForSelection: List<String> = listOf(
    CapsuleTypeValues.RED,
    CapsuleTypeValues.ORANGE,
    CapsuleTypeValues.BLUE,
    CapsuleTypeValues.GREEN,
    CapsuleTypeValues.YELLOW,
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
    else -> CapsuleUiColors.Blue
}
