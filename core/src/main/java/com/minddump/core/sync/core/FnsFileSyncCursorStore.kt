package com.minddump.core.sync.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.fnsFileSyncCursorDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fns_file_sync_cursor",
)

/**
 * Persists the last FNS `FileSync` cursor (`lastTime`) across sessions.
 */
class FnsFileSyncCursorStore(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.fnsFileSyncCursorDataStore)

    suspend fun getLastTimeMillis(): Long =
        dataStore.data.first()[Keys.FILE_LAST_TIME_MS] ?: 0L

    suspend fun advanceIfGreater(candidateMillis: Long) {
        if (candidateMillis <= 0L) return
        dataStore.edit { prefs ->
            val cur = prefs[Keys.FILE_LAST_TIME_MS] ?: 0L
            if (candidateMillis > cur) {
                prefs[Keys.FILE_LAST_TIME_MS] = candidateMillis
            }
        }
    }

    /** Reads the note path prefix persisted at the last successful sync. */
    suspend fun getLastPrefix(): String =
        dataStore.data.first()[Keys.LAST_PREFIX] ?: ""

    /**
     * Persists [prefix], [lastTimeMs], and the current prefix; returns true if the prefix changed
     * from the previously stored value (triggers full resync).
     */
    suspend fun setPrefix(prefix: String): Boolean {
        val newPrefix = prefix.trim('/').ifBlank { "MindDump" }
        var changed = false
        dataStore.edit { prefs ->
            val old = prefs[Keys.LAST_PREFIX] ?: ""
            if (old.isNotEmpty() && old != newPrefix) {
                prefs[Keys.FILE_LAST_TIME_MS] = 0L
                changed = true
            }
            prefs[Keys.LAST_PREFIX] = newPrefix
        }
        return changed
    }

    suspend fun resetLastTime() {
        dataStore.edit { prefs ->
            prefs[Keys.FILE_LAST_TIME_MS] = 0L
        }
    }

    private object Keys {
        val FILE_LAST_TIME_MS = longPreferencesKey("file_last_time_ms")
        val LAST_PREFIX = stringPreferencesKey("last_prefix")
    }
}
