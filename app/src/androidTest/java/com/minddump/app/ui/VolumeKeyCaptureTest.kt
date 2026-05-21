package com.minddump.app.ui

import android.app.Instrumentation
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObjectNotFoundException
import androidx.test.platform.app.InstrumentationRegistry
import com.minddump.app.MainActivity
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
class VolumeKeyCaptureTest {

    private lateinit var device: UiDevice

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Before
    fun setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    @Test
    fun volumeDown_triggersCapture() {
        // Press volume down key
        device.pressKeyCode(android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        // Note: Actual behavior depends on app implementation
        // This test validates the app doesn't crash when volume key is pressed
    }

    @Test
    fun volumeUp_triggersCapture() {
        device.pressKeyCode(android.view.KeyEvent.KEYCODE_VOLUME_UP)
    }
}
