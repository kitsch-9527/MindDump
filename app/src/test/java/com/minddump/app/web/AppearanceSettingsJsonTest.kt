package com.minddump.app.web

import com.minddump.core.settings.TriggerSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * α3：外观设置 JSON 映射纯对象测试（getSettings/updateSettings 通道的外观三字段）。
 * 依据：08 号 §6.2 双方法 JSON 通道 + D-05 外观字段；非法 patch 值必须被 coerce 吸收而非崩溃。
 */
class AppearanceSettingsJsonTest {

    @Test
    fun `tojson includes appearance fields with defaults`() {
        val json = AppearanceSettingsJson.toJson(TriggerSettings())
        assertEquals(0.78, json.getDouble("glassAlpha"), 1e-6)
        assertEquals("auto", json.getString("theme"))
        assertEquals("BLUE", json.getString("defaultCapsuleType"))
    }

    @Test
    fun `tojson carries coerce bounds for glass slider`() {
        val json = AppearanceSettingsJson.toJson(TriggerSettings())
        assertEquals(0.30, json.getDouble("glassAlphaMin"), 1e-6)
        assertEquals(1.00, json.getDouble("glassAlphaMax"), 1e-6)
    }

    @Test
    fun `apply patch updates appearance fields via coerce`() {
        val patch = JSONObject()
            .put("glassAlpha", 0.45)
            .put("theme", "dark")
            .put("defaultCapsuleType", "GREEN")
        val updated = AppearanceSettingsJson.applyPatch(patch, TriggerSettings())
        assertEquals(0.45f, updated.glassAlpha)
        assertEquals("dark", updated.theme)
        assertEquals("GREEN", updated.defaultCapsuleType)
    }

    @Test
    fun `apply patch clamps illegal glass alpha`() {
        val updated = AppearanceSettingsJson.applyPatch(JSONObject().put("glassAlpha", 9.9), TriggerSettings())
        assertEquals(1.00f, updated.glassAlpha)
        val floor = AppearanceSettingsJson.applyPatch(JSONObject().put("glassAlpha", 0.01), TriggerSettings())
        assertEquals(0.30f, floor.glassAlpha)
    }

    @Test
    fun `apply patch ignores illegal theme and type without crashing`() {
        val patch = JSONObject()
            .put("theme", "neon")
            .put("defaultCapsuleType", "CHAT")
        val updated = AppearanceSettingsJson.applyPatch(patch, TriggerSettings())
        assertEquals("auto", updated.theme)
        assertEquals("BLUE", updated.defaultCapsuleType)
    }

    @Test
    fun `apply patch without appearance keys leaves values untouched`() {
        val base = TriggerSettings(glassAlpha = 0.55f, theme = "light", defaultCapsuleType = "RED")
        val updated = AppearanceSettingsJson.applyPatch(JSONObject().put("autoCleanupImages", false), base)
        assertEquals(0.55f, updated.glassAlpha)
        assertEquals("light", updated.theme)
        assertEquals("RED", updated.defaultCapsuleType)
        // applyPatch 仅负责外观三字段；其他字段原样透传 base（由桥侧各自 setter 处理）。
        assertEquals(base.autoCleanupImages, updated.autoCleanupImages)
    }

    @Test
    fun `json roundtrip preserves appearance`() {
        val patched = AppearanceSettingsJson.applyPatch(
            JSONObject().put("glassAlpha", 0.62).put("theme", "dark").put("defaultCapsuleType", "YELLOW"),
            TriggerSettings(),
        )
        val json = AppearanceSettingsJson.toJson(patched)
        assertEquals(0.62, json.getDouble("glassAlpha"), 1e-6)
        assertEquals("dark", json.getString("theme"))
        assertEquals("YELLOW", json.getString("defaultCapsuleType"))
        assertTrue(json.has("glassAlphaMin"))
    }
}
