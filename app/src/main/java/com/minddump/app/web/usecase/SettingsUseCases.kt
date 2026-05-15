package com.minddump.app.web.usecase

import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Hardcoded application settings exposed to the frontend.
 */
data class AppSettings(
    val theme: String = "light",
    val defaultCapsuleType: String = "BLUE",
    val markdownEnabled: Boolean = true,
)

/**
 * Use-cases for reading and writing application settings.
 *
 * All methods are [suspend] functions; callers should bridge with [kotlinx.coroutines.runBlocking].
 */
@Singleton
class SettingsUseCases @Inject constructor(
    private val settingsStore: TriggerSettingsStore,
) {

    /**
     * Returns the hardcoded app-level settings.
     */
    fun getAppSettings(): AppSettings = AppSettings()

    /**
     * Returns the current trigger settings from the settings store.
     */
    suspend fun getSettings(): TriggerSettings =
        settingsStore.settingsFlow.first()

    /**
     * Updates settings via the settings store using a JSON string payload.
     */
    suspend fun updateSettings(json: String) {
        settingsStore.updateSettings(json)
    }
}
