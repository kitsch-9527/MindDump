package com.minddump.core.data.jot

import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.sync.core.JotBlock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Pure builder for FNS JotBlock format — constructing outbound blocks,
 * parsing inbound tags, and managing format-level concerns.
 *
 * All methods are synchronous and dependency-free (no DAO, no I/O).
 * Callers are responsible for loading entities and media items before calling.
 */
class JotBlockBuilder @Inject constructor() {

    private val jotTimestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /**
     * Builds a [JotBlock] for outbound sync from a capsule entity and its media items.
     *
     * **Attachment format:**
     * - `attachments` = `CapsuleMediaItem.remotePath`，格式 `MindDump/attachments/{uuid}.{ext}`
     * - `attachmentTypes` = 由 MIME 类型判定，`"image"` 或 `"file"`
     * - `content` = 纯用户正文，不含附件路径（附件通过独立字段传递）
     */
    fun buildJotBlockForOutbound(
        entity: FlashCapsuleEntity,
        mediaItems: List<CapsuleMediaItemEntity>,
        path: String,
        useFixedTag: Boolean,
        fixedTag: String,
    ): JotBlock {
        val zone = ZoneId.systemDefault()
        val createdAt = Instant.ofEpochMilli(entity.createdAt).atZone(zone).format(jotTimestampFormatter)
        val updatedAt = Instant.ofEpochMilli(entity.updatedAt).atZone(zone).format(jotTimestampFormatter)
        val dateStr = Instant.ofEpochMilli(entity.createdAt).atZone(zone).format(DateTimeFormatter.BASIC_ISO_DATE)
        val timeStr = Instant.ofEpochMilli(entity.createdAt).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm:ss"))
        val tags = mergeOutboundJotTags(entity.tags, entity.capsuleType, useFixedTag, fixedTag)
        val attachments = mediaItems.mapNotNull { it.remotePath?.takeIf { rp -> rp.isNotBlank() } }
        val attachmentTypes = mediaItems.map { mi ->
            if (mi.mimeType.startsWith("image/")) "image" else "file"
        }
        return JotBlock(
            id = entity.id,
            createdAt = createdAt,
            updatedAt = updatedAt,
            date = dateStr,
            time = timeStr,
            content = entity.content,
            tags = tags,
            source = entity.attributionSource.orEmpty(),
            attachments = attachments,
            attachmentTypes = attachmentTypes,
            deleted = false,
            filePath = path,
        )
    }

    /**
     * Builds the outbound tag list by:
     * 1. Decoding user tags from entity JSON
     * 2. Removing any existing jot type tags (they'll be re-derived from the current capsuleType)
     * 3. Adding the jot type tag matching [capsuleType]
     * 4. Appending [fixedTag] if [useFixedTag] is set
     */
    fun mergeOutboundJotTags(
        entityTagsJson: String?,
        capsuleType: String,
        useFixedTag: Boolean = false,
        fixedTag: String = "",
    ): List<String> {
        val userTags = decodeJotTagsJson(entityTagsJson)
        var result = userTags.filter { it !in CAPSULE_TYPE_TO_JOT_TYPE_TAG.values }
        val typeTag = CAPSULE_TYPE_TO_JOT_TYPE_TAG[capsuleType]
        if (typeTag != null) {
            result = result + typeTag
        }
        if (useFixedTag && fixedTag.isNotBlank()) {
            val clean = fixedTag.trim().replace(Regex("^#+"), "")
            if (clean.isNotEmpty() && clean !in result) {
                result = result + clean
            }
        }
        return result
    }

    /**
     * Derives the [CapsuleType] and remaining tags (JSON) from jot block tags for inbound sync.
     *
     * Scans [jotTags] for a type-matching tag (e.g. `闪念/重要` -> [CapsuleType.IMPORTANT]),
     * removes it from the tags list, and returns the parsed [CapsuleType] with remaining tags as JSON.
     */
    fun deriveInboundCapsuleTypeAndTagsJson(
        jotTags: List<String>,
        fallbackCapsuleType: String = CapsuleType.FLASH.name,
    ): Pair<String, String?> {
        val remaining = mutableListOf<String>()
        var resolvedType = fallbackCapsuleType
        for (tag in jotTags) {
            val mapped = TYPE_TAG_BY_JOT_TAG[tag]
            if (mapped != null) {
                resolvedType = mapped
            } else {
                remaining.add(tag)
            }
        }
        return resolvedType to encodeJotTagsJson(remaining)
    }

