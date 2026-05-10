package com.minddump.service.sidebar

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.smartSidebarSlotsDataStore: androidx.datastore.core.DataStore<Preferences> by preferencesDataStore(
    name = "smart_sidebar_slots"
)

enum class SmartSidebarSlotAppendResult {
    Added,
    Duplicate,
    MaxSlots,
}

class SmartSidebarSlotStore(
    private val dataStore: androidx.datastore.core.DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.smartSidebarSlotsDataStore)

    val slotsFlow: Flow<List<SmartSidebarSlot>> = dataStore.data.map { preferences ->
        decodeSlots(preferences[SLOTS_JSON] ?: "[]")
    }

    suspend fun tryAppend(slot: SmartSidebarSlot): SmartSidebarSlotAppendResult {
        var outcome = SmartSidebarSlotAppendResult.Added
        dataStore.edit { preferences ->
            val current = decodeSlots(preferences[SLOTS_JSON] ?: "[]")
            if (current.any { it.dedupeKey() == slot.dedupeKey() }) {
                outcome = SmartSidebarSlotAppendResult.Duplicate
                return@edit
            }
            if (current.size >= MAX_SLOTS) {
                outcome = SmartSidebarSlotAppendResult.MaxSlots
                return@edit
            }
            val next = current + slot
            preferences[SLOTS_JSON] = encodeSlots(next)
        }
        return outcome
    }

    suspend fun remove(slot: SmartSidebarSlot) {
        dataStore.edit { preferences ->
            val current = decodeSlots(preferences[SLOTS_JSON] ?: "[]")
            val next = current.filterNot { it.dedupeKey() == slot.dedupeKey() }
            if (next.size != current.size) {
                preferences[SLOTS_JSON] = encodeSlots(next)
            }
        }
    }

    private companion object {
        val SLOTS_JSON = stringPreferencesKey("slots_json")
        const val MAX_SLOTS = 8

        fun encodeSlots(slots: List<SmartSidebarSlot>): String {
            val arr = JSONArray()
            for (s in slots) {
                arr.put(
                    JSONObject().apply {
                        put("packageName", s.packageName)
                        put("className", s.className ?: JSONObject.NULL)
                        put("label", s.label)
                        if (s.shortcutId != null) put("shortcutId", s.shortcutId)
                        if (s.shortcutIntentUri != null) put("shortcutIntentUri", s.shortcutIntentUri)
                    }
                )
            }
            return arr.toString()
        }

        fun decodeSlots(json: String): List<SmartSidebarSlot> {
            return try {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val pkg = o.optString("packageName", "").trim()
                        if (pkg.isEmpty()) continue
                        val cls = o.optString("className", "").trim().ifEmpty { null }
                        val label = o.optString("label", "").trim().ifEmpty { pkg }
                        val sid = o.optString("shortcutId", "").trim().ifEmpty { null }
                        val suri = o.optString("shortcutIntentUri", "").trim().ifEmpty { null }
                        add(
                            SmartSidebarSlot(
                                packageName = pkg,
                                className = cls,
                                label = label,
                                shortcutId = sid,
                                shortcutIntentUri = suri,
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
