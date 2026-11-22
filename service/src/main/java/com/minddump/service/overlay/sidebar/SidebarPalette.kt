package com.minddump.service.overlay.sidebar

import com.minddump.core.data.local.CapsuleTypeValues

/**
 * 待办药丸配色（23 号 §7.1/§4.1）：capsuleType → 固定实色 + 墨色。
 *
 * 固定实色 + 白字（黄底深字），与胶囊在 App 内的语义色解耦——面板侧不做动态取色。
 * Long ARGB 纯 Kotlin 存储，UI 边界再包 Compose Color，便于 JVM 单测。
 */
object SidebarPalette {

    /** 药丸实色底（0xAARRGGBB）。 */
    fun solidArgb(capsuleType: String): Long = when (capsuleType) {
        CapsuleTypeValues.RED -> 0xFFD5383DL
        CapsuleTypeValues.YELLOW -> 0xFFE8B90CL
        CapsuleTypeValues.GREEN -> 0xFF1E8E3EL
        CapsuleTypeValues.ORANGE -> 0xFFC8770AL
        // BLUE 与未知值统一回退 BLUE（§6.1：未知 type 回退 BLUE）。
        else -> 0xFF2168E8L
    }

    /** 药丸墨色（文字/勾选框描边）：白字；黄底深字 #4A3B00（R8 对比度兜底）。 */
    fun inkArgb(capsuleType: String): Long =
        if (capsuleType == CapsuleTypeValues.YELLOW) 0xFF4A3B00L else 0xFFFFFFFFL
}
