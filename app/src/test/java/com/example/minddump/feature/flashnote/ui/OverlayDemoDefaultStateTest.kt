package com.example.minddump.feature.flashnote.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayDemoDefaultStateTest {

    @Test
    fun prototypeOverlay_startsExpanded() {
        assertEquals(OverlayDemoState.Expanded, defaultOverlayDemoInitialState())
    }
}
