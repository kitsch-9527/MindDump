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
    const val HANDLE_ALPHA = 0.55f
    const val PRESSED_ALPHA = 0.95f
    const val SCRIM_ALPHA = 0.24f

    val WECHAT = Color.rgb(0x07, 0xC1, 0x60)
    val ALIPAY = Color.rgb(0x16, 0x77, 0xFF)

    // 中性灰胶囊：顶部略亮、底部略深，形成极轻的玻璃纵深感；无描边（原生浮标无边框）。
    private val HANDLE_LIGHT_TOP = Color.rgb(0x8E, 0x90, 0x95)
    private val HANDLE_LIGHT_BOTTOM = Color.rgb(0x71, 0x73, 0x78)
    private val HANDLE_DARK_TOP = Color.rgb(0x99, 0x9B, 0xA0)
    private val HANDLE_DARK_BOTTOM = Color.rgb(0x7B, 0x7D, 0x82)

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
}