    /**
     * Maps a MIME type to the corresponding file extension for outbound attachment paths.
     */
    fun mimeTypeToOutboundExt(mimeType: String): String {
        return when {
            mimeType == "image/jpeg" || mimeType == "image/jpg" -> ".jpg"
            mimeType == "image/png" -> ".png"
            mimeType == "image/gif" -> ".gif"
            mimeType == "image/webp" -> ".webp"
            mimeType == "image/svg+xml" -> ".svg"
            mimeType.startsWith("audio/") -> ".wav"
            mimeType.startsWith("video/") -> ".mp4"
            else -> ".bin"
        }
    }

    /**
     * Returns the capsule's `updatedAt` in `yyyy-MM-dd HH:mm:ss` format for
     * comparison against remote jot block timestamps.
     */
    fun localJotTs(entity: FlashCapsuleEntity): String {
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(entity.updatedAt).atZone(zone).format(jotTimestampFormatter)
    }

    /**
     * Parses a `yyyy-MM-dd HH:mm:ss` timestamp string to epoch milliseconds.
     * Returns null on parse failure.
     */
    fun parseJotTimestampToMillis(timestamp: String): Long? {
        return runCatching {
            LocalDateTime.parse(timestamp, jotTimestampFormatter)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    /**
     * Extracts YYYYMMDD day key from a jot vault path.
     */
    fun jotDayKeyFromRemotePath(
        path: String,
        notePathPrefix: String,
        filenameFormat: String,
    ): String? {
        val p = path.trim().replace('\\', '/')
        val prefix = notePathPrefix.trim().replace('\\', '/').trim('/')
        val format = filenameFormat.ifBlank { "mindump-{date}.md" }
        // Split on {date} to escape each literal part individually,
        // then insert the capture group between them. This works with
        // Regex.escape's \Q...\E quoting style used in Kotlin >= 2.x.
        val parts = format.split("{date}", limit = 2)
        val regexStr = if (parts.size == 2) {
            "^${Regex.escape(prefix)}/${Regex.escape(parts[0])}(\\d{8})${Regex.escape(parts[1])}$"
        } else {
            "^${Regex.escape(prefix)}/${Regex.escape(format)}$"
        }
        val regex = Regex(regexStr, RegexOption.IGNORE_CASE)
        return regex.matchEntire(p)?.groupValues?.getOrNull(1)
    }

    /**
     * Extracts capsule ID from a remote note path.
     * e.g. "notes/abc123.md" -> "abc123"
     */
    fun parseCapsuleIdFromRemotePath(path: String): String? {
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        return name.takeIf { it.isNotEmpty() }
    }

    /**
     * Serializes tag list to a JSON array string. Returns null if empty.
     *
     * Uses simple string building to avoid Android org.json stubs in unit tests.
     */
    fun encodeJotTagsJson(tags: List<String>): String? {
        if (tags.isEmpty()) return null
        return tags.joinToString(",", "[", "]") { "\"${it.replace("\"", "\\\"")}\"" }
    }

    /**
     * Deserializes a JSON array string to a tag list. Returns empty list on null/blank/malformed.
     *
     * Uses simple regex parsing to avoid Android org.json stubs in unit tests.
     */
    fun decodeJotTagsJson(tagsJson: String?): List<String> {
        if (tagsJson.isNullOrBlank()) return emptyList()
        return runCatching {
            JSON_STRING_LIST_REGEX.findAll(tagsJson).map { it.groupValues[1] }.toList()
        }.getOrDefault(emptyList())
    }

    companion object {
        /** Matches `"value"` inside a JSON array of strings. */
        private val JSON_STRING_LIST_REGEX = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")


        /** Jot type tag -> CapsuleType mapping for inbound sync. */
        val TYPE_TAG_BY_JOT_TAG: Map<String, String> = mapOf(
            "闪念/笔记" to CapsuleType.FLASH.name,
            "闪念/重要" to CapsuleType.IMPORTANT.name,
            "闪念/待办" to CapsuleType.TODO.name,
            "闪念/聊天" to CapsuleType.CHAT.name,
            "闪念/灵感" to CapsuleType.INSPIRATION.name,
        )

        /** CapsuleType -> jot type tag for outbound sync. */
        val CAPSULE_TYPE_TO_JOT_TYPE_TAG: Map<String, String> = mapOf(
            CapsuleType.FLASH.name to "闪念/笔记",
            CapsuleType.IMPORTANT.name to "闪念/重要",
            CapsuleType.TODO.name to "闪念/待办",
            CapsuleType.CHAT.name to "闪念/聊天",
            CapsuleType.INSPIRATION.name to "闪念/灵感",
        )
    }
}
