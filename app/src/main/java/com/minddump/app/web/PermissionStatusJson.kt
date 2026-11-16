package com.minddump.app.web

import com.minddump.service.settings.PermissionId
import com.minddump.service.settings.PermissionSnapshot
import com.minddump.service.settings.PermissionStatus
import org.json.JSONArray
import org.json.JSONObject

/**
 * 权限状态 JSON 契约（08 号 §4.3 / 06 号计划 §4.2）。
 *
 * 纯映射，便于 app 单测锁定 wire 字段；Bridge 只负责调用与异常转换。
 */
object PermissionStatusJson {

    fun toJson(snapshot: PermissionSnapshot): JSONObject = JSONObject()
        .put("checkedAt", snapshot.checkedAt)
        .put("items", JSONArray(snapshot.items.map(::itemToJson)))

    fun itemToJson(item: PermissionStatus): JSONObject = JSONObject()
        .put("id", item.id.wireName)
        .put("state", item.state.wireName)
        .put("granted", item.granted)
        .put("action", item.action.wireName)
        .put("settingsAction", item.settingsAction ?: JSONObject.NULL)
        .put("detail", item.detail ?: JSONObject.NULL)
        .put("apiLevel", item.apiLevel)

    /**
     * `ids` 省略时返回 null（读取全部）；未知 ID 直接失败，避免前端拼写错误被静默吞掉。
     */
    fun parseIds(raw: JSONArray?): List<PermissionId>? {
        if (raw == null) return null
        return (0 until raw.length()).map { index ->
            val value = raw.optString(index, "")
            PermissionId.fromWire(value)
                ?: throw IllegalArgumentException("unknown_permission:$value")
        }
    }
}
