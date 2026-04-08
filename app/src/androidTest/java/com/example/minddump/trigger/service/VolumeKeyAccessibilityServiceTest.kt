package com.example.minddump.trigger.service

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VolumeKeyAccessibilityServiceTest {
    @Test
    fun appContext_isAccessible() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.example.minddump", appContext.packageName)
    }

    @Test
    fun accessibilityServiceClass_exists() {
        val clazz = Class.forName("com.example.minddump.trigger.service.VolumeKeyAccessibilityService")
        assertNotNull(clazz)
    }

    @Test
    fun capsuleOverlayController_class_isLoadable() {
        val clazz = Class.forName("com.example.minddump.trigger.service.overlay.CapsuleOverlayController")
        assertNotNull(clazz)
    }

}
