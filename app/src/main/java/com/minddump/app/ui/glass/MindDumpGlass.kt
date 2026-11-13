package com.minddump.app.ui.glass.ui.glass

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/**
 * 唯一玻璃配方入口（15 号 §8 / R-07）：
 * - 输入泡与胶囊浮层共用同一 `MindDumpGlassStyle`；
 * - 全局透明度滑块只改 [MindDumpGlass.alpha] 一处（0.30–1.00，文字恒 100% alpha）；
 * - 把手恒 [MindDumpGlass.HANDLE_ALPHA]；
 * - API 31+ 真模糊（Haze）；API 24–30 由 Haze 自动 scrim 回退（同 alpha）。
 *
 * 背景层：`Modifier.hazeSource(hazeState)`；浮层：`Modifier.hazeEffect(hazeState, style)`。
 * 组件（泡/浮层/便签/把手）禁止自拼半透明色 —— 一律经本入口。
 */
object MindDumpGlass {
    const val DEFAULT_ALPHA = 0.78f
    const val MIN_ALPHA = 0.30f
    const val HANDLE_ALPHA = 0.85f
    const val BLUR_RADIUS_DP = 18

    /** 全局玻璃透明度滑块（单一真相；设置页写入后所有玻璃面热生效）。 */
    var alpha by mutableFloatStateOf(DEFAULT_ALPHA)

    fun normalizedAlpha(): Float = alpha.coerceIn(MIN_ALPHA, 1.0f)
}

/** 把手（恒 0.85，不接滑块）。 */
@Composable
fun rememberHandleGlassStyle(): HazeStyle = rememberGlassStyle(useHandleAlpha = true)

/** 泡 / 浮层 / 会议详情面玻璃样式（接全局滑块）。 */
@Composable
fun rememberGlassStyle(useHandleAlpha: Boolean = false): HazeStyle {
    val surface = MaterialTheme.colorScheme.surface
    val alpha =
        if (useHandleAlpha) MindDumpGlass.HANDLE_ALPHA else MindDumpGlass.normalizedAlpha()
    return remember(surface, alpha) {
        HazeStyle(
            backgroundColor = surface,
            tint = HazeTint(surface.copy(alpha = alpha)),
            blurRadius = MindDumpGlass.BLUR_RADIUS_DP.dp,
        )
    }
}

/**
 * 纸面近不透明例外（R-07）：全屏便签不接滑块；供无 Haze 上下文（如服务层自绘）
 * 使用时直接取 [MindDumpGlass] 同 alpha 的 scrim 底色。
 */
fun glassScrimColor(base: Color, alpha: Float): Color = base.copy(alpha = alpha)
