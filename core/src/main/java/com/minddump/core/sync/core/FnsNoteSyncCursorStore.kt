package com.minddump.core.sync.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.fnsNoteSyncCursorDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fns_note_sync_cursor",
)

/**
 * Persists the last FNS `NoteSync` cursor (`lastTime`) across sessions.
 * Values are monotonic merges from server payloads (`NoteSyncMtime`, `NoteSyncModify`, ...).
 */
class FnsNoteSyncCursorStore(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.fnsNoteSyncCursorDataStore)

    suspend fun getLastTimeMillis(): Long =
        dataStore.data.first()[Keys.LAST_TIME_MS] ?: 0L

    suspend fun advanceIfGreater(candidateMillis: Long) {
        if (candidateMillis <= 0L) return
        dataStore.edit { prefs ->
            val cur = prefs[Keys.LAST_TIME_MS] ?: 0L
            if (candidateMillis > cur) {
                prefs[Keys.LAST_TIME_MS] = candidateMillis
            }
        }
    }

    suspend fun resetLastTime() {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_TIME_MS] = 0L
        }
    }

    private object Keys {
        val LAST_TIME_MS = longPreferencesKey("last_time_ms")
    }
}
