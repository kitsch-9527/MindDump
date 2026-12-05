package com.example.minddump.trigger.service.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class CapsuleOverlayModePolicyTest {

    @Test
    fun defaultShowMode_isInput() {
        assertEquals(CapsuleOverlayMode.Input, defaultCapsuleOverlayShowMode())
    }

    @Test
    fun fallbackAfterFailedFeedOverlay_isInput() {
        assertEquals(CapsuleOverlayMode.Input, capsuleOverlayFallbackToInputMode())
    }
}
