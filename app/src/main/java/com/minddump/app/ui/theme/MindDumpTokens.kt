package com.minddump.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * N1（N8 修复 / 15 号 §① 唯一基线）：设计 Token 单源 —— Kotlin 侧与 SPA tokens.css 一一对应。
 * 规则：任何原生 UI 只准引用本对象取值；theme 目录外出现裸 `Color(0xFF…)` = 审计 GAP。
 */
object MindDumpTokens {
    // ── 五色语义（15 §①）──
    val Red = Color(0xFFE5484D) // 重要
    val Orange = Color(0xFFFF9F0A) // 待办
    val Yellow = Color(0xFFFFD60A) // 灵感
    val Green = Color(0xFF30D158) // 会议
    val Blue = Color(0xFF0A84FF) // 笔记 / 全局 accent

    val Accent = Blue
    val Error = Red

    // ── 中性 / 材质（深浅双列）──
    val CanvasLight = Color(0xFFF2F3F5)
    val CanvasDark = Color(0xFF0B0D10)
    val SurfaceLight = Color(0xFFFFFFFF)
    val SurfaceDark = Color(0xFF14161B)

    // 纸面（15 §③ 近不透明例外层，与 PaperTokens 同值——单源收敛于此）
    val PaperLight = Color(0xFFF5F3EE)
    val PaperDark = Color(0xFF1F232A)
    val InkLight = Color(0xFF33363C)
    val InkDark = Color(0xFFD7DBE2)

    // 文字三层（恒 100%，不受玻璃 α 影响）
    val FgLight = Color(0xFF1C1C1E)
    val Fg2Light = Color(0xFF555555)
    val Fg3Light = Color(0xFF8A8A8E)
    val FgDark = Color(0xFFE9EBEE)
    val Fg2Dark = Color(0xFF9AA0AB)
    val Fg3Dark = Color(0xFF6B7280)

    // ── 圆角（15 §①）──
    val RBubble: Dp = 26.dp
    val RSheet: Dp = 22.dp
    val RCard: Dp = 16.dp
    val RPaperCard: Dp = 12.dp

    // ── 触控 / 动效 ──
    val TouchMin: Dp = 44.dp
    val CapsuleMinHeight: Dp = 52.dp
    const val DurationFastMs = 140
    const val DurationMediumMs = 240
    const val DurationSlowMs = 320
}
