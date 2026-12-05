package com.minddump.core.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.json.JSONObject

/**
 * 图注 extensions JSON 读写（27 号 Q19）：caption 挂 `capsule_media_items.extensions` 的
 * caption 键——合并只触碰该键、其他键保留；caption 置空 = 删键。纯逻辑，org.json 真实依赖。
 */
class MediaCaptionJsonTest {

    @Test
    fun `merge into null extensions writes caption key`() {
        val json = MediaCaptionJson.merge(existing = null, caption = "重点看第三段")

        assertEquals("重点看第三段", JSONObject(json).optString("caption"))
    }

    @Test
    fun `merge preserves unrelated keys already in extensions`() {
        val existing = """{"source":"screenshot","v":1}"""

        val json = JSONObject(MediaCaptionJson.merge(existing, caption = "白板"))

        assertEquals("白板", json.optString("caption"))
        assertEquals("screenshot", json.optString("source"))
    }

    @Test
    fun `merge overwrites an existing caption`() {
        val existing = """{"caption":"旧说明"}"""

        val json = JSONObject(MediaCaptionJson.merge(existing, caption = "新说明"))

        assertEquals("新说明", json.optString("caption"))
    }

    @Test
    fun `captionOf reads back the caption and null for absent or blank`() {
        assertEquals("说明", MediaCaptionJson.captionOf("""{"caption":"说明"}"""))
        assertNull(MediaCaptionJson.captionOf(null))
        assertNull(MediaCaptionJson.captionOf("""{"source":"x"}"""))
        assertNull(MediaCaptionJson.captionOf("""{"caption":""}"""))
    }

    @Test
    fun `remove deletes the caption key and collapses empty extensions`() {
        assertNull(MediaCaptionJson.remove(null))
        assertNull(MediaCaptionJson.remove("""{"caption":"x"}"""))
        assertEquals("y", JSONObject(MediaCaptionJson.remove("""{"caption":"x","source":"y"}""")).optString("source"))
    }

    @Test
    fun `merge with blank caption removes the key`() {
        assertNull(MediaCaptionJson.merge("""{"caption":"x"}""", caption = "  "))
    }
}
