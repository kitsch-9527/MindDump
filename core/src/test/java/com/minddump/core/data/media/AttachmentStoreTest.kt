package com.minddump.core.data.media

import java.io.ByteArrayInputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AttachmentStoreTest {

    private lateinit var tempDir: File
    private lateinit var store: AttachmentStore

    @Before
    fun setUp() {
        tempDir = createTempDir("attach_store_test_")
        store = AttachmentStore(tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `stage jpeg stream creates file at attachments slash sha256 dot jpg`() = runBlocking {
        val imageBytes = fakeJpegBytes()
        val result = store.stage(ByteArrayInputStream(imageBytes), "image/jpeg")

        assertTrue(result.isSuccess)
        val staged = result.getOrThrow()
        assertEquals("image/jpeg", staged.mimeType)
        assertEquals(imageBytes.size.toLong(), staged.sizeBytes)
        assertTrue(staged.relativePath.startsWith("attachments/"))
        assertTrue(staged.relativePath.endsWith(".jpg"))
        assertTrue(staged.fileUri.startsWith("file:"))

        val target = File(tempDir, staged.relativePath)
        assertTrue("staged file should exist", target.isFile)
        assertEquals(imageBytes.size.toLong(), target.length())
    }

    @Test
    fun `stage same content twice returns identical path`() = runBlocking {
        val imageBytes = fakeJpegBytes()
        val input1 = ByteArrayInputStream(imageBytes)
        val input2 = ByteArrayInputStream(imageBytes)

        val r1 = store.stage(input1, "image/jpeg")
        val r2 = store.stage(input2, "image/jpeg")

        assertTrue(r1.isSuccess)
        assertTrue(r2.isSuccess)
        assertEquals(r1.getOrThrow().relativePath, r2.getOrThrow().relativePath)
        assertEquals(r1.getOrThrow().sha256, r2.getOrThrow().sha256)

        // Only one file on disk
        val target = File(tempDir, r1.getOrThrow().relativePath)
        assertTrue(target.isFile)
        assertEquals(imageBytes.size.toLong(), target.length())
    }

    @Test
    fun `stage empty stream returns failure`() = runBlocking {
        val result = store.stage(ByteArrayInputStream(byteArrayOf()), "image/jpeg")
        assertTrue("empty stream should fail", result.isFailure)
    }

    @Test
    fun `stage png uses correct extension`() = runBlocking {
        val data = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val result = store.stage(ByteArrayInputStream(data), "image/png")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().relativePath.endsWith(".png"))
    }

    @Test
    fun `stage webp uses correct extension`() = runBlocking {
        val data = byteArrayOf(0x52, 0x49, 0x46, 0x46)
        val result = store.stage(ByteArrayInputStream(data), "image/webp")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().relativePath.endsWith(".webp"))
    }

    @Test
    fun `extensionForMime maps heic and heif before jpeg conversion`() {
        assertEquals("heic", AttachmentStore.extensionForMime("image/heic"))
        assertEquals("heif", AttachmentStore.extensionForMime("image/heif"))
    }

    @Test
    fun `stage avif uses correct extension`() = runBlocking {
        val result = store.stage(ByteArrayInputStream(byteArrayOf(0x00, 0x01)), "image/avif")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().relativePath.endsWith(".avif"))
    }

    @Test
    fun `stage large stream copies full content and leaves no temp file`() = runBlocking {
        val data = ByteArray(2 * 1024 * 1024) { (it % 251).toByte() }
        val result = store.stage(ByteArrayInputStream(data), "image/jpeg")

        assertTrue(result.isSuccess)
        val staged = result.getOrThrow()
        assertEquals(data.size.toLong(), staged.sizeBytes)
        val attachDir = File(tempDir, "attachments")
        assertEquals(1, attachDir.listFiles()?.count { it.isFile })
    }

    @Test
    fun `stage from byte array works same as stream`() = runBlocking {
        val imageBytes = fakeJpegBytes()
        val fromStream = store.stage(ByteArrayInputStream(imageBytes), "image/jpeg")
        val fromBytes = store.stage(imageBytes, "image/jpeg")

        assertTrue(fromStream.isSuccess)
        assertTrue(fromBytes.isSuccess)
        assertEquals(fromStream.getOrThrow().sha256, fromBytes.getOrThrow().sha256)
        assertEquals(fromStream.getOrThrow().relativePath, fromBytes.getOrThrow().relativePath)
    }

    @Test
    fun `stage bmp uses bmp extension`() = runBlocking {
        val result = store.stage(ByteArrayInputStream(byteArrayOf(0x00)), "image/bmp")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().relativePath.endsWith(".bmp"))
    }

    @Test
    fun `stage video mp4 uses mp4 extension`() = runBlocking {
        val result = store.stage(ByteArrayInputStream(byteArrayOf(0x00)), "video/mp4")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().relativePath.endsWith(".mp4"))
    }

    @Test
    fun `stage audio wav uses wav extension`() = runBlocking {
        val result = store.stage(ByteArrayInputStream(byteArrayOf(0x00)), "audio/wav")
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().relativePath.endsWith(".wav"))
    }

    @Test
    fun `stage unknown mime type returns failure`() = runBlocking {
        val result = store.stage(ByteArrayInputStream(byteArrayOf(0x00)), "application/pdf")
        assertTrue("unknown mime should fail", result.isFailure)
    }

    private fun fakeJpegBytes(): ByteArray {
        // Minimal valid JPEG (SOI + EOI markers)
        return byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
            0x01, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
            0xFF.toByte(), 0xD9.toByte(),
        )
    }
}
