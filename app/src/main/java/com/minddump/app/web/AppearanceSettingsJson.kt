package com.minddump.app.web

import com.minddump.core.settings.MAX_GLASS_ALPHA
import com.minddump.core.settings.MIN_GLASS_ALPHA
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.coerceDefaultCapsuleType
import com.minddump.core.settings.coerceGlassAlpha
import com.minddump.core.settings.coerceTheme
import org.json.JSONObject

/**
 * α3：外观三字段（glassAlpha/theme/defaultCapsuleType）的 JSON 通道纯映射。
 * getSettings 下发 + updateSettings patch 吸收；非法值一律 coerce 吸收，绝不抛异常。
 * 原生（MindDumpGlass.alpha）与 SPA（--md-glass-alpha）共用同一来源（R-07 单源）。
 */
object AppearanceSettingsJson {

    fun toJson(s: TriggerSettings): JSONObject =
        JSONObject()
            .put("glassAlpha", s.glassAlpha.toDouble())
            .put("glassAlphaMin", MIN_GLASS_ALPHA.toDouble())
            .put("glassAlphaMax", MAX_GLASS_ALPHA.toDouble())
            .put("theme", s.theme)
            .put("defaultCapsuleType", s.defaultCapsuleType)

    /**
     * 从 patch 中吸收外观字段，返回更新后的 [TriggerSettings]。
     * patch 缺省字段保持 base 原值；越界/非法值经 coerce 钳制或回默认。
     */
    fun applyPatch(patch: JSONObject, base: TriggerSettings): TriggerSettings = base.copy(
        glassAlpha = if (patch.has("glassAlpha") && !patch.isNull("glassAlpha")) {
            coerceGlassAlpha(patch.getDouble("glassAlpha").toFloat())
        } else {
            base.glassAlpha
        },
        theme = if (patch.has("theme") && !patch.isNull("theme")) {
            coerceTheme(patch.optString("theme"))
        } else {
            base.theme
        },
        defaultCapsuleType = if (patch.has("defaultCapsuleType") && !patch.isNull("defaultCapsuleType")) {
            coerceDefaultCapsuleType(patch.optString("defaultCapsuleType"))
        } else {
            base.defaultCapsuleType
        },
    )
}
