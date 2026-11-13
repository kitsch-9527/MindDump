package com.minddump.app.ui.theme.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 纸面唯一入口（15 号 §8）：全屏便签（PaperNotes）列表与详情专用。
 * 近不透明、不接玻璃滑块（R-07 例外）；深色模式用中性深灰蓝而非暖棕。
 */
object PaperTokens {
    val PaperLight: Color = Color(0xFFF5F3EE)
    val PaperDark: Color = Color(0xFF1F232A)
    val InkLight: Color = Color(0xFF33363C)
    val InkDark: Color = Color(0xFFD7DBE2)

    /** 横线笔记本行距（ ruled step）。 */
    val RuledStep: Dp = 28.dp

    /** 纸面卡片圆角。 */
    val CardRadius: Dp = 12.dp

    @Composable
    fun paper(): Color = if (isSystemInDarkTheme()) PaperDark else PaperLight

    @Composable
    fun ink(): Color = if (isSystemInDarkTheme()) InkDark else InkLight

    /** 横线颜色（ink 低对比派生）。 */
    @Composable
    fun ruledLine(): Color = ink().copy(alpha = 0.14f)

    /** 非组合上下文（悬浮窗服务自绘）直接取。 */
    fun paper(isDark: Boolean): Color = if (isDark) PaperDark else PaperLight

    fun ink(isDark: Boolean): Color = if (isDark) InkDark else InkLight
}
