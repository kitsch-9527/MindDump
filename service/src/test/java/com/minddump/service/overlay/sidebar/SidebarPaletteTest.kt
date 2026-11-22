package com.minddump.service.overlay.sidebar

import com.minddump.core.data.local.CapsuleTypeValues
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * capsuleType → 药丸实色/墨色映射（23 号 §7.1/§6.1）。
 * 固定实色 + 白字；黄底深字（墨色 #4A3B00）；未知类型回退 BLUE。
 */
class SidebarPaletteTest {

    @Test
    fun solidColors_matchDesignTokens() {
        assertEquals(0xFF2168E8L, SidebarPalette.solidArgb(CapsuleTypeValues.BLUE))
        assertEquals(0xFFC8770AL, SidebarPalette.solidArgb(CapsuleTypeValues.ORANGE))
        assertEquals(0xFF1E8E3EL, SidebarPalette.solidArgb(CapsuleTypeValues.GREEN))
        assertEquals(0xFFD5383DL, SidebarPalette.solidArgb(CapsuleTypeValues.RED))
        assertEquals(0xFFE8B90CL, SidebarPalette.solidArgb(CapsuleTypeValues.YELLOW))
    }

    @Test
    fun inkColors_whiteExceptYellowDeep() {
        val white = 0xFFFFFFFFL
        assertEquals(white, SidebarPalette.inkArgb(CapsuleTypeValues.BLUE))
        assertEquals(white, SidebarPalette.inkArgb(CapsuleTypeValues.ORANGE))
        assertEquals(white, SidebarPalette.inkArgb(CapsuleTypeValues.GREEN))
        assertEquals(white, SidebarPalette.inkArgb(CapsuleTypeValues.RED))
        // 黄底深字（R8 对比度兜底）。
        assertEquals(0xFF4A3B00L, SidebarPalette.inkArgb(CapsuleTypeValues.YELLOW))
    }

    @Test
    fun unknownType_fallsBackToBlue() {
        assertEquals(
            SidebarPalette.solidArgb(CapsuleTypeValues.BLUE),
            SidebarPalette.solidArgb("PURPLE"),
        )
        assertEquals(
            SidebarPalette.inkArgb(CapsuleTypeValues.BLUE),
            SidebarPalette.inkArgb(""),
        )
    }
}
