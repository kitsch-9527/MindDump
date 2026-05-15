package com.minddump.core.data.jot

import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.CapsuleType
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.sync.core.JotBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class JotBlockBuilderTest {

    private lateinit var builder: JotBlockBuilder

    @Before
    fun setup() {
        builder = JotBlockBuilder()
    }

    // ---------------------------------------------------------------
    // mergeOutboundJotTags
    // ---------------------------------------------------------------

    @Test
    fun `mergeOutboundJotTags with FLASH type adds type tag`() {
        val tags = builder.mergeOutboundJotTags(
            entityTagsJson = null,
            capsuleType = CapsuleType.FLASH.name,
        )
        assertEquals(listOf("闪念/笔记"), tags)
    }

    @Test
    fun `mergeOutboundJotTags preserves user tags and adds type tag`() {
        val tags = builder.mergeOutboundJotTags(
            entityTagsJson = """["user/tag1","user/tag2"]""",
            capsuleType = CapsuleType.IMPORTANT.name,
        )
        assertEquals(listOf("user/tag1", "user/tag2", "闪念/重要"), tags)
    }

    @Test
    fun `mergeOutboundJotTags replaces old type tag when capsuleType changes`() {
        val tags = builder.mergeOutboundJotTags(
            entityTagsJson = """["user/tag","闪念/笔记"]""",
            capsuleType = CapsuleType.IMPORTANT.name,
        )
        // "闪念/笔记" should be removed, "闪念/重要" added
        assertEquals(listOf("user/tag", "闪念/重要"), tags)
    }

    @Test
    fun `mergeOutboundJotTags with fixedTag appends it`() {
        val tags = builder.mergeOutboundJotTags(
            entityTagsJson = null,
            capsuleType = CapsuleType.TODO.name,
            useFixedTag = true,
            fixedTag = "project/alpha",
        )
        assertEquals(listOf("闪念/待办", "project/alpha"), tags)
    }

    @Test
    fun `mergeOutboundJotTags cleans hash prefix from fixedTag`() {
        val tags = builder.mergeOutboundJotTags(
            entityTagsJson = null,
            capsuleType = CapsuleType.FLASH.name,
            useFixedTag = true,
            fixedTag = "#my-tag",
        )
        assertEquals(listOf("闪念/笔记", "my-tag"), tags)
    }

    @Test
    fun `mergeOutboundJotTags deduplicates fixedTag`() {
        val tags = builder.mergeOutboundJotTags(
            entityTagsJson = """["my-tag"]""",
            capsuleType = CapsuleType.FLASH.name,
            useFixedTag = true,
            fixedTag = "my-tag",
        )
        assertEquals(listOf("my-tag", "闪念/笔记"), tags)
    }

    @Test
    fun `mergeOutboundJotTags ignores fixedTag when useFixedTag is false`() {
        val tags = builder.mergeOutboundJotTags(
            entityTagsJson = null,
            capsuleType = CapsuleType.FLASH.name,
            useFixedTag = false,
            fixedTag = "should-not-appear",
        )
        assertEquals(listOf("闪念/笔记"), tags)
    }

    // ---------------------------------------------------------------
    // deriveInboundCapsuleTypeAndTagsJson
    // ---------------------------------------------------------------

    @Test
    fun `deriveInboundCapsuleTypeAndTagsJson maps type tag`() {
        val (type, tags) = builder.deriveInboundCapsuleTypeAndTagsJson(
            jotTags = listOf("闪念/重要", "user/foo"),
        )
        assertEquals(CapsuleType.IMPORTANT.name, type)
        assertEquals("""["user/foo"]""", tags)
    }

    @Test
    fun `deriveInboundCapsuleTypeAndTagsJson uses fallback when no type tag`() {
        val (type, tags) = builder.deriveInboundCapsuleTypeAndTagsJson(
            jotTags = listOf("user/foo", "user/bar"),
            fallbackCapsuleType = CapsuleType.CHAT.name,
        )
        assertEquals(CapsuleType.CHAT.name, type)
        assertEquals("""["user/foo","user/bar"]""", tags)
    }

    @Test
    fun `deriveInboundCapsuleTypeAndTagsJson returns null tags when only type tag`() {
        val (type, tags) = builder.deriveInboundCapsuleTypeAndTagsJson(
            jotTags = listOf("闪念/灵感"),
        )
        assertEquals(CapsuleType.INSPIRATION.name, type)
        assertNull(tags)
    }

    @Test
    fun `deriveInboundCapsuleTypeAndTagsJson handles empty tags`() {
        val (type, tags) = builder.deriveInboundCapsuleTypeAndTagsJson(
            jotTags = emptyList(),
            fallbackCapsuleType = CapsuleType.FLASH.name,
        )
        assertEquals(CapsuleType.FLASH.name, type)
        assertNull(tags)
    }

    @Test
    fun `deriveInboundCapsuleTypeAndTagsJson last type tag wins`() {
        val (type, tags) = builder.deriveInboundCapsuleTypeAndTagsJson(
            jotTags = listOf("闪念/笔记", "闪念/待办"),
        )
        // "闪念/待办" maps to TODO, which is after FLASH in the list
        assertEquals(CapsuleType.TODO.name, type)
        assertNull(tags)
    }

    // ---------------------------------------------------------------
    // mimeTypeToOutboundExt
    // ---------------------------------------------------------------

    @Test
    fun `mimeTypeToOutboundExt maps image types correctly`() {
        assertEquals(".jpg", builder.mimeTypeToOutboundExt("image/jpeg"))
        assertEquals(".jpg", builder.mimeTypeToOutboundExt("image/jpg"))
        assertEquals(".png", builder.mimeTypeToOutboundExt("image/png"))
        assertEquals(".gif", builder.mimeTypeToOutboundExt("image/gif"))
        assertEquals(".webp", builder.mimeTypeToOutboundExt("image/webp"))
        assertEquals(".svg", builder.mimeTypeToOutboundExt("image/svg+xml"))
    }

    @Test
    fun `mimeTypeToOutboundExt maps audio and video`() {
        assertEquals(".wav", builder.mimeTypeToOutboundExt("audio/wav"))
        assertEquals(".wav", builder.mimeTypeToOutboundExt("audio/mpeg"))
        assertEquals(".mp4", builder.mimeTypeToOutboundExt("video/mp4"))
    }

    @Test
    fun `mimeTypeToOutboundExt defaults to bin for unknown types`() {
        assertEquals(".bin", builder.mimeTypeToOutboundExt("application/pdf"))
        assertEquals(".bin", builder.mimeTypeToOutboundExt("text/plain"))
    }

    // ---------------------------------------------------------------
    // parseJotTimestampToMillis
    // ---------------------------------------------------------------

    @Test
    fun `parseJotTimestampToMillis parses valid timestamp`() {
        val millis = builder.parseJotTimestampToMillis("2024-01-15 10:30:00")
        assertNotNull(millis)
        assertTrue("should be positive", millis!! > 0)
    }

    @Test
    fun `parseJotTimestampToMillis returns null for invalid format`() {
        assertNull(builder.parseJotTimestampToMillis("not-a-timestamp"))
        assertNull(builder.parseJotTimestampToMillis(""))
        assertNull(builder.parseJotTimestampToMillis("2024/01/15 10:30:00"))
    }

    // ---------------------------------------------------------------
    // jotDayKeyFromRemotePath
    // ---------------------------------------------------------------

    @Test
    fun `jotDayKeyFromRemotePath extracts day key`() {
        val key = builder.jotDayKeyFromRemotePath(
            path = "notes/20240115.md",
            notePathPrefix = "notes",
            filenameFormat = "{date}.md",
        )
        assertEquals("20240115", key)
    }

    @Test
    fun `jotDayKeyFromRemotePath handles mindump format`() {
        val key = builder.jotDayKeyFromRemotePath(
            path = "vault/MindDump/mindump-20240115.md",
            notePathPrefix = "vault/MindDump",
            filenameFormat = "mindump-{date}.md",
        )
        assertEquals("20240115", key)
    }

    @Test
    fun `jotDayKeyFromRemotePath returns null for non-matching path`() {
        val key = builder.jotDayKeyFromRemotePath(
            path = "some/other/file.txt",
            notePathPrefix = "notes",
            filenameFormat = "{date}.md",
        )
        assertNull(key)
    }

    @Test
    fun `jotDayKeyFromRemotePath handles backslash paths`() {
        val key = builder.jotDayKeyFromRemotePath(
            path = "notes\\20240115.md",
            notePathPrefix = "notes",
            filenameFormat = "{date}.md",
        )
        assertEquals("20240115", key)
    }

    @Test
    fun `jotDayKeyFromRemotePath uses default filenameFormat when blank`() {
        val key = builder.jotDayKeyFromRemotePath(
            path = "vault/MindDump/mindump-20240115.md",
            notePathPrefix = "vault/MindDump",
            filenameFormat = "",
        )
        assertEquals("20240115", key)
    }

    // ---------------------------------------------------------------
    // parseCapsuleIdFromRemotePath
    // ---------------------------------------------------------------

    @Test
    fun `parseCapsuleIdFromRemotePath extracts id from path`() {
        assertEquals("abc123", builder.parseCapsuleIdFromRemotePath("notes/abc123.md"))
    }

    @Test
    fun `parseCapsuleIdFromRemotePath handles nested paths`() {
        assertEquals("capsule-id", builder.parseCapsuleIdFromRemotePath("vault/notes/capsule-id.md"))
    }

    @Test
    fun `parseCapsuleIdFromRemotePath returns null for empty name`() {
        assertNull(builder.parseCapsuleIdFromRemotePath("notes/.md"))
    }

    // ---------------------------------------------------------------
    // encodeJotTagsJson
    // ---------------------------------------------------------------

    @Test
    fun `encodeJotTagsJson serializes non-empty list`() {
        assertEquals("""["a","b"]""", builder.encodeJotTagsJson(listOf("a", "b")))
    }

    @Test
    fun `encodeJotTagsJson returns null for empty list`() {
        assertNull(builder.encodeJotTagsJson(emptyList()))
    }

    // ---------------------------------------------------------------
    // decodeJotTagsJson
    // ---------------------------------------------------------------

    @Test
    fun `decodeJotTagsJson parses valid JSON`() {
        assertEquals(listOf("a", "b"), builder.decodeJotTagsJson("""["a","b"]"""))
    }

    @Test
    fun `decodeJotTagsJson returns empty for null or blank`() {
        assertTrue(builder.decodeJotTagsJson(null).isEmpty())
        assertTrue(builder.decodeJotTagsJson("").isEmpty())
        assertTrue(builder.decodeJotTagsJson("  ").isEmpty())
    }

    @Test
    fun `decodeJotTagsJson returns empty for malformed JSON`() {
        assertTrue(builder.decodeJotTagsJson("[invalid json}").isEmpty())
    }

    // ---------------------------------------------------------------
    // localJotTs
    // ---------------------------------------------------------------

    @Test
    fun `localJotTs formats timestamp correctly`() {
        val now = System.currentTimeMillis()
        val entity = FlashCapsuleEntity(
            id = "test",
            content = "test",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "test",
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = "NOTE",
        )
        val ts = builder.localJotTs(entity)
        // Should match yyyy-MM-dd HH:mm:ss pattern
        assertTrue("timestamp should match expected format", ts.matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
    }

    // ---------------------------------------------------------------
    // buildJotBlockForOutbound
    // ---------------------------------------------------------------

    @Test
    fun `buildJotBlockForOutbound creates basic jot block`() {
        val now = System.currentTimeMillis()
        val entity = FlashCapsuleEntity(
            id = "capsule-1",
            content = "Hello world",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "manual",
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = "NOTE",
        )

        val block = builder.buildJotBlockForOutbound(
            entity = entity,
            mediaItems = emptyList(),
            path = "notes/capsule-1.md",
            useFixedTag = false,
            fixedTag = "",
        )

        assertEquals("capsule-1", block.id)
        assertEquals("Hello world", block.content)
        assertEquals(listOf("闪念/笔记"), block.tags)
        assertTrue(block.attachments.isEmpty())
        assertTrue(block.attachmentTypes.isEmpty())
        assertEquals("notes/capsule-1.md", block.filePath)
        assertNotNull(block.createdAt)
        assertNotNull(block.updatedAt)
        assertNotNull(block.date)
        assertNotNull(block.time)
    }

    @Test
    fun `buildJotBlockForOutbound includes media attachments`() {
        val now = System.currentTimeMillis()
        val entity = FlashCapsuleEntity(
            id = "capsule-2",
            content = "With media",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "manual",
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = "NOTE",
        )
        val mediaItems = listOf(
            CapsuleMediaItemEntity(
                capsuleId = "capsule-2",
                uri = "file:///path/to/img.jpg",
                mimeType = "image/jpeg",
                width = 100,
                height = 200,
                sizeBytes = 1024,
                sortOrder = 0,
                createdAt = now,
                updatedAt = now,
                remotePath = "attachments/uuid.jpg",
            ),
            CapsuleMediaItemEntity(
                capsuleId = "capsule-2",
                uri = "file:///path/to/audio.wav",
                mimeType = "audio/wav",
                width = null,
                height = null,
                sizeBytes = 4096,
                sortOrder = 1,
                createdAt = now,
                updatedAt = now,
                remotePath = "attachments/uuid2.wav",
            ),
        )

        val block = builder.buildJotBlockForOutbound(
            entity = entity,
            mediaItems = mediaItems,
            path = "notes/capsule-2.md",
            useFixedTag = false,
            fixedTag = "",
        )

        assertEquals(listOf("attachments/uuid.jpg", "attachments/uuid2.wav"), block.attachments)
        assertEquals(listOf("image", "file"), block.attachmentTypes)
    }

    @Test
    fun `buildJotBlockForOutbound maps correct attachment type for different MIME types`() {
        val now = System.currentTimeMillis()
        val entity = FlashCapsuleEntity(
            id = "capsule-3",
            content = "Media types",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "manual",
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = "NOTE",
        )
        val mediaItems = listOf(
            CapsuleMediaItemEntity(
                capsuleId = "capsule-3", uri = "", mimeType = "image/png",
                width = null, height = null, sizeBytes = null,
                sortOrder = 0, createdAt = now, updatedAt = now,
                remotePath = "attach/1.png",
            ),
            CapsuleMediaItemEntity(
                capsuleId = "capsule-3", uri = "", mimeType = "video/mp4",
                width = null, height = null, sizeBytes = null,
                sortOrder = 1, createdAt = now, updatedAt = now,
                remotePath = "attach/2.mp4",
            ),
            CapsuleMediaItemEntity(
                capsuleId = "capsule-3", uri = "", mimeType = "application/pdf",
                width = null, height = null, sizeBytes = null,
                sortOrder = 2, createdAt = now, updatedAt = now,
                remotePath = "attach/3.pdf",
            ),
        )

        val block = builder.buildJotBlockForOutbound(
            entity = entity, mediaItems = mediaItems,
            path = "notes/capsule-3.md", useFixedTag = false, fixedTag = "",
        )

        assertEquals(listOf("image", "file", "file"), block.attachmentTypes)
    }

    @Test
    fun `buildJotBlockForOutbound with fixed tag includes it`() {
        val now = System.currentTimeMillis()
        val entity = FlashCapsuleEntity(
            id = "capsule-4",
            content = "Tagged",
            capsuleType = CapsuleType.FLASH.name,
            inputMethod = InputMethodValues.MANUAL,
            triggerSource = "manual",
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
            syncStatus = SyncStatusValues.LOCAL_ONLY,
            contentMode = "NOTE",
        )

        val block = builder.buildJotBlockForOutbound(
            entity = entity, mediaItems = emptyList(),
            path = "notes/capsule-4.md",
            useFixedTag = true, fixedTag = "project/alpha",
        )

        assertTrue("fixed tag should be present", block.tags.contains("project/alpha"))
        assertTrue("type tag should be present", block.tags.contains("闪念/笔记"))
    }
}
