package com.minddump.app.web.usecase

import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.settings.VolumeTriggerKey
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SettingsUseCasesTest {

    private lateinit var settingsStore: TriggerSettingsStore
    private lateinit var settingsUseCases: SettingsUseCases

    @Before
    fun setup() {
        settingsStore = mockk(relaxUnitFun = true)
        settingsUseCases = SettingsUseCases(settingsStore)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `getAppSettings returns hardcoded values`() {
        val settings = settingsUseCases.getAppSettings()
        assertEquals("light", settings.theme)
        assertEquals("BLUE", settings.defaultCapsuleType)
        assertEquals(true, settings.markdownEnabled)
    }

    @Test
    fun `getSettings returns settings from store`() = runBlocking {
        val triggerSettings = TriggerSettings(
            isVolumeTriggerEnabled = true,
            longPressThresholdMs = 500L,
            volumeTriggerKey = VolumeTriggerKey.VOLUME_UP,
            enableFnsSync = true,
            showSmartSidebarHandle = true,
        )
        every { settingsStore.settingsFlow } returns flowOf(triggerSettings)

        val result = settingsUseCases.getSettings()
        assertEquals(true, result.isVolumeTriggerEnabled)
        assertEquals(500L, result.longPressThresholdMs)
        assertEquals("volume_up", result.volumeTriggerKey.dbValue)
        assertEquals(true, result.enableFnsSync)
        assertEquals(true, result.showSmartSidebarHandle)
    }

    @Test
    fun `updateSettings calls settingsStore`() = runBlocking {
        coEvery { settingsStore.updateSettings("""{"isVolumeTriggerEnabled":true}""") } returns Unit

        settingsUseCases.updateSettings("""{"isVolumeTriggerEnabled":true}""")
        coVerify { settingsStore.updateSettings("""{"isVolumeTriggerEnabled":true}""") }
    }
}
