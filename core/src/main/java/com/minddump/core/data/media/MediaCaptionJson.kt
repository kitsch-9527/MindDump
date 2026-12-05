package com.minddump.core.data.media

import org.json.JSONObject

/**
 * 图注（Q19）在 `capsule_media_items.extensions` JSON 里的读写合并（27 号 §4.1）：
 * - 只触碰 caption 键，其他既有键保留（前向兼容位里可能已有别的字段）；
 * - caption 置空/去除时删键，结果为空对象则回 null（列语义：无扩展）。
 * 纯逻辑，无 Android 依赖。
 */
object MediaCaptionJson {

    const val KEY_CAPTION = "caption"

    /** 合并写入图注；[caption] 为空白时等价 [remove]。 */
    fun merge(existing: String?, caption: String): String? {
        if (caption.isBlank()) return remove(existing)
        val json = existing?.let(::parseOrNull) ?: JSONObject()
        json.put(KEY_CAPTION, caption)
        return json.toString()
    }

    /** 读取图注；不存在或空白返回 null。 */
    fun captionOf(existing: String?): String? {
        val json = existing?.let(::parseOrNull) ?: return null
        val caption = json.optString(KEY_CAPTION)
        return caption.ifBlank { null }
    }

    /** 删除图注键；结果为空对象返回 null。 */
    fun remove(existing: String?): String? {
        val json = existing?.let(::parseOrNull) ?: return null
        if (!json.has(KEY_CAPTION)) return existing
        json.remove(KEY_CAPTION)
        return if (json.length() == 0) null else json.toString()
    }

    private fun parseOrNull(raw: String): JSONObject? = try {
        JSONObject(raw)
    } catch (_: Exception) {
        null
    }
}
