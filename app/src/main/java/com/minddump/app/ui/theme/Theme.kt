package com.minddump.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/**
 * N1（N8 修复）：基线主题 —— MindDumpTokens 单源映射 colorScheme。
 * 变更：删除 Android 模板紫（Purple80/Pink80…）与 dynamicColor（品牌一致性优先于 Material You，
 * ui-重构设计统一方案 §7.1）；accent=BLUE #0A84FF，surface=canvas。
 */
private val LightColorScheme = lightColorScheme(
    primary = MindDumpTokens.Accent,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    secondary = MindDumpTokens.Fg2Light,
    background = MindDumpTokens.CanvasLight,
    onBackground = MindDumpTokens.FgLight,
    surface = MindDumpTokens.SurfaceLight,
    onSurface = MindDumpTokens.FgLight,
    surfaceVariant = MindDumpTokens.PaperLight,
    onSurfaceVariant = MindDumpTokens.InkLight,
    error = MindDumpTokens.Error,
)

private val DarkColorScheme = darkColorScheme(
    primary = MindDumpTokens.Accent,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    secondary = MindDumpTokens.Fg2Dark,
    background = MindDumpTokens.CanvasDark,
    onBackground = MindDumpTokens.FgDark,
    surface = MindDumpTokens.SurfaceDark,
    onSurface = MindDumpTokens.FgDark,
    surfaceVariant = MindDumpTokens.PaperDark,
    onSurfaceVariant = MindDumpTokens.InkDark,
    error = MindDumpTokens.Error,
)

@Composable
fun MindDumpTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content,
    )
}
