package com.minddump.app.web

import com.minddump.service.settings.PermissionAction
import com.minddump.service.settings.PermissionDetail
import com.minddump.service.settings.PermissionId
import com.minddump.service.settings.PermissionSettingsAction
import com.minddump.service.settings.PermissionSnapshot
import com.minddump.service.settings.PermissionState
import com.minddump.service.settings.PermissionStatus
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PermissionStatusJsonTest {

    @Test
    fun `serializes wire contract fields`() {
        val snapshot = PermissionSnapshot(
            checkedAt = 1234L,
            items = listOf(
                PermissionStatus(
                    id = PermissionId.ACCESSIBILITY,
                    state = PermissionState.NEEDS_ATTENTION,
                    action = PermissionAction.OPEN_SETTINGS,
                    settingsAction = PermissionSettingsAction.ACCESSIBILITY,
                    detail = PermissionDetail.A11Y_KEY_FILTER_MISSING,
                    apiLevel = 36,
                ),
            ),
        )

        val json = PermissionStatusJson.toJson(snapshot)
        val item = json.getJSONArray("items").getJSONObject(0)

        assertEquals(1234L, json.getLong("checkedAt"))
        assertEquals("accessibility", item.getString("id"))
        assertEquals("needs_attention", item.getString("state"))
        assertEquals(false, item.getBoolean("granted"))
        assertEquals("open_settings", item.getString("action"))
        assertEquals("accessibility", item.getString("settingsAction"))
        assertEquals("a11y_key_filter_missing", item.getString("detail"))
        assertEquals(36, item.getInt("apiLevel"))
    }

    @Test
    fun `granted and not applicable are serialized as granted`() {
        val snapshot = PermissionSnapshot(
            checkedAt = 1L,
            items = listOf(
                PermissionStatus(
                    id = PermissionId.EXACT_ALARM,
                    state = PermissionState.NOT_APPLICABLE,
                    apiLevel = 30,
                ),
            ),
        )

        val item = PermissionStatusJson.toJson(snapshot).getJSONArray("items").getJSONObject(0)

        assertEquals(true, item.getBoolean("granted"))
        assertEquals("not_applicable", item.getString("state"))
    }

    @Test
    fun `parseIds returns null when omitted`() {
        assertNull(PermissionStatusJson.parseIds(null))
    }

    @Test
    fun `parseIds parses whitelist order`() {
        val ids = JSONArray()
            .put("microphone")
            .put("camera")
            .put("notifications")

        assertEquals(
            listOf(
                PermissionId.MICROPHONE,
                PermissionId.CAMERA,
                PermissionId.NOTIFICATIONS,
            ),
            PermissionStatusJson.parseIds(ids),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parseIds rejects unknown permission`() {
        PermissionStatusJson.parseIds(JSONArray().put("storage"))
    }

    @Test
    fun `null settingsAction and detail become JSON null`() {
        val snapshot = PermissionSnapshot(
            checkedAt = 1L,
            items = listOf(
                PermissionStatus(
                    id = PermissionId.MICROPHONE,
                    state = PermissionState.GRANTED,
                    apiLevel = 34,
                ),
            ),
        )

        val item = PermissionStatusJson.toJson(snapshot).getJSONArray("items").getJSONObject(0)

        assertEquals(true, item.isNull("settingsAction"))
        assertEquals(true, item.isNull("detail"))
        assertEquals("none", item.getString("action"))
    }

    @Test
    fun `json object is valid and round-trips through toString`() {
        val snapshot = PermissionSnapshot(
            checkedAt = 9L,
            items = listOf(
                PermissionStatus(
                    id = PermissionId.CAMERA,
                    state = PermissionState.DENIED,
                    action = PermissionAction.REQUEST,
                    detail = PermissionDetail.CAMERA_DENIED,
                    apiLevel = 34,
                ),
            ),
        )

        val parsed = JSONObject(PermissionStatusJson.toJson(snapshot).toString())

        assertEquals(1, parsed.getJSONArray("items").length())
    }
}
