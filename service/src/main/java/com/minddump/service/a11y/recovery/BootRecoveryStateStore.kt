package com.minddump.service.a11y.recovery

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.minddump.service.a11y.recovery.model.BootRecoveryState
import com.minddump.service.a11y.recovery.model.RecoveryState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bootRecoveryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "boot_recovery_state"
)

class BootRecoveryStateStore(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.bootRecoveryDataStore)

    val stateFlow: Flow<BootRecoveryState> = dataStore.data.map(::preferencesToState)

    suspend fun update(transform: (BootRecoveryState) -> BootRecoveryState) {
        dataStore.edit { preferences ->
            val current = preferencesToState(preferences)
            val updated = transform(current)
            preferences[LAST_BOOT_CHECK_AT] = updated.lastBootCheckAt
            preferences[LAST_RECOVERY_STATE] = updated.lastRecoveryState.name
            preferences[PENDING_IN_APP_PROMPT] = updated.pendingInAppPrompt
            preferences[LAST_PROMPT_AT] = updated.lastPromptAt
            preferences[LAST_NOTIFICATION_POST_RESULT] = updated.lastNotificationPostResult
        }
    }

    suspend fun setPendingInAppPrompt(pending: Boolean) {
        update { current ->
            current.copy(pendingInAppPrompt = pending)
        }
    }

    suspend fun markPromptShown(nowMillis: Long) {
        update { current ->
            current.copy(
                pendingInAppPrompt = false,
                lastPromptAt = nowMillis
            )
        }
    }

    private fun preferencesToState(preferences: Preferences): BootRecoveryState {
        return BootRecoveryState(
            lastBootCheckAt = preferences[LAST_BOOT_CHECK_AT] ?: 0L,
            lastRecoveryState = preferences[LAST_RECOVERY_STATE]
                ?.let { value -> RecoveryState.entries.firstOrNull { it.name == value } }
                ?: RecoveryState.HEALTHY,
            pendingInAppPrompt = preferences[PENDING_IN_APP_PROMPT] ?: false,
            lastPromptAt = preferences[LAST_PROMPT_AT] ?: 0L,
            lastNotificationPostResult = preferences[LAST_NOTIFICATION_POST_RESULT] ?: ""
        )
    }

    private companion object {
        val LAST_BOOT_CHECK_AT = longPreferencesKey("lastBootCheckAt")
        val LAST_RECOVERY_STATE = stringPreferencesKey("lastRecoveryState")
        val PENDING_IN_APP_PROMPT = booleanPreferencesKey("pendingInAppPrompt")
        val LAST_PROMPT_AT = longPreferencesKey("lastPromptAt")
        val LAST_NOTIFICATION_POST_RESULT = stringPreferencesKey("lastNotificationPostResult")
    }
}
