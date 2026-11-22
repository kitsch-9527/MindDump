package com.minddump.service.overlay.sidebar

import android.graphics.Color

/**
 * 智能侧边栏 v2 视觉 token（21 号 §4 / 05 号 §4.6；把手观感对齐 ColorOS 浮标）。
 *
 * 只放颜色与透明度，不放尺寸/布局；尺寸由调用方用 dp 换算。
 */
object SidebarVisualTokens {
    /**
     * 把手整体不透明度：把手颜色是不透明的中性灰，"半透明"由这一层统一控制，
     * 按下时动画到 [PRESSED_ALPHA] 提亮。对齐原生浮标的半透明灰玻璃观感。
     */
    const val HANDLE_ALPHA = 0.45f
    const val PRESSED_ALPHA = 0.95f
    const val SCRIM_ALPHA = 0.24f

    val WECHAT = Color.rgb(0x07, 0xC1, 0x60)
    val ALIPAY = Color.rgb(0x16, 0x77, 0xFF)

    // 灰白胶囊（§12.10 用户定案「倾向白色」+「不随模式变色」）：固定灰白渐变，
    // 顶部近白、底部灰白，深浅色模式同一颜色。无描边（原生浮标无边框）。
    private val HANDLE_LIGHT_TOP = Color.rgb(0xE9, 0xEA, 0xEC)
    private val HANDLE_LIGHT_BOTTOM = Color.rgb(0xC6, 0xC9, 0xCE)
    private val HANDLE_DARK_TOP = HANDLE_LIGHT_TOP
    private val HANDLE_DARK_BOTTOM = HANDLE_LIGHT_BOTTOM

    private val PANEL_LIGHT = Color.rgb(0xF2, 0xF2, 0xF5)
    private val PANEL_DARK = Color.rgb(0x1B, 0x1B, 0x1F)

    fun handleColors(isDark: Boolean): IntArray =
        if (isDark) intArrayOf(HANDLE_DARK_TOP, HANDLE_DARK_BOTTOM)
        else intArrayOf(HANDLE_LIGHT_TOP, HANDLE_LIGHT_BOTTOM)

    fun panelColor(isDark: Boolean, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        val base = if (isDark) PANEL_DARK else PANEL_LIGHT
        return Color.argb(a, Color.red(base), Color.green(base), Color.blue(base))
    }

    fun panelBorder(isDark: Boolean): Int =
        if (isDark) Color.argb(31, 0xFF, 0xFF, 0xFF)
        else Color.argb(89, 0xFF, 0xFF, 0xFF)

    fun textPrimary(isDark: Boolean): Int =
        if (isDark) Color.rgb(0xE9, 0xEB, 0xEE) else Color.rgb(0x1C, 0x1C, 0x1E)

    fun textSecondary(isDark: Boolean): Int =
        if (isDark) Color.rgb(0x9A, 0xA0, 0xAB) else Color.rgb(0x55, 0x55, 0x55)

    fun textTertiary(isDark: Boolean): Int =
        if (isDark) Color.rgb(0x6B, 0x72, 0x80) else Color.rgb(0x8A, 0x8A, 0x8E)

    fun divider(isDark: Boolean): Int =
        if (isDark) Color.argb(41, 0xFF, 0xFF, 0xFF) else Color.argb(31, 0, 0, 0)

    fun scrim(): Int = Color.argb((SCRIM_ALPHA * 255).toInt(), 0, 0, 0)

    // ── v4 浮空形态（24 号 §4.2 / Q11）──────────────────────────────────────────
    //
    // 无卡背景：玻璃 Surface（panelColor/panelBorder/卡内模糊）退役；元素直接浮空。
    // 2026-11-29：宿主背景模糊改由窗口级 FLAG_BLUR_BEHIND 提供（24 号 D-18）。
    // R4 定案：Compose overlay 无 per-view backdrop blur → 磨砂 chip 用半透明实色
    // 填充近似，视觉评审以「可读性」为口径而非模糊保真。

    /** 透明捕获层（Q11）：不压暗，仅承载「点击空白/返回键关闭」。 */
    fun captureLayer(): Int = Color.TRANSPARENT

    /**
     * 区头提示 chip / 「全部 ›」/ 中转站·回收站图标钮底色（2026-11-28 用户定案「灰白色不透明」）：
     * 浅灰白 #F2F2F5 实色。原磨砂半透明填充配白字，在浅色宿主上不可读；浮空元素落在任意宿主上、
     * 宿主深浅不一定随系统——故固定灰白、不随模式变色（同把手定案）。
     */
    const val CHIP_FILL = 0xFFF2F2F5L

    /** 功能条恒深玻璃（浅/深色同色，Q10）：#1C1C1E@85%。 */
    fun toolRailFill(): Int = Color.argb(217, 0x1C, 0x1C, 0x1E)

    /** 功能条内图标/文字（恒深底 → 恒白字）。 */
    const val TOOL_RAIL_INK = 0xFFEDEDF0L

    /** 剪贴板激活青 ring（Q12）：rgba(53,208,186)。 */
    const val CLIPBOARD_RING = 0xFF35D0BAL

    /** 写一条蓝实钮（Q2）：与 v3 CaptureButton 同蓝。 */
    const val WRITE_BUTTON = 0xFF0A84FFL

    /** 区头文字与图标钮线条（同 [CHIP_FILL]，2026-11-28 用户定案「文字和线条为黑色」）：黑 #1C1C1E。 */
    const val CHIP_INK = 0xFF1C1C1EL
}
