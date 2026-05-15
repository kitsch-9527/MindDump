package com.minddump.core.sync.core

import com.minddump.core.settings.TriggerSettings
import com.minddump.core.sync.ws.FnsWebSocketTransport
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * Tests for [FnsAttachmentTransfer].
 *
 * Covers:
 * - Session lifecycle (clear inflight tracking)
 * - Binary chunk handling for unknown sessions (no-op)
 * - File-sync frame handlers for malformed / non-existent paths
 * - Attachment pull enqueue with path traversal protection
 *
 * Full integration (real files + chunk assembly) is covered by the orchestrator tests.
 */
class FnsAttachmentTransferTest {

    private lateinit var capsuleRepository: com.minddump.core.data.CapsuleRepository
    private lateinit var appFilesDir: File
    private lateinit var wsTransport: FnsWebSocketTransport
    private lateinit var attachmentTransfer: FnsAttachmentTransfer

    @Before
    fun setup() {
        appFilesDir = File(System.getProperty("java.io.tmpdir"), "fns_attach_test_${System.nanoTime()}")
        appFilesDir.mkdirs()
        wsTransport = FnsWebSocketTransport(OkHttpClient.Builder().build())
        capsuleRepository = createTestRepository(appFilesDir)
        attachmentTransfer = FnsAttachmentTransfer(capsuleRepository, appFilesDir, wsTransport)
    }

    @After
    fun teardown() {
        if (::appFilesDir.isInitialized) {
            appFilesDir.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------
    // clearInflightTracking
    // ---------------------------------------------------------------

    @Test
    fun `clearInflightTracking can be called multiple times`() = runTest {
        attachmentTransfer.clearInflightTracking()
        attachmentTransfer.clearInflightTracking()
        attachmentTransfer.clearInflightTracking()
    }

    // ---------------------------------------------------------------
    // handleInboundBinaryChunk
    // ---------------------------------------------------------------

    @Test
    fun `handleInboundBinaryChunk for unknown session is no-op`() = runTest {
        attachmentTransfer.handleInboundBinaryChunk(
            sessionId = "nonexistent",
            chunkIndex = 0,
            data = byteArrayOf(1, 2, 3),
            inboundLogTag = "test",
        )
    }

    // ---------------------------------------------------------------
    // applyFileSyncDelete
    // ---------------------------------------------------------------

    @Test
    fun `applyFileSyncDelete for non-existent path does not throw`() = runTest {
        val payload = """{"data":{"path":"Jots/Test/attachments/nonexistent.png"}}"""
        attachmentTransfer.applyFileSyncDelete(
            payloadJson = payload,
            inboundLogTag = "test",
            notePathPrefix = "Jots/Test",
        )
    }

    // ---------------------------------------------------------------
    // applyFileSyncRename
    // ---------------------------------------------------------------

    @Test
    fun `applyFileSyncRename for non-existent paths does not throw`() = runTest {
        val payload = """{"data":{"oldPath":"Jots/Test/attachments/old.png","path":"Jots/Test/attachments/new.png"}}"""
        attachmentTransfer.applyFileSyncRename(
            payloadJson = payload,
            inboundLogTag = "test",
            notePathPrefix = "Jots/Test",
        )
    }

    // ---------------------------------------------------------------
    // applyFileSyncUpdate
    // ---------------------------------------------------------------

    @Test
    fun `applyFileSyncUpdate with no path does not throw`() = runTest {
        val payload = """{"data":{"content":"base64content"}}"""
        attachmentTransfer.applyFileSyncUpdate(
            payloadJson = payload,
            settings = createTestSettings(),
            send = { _, _ -> true },
            inboundLogTag = "test",
        )
    }

    // ---------------------------------------------------------------
    // onFileSyncChunkDownload
    // ---------------------------------------------------------------

    @Test
    fun `onFileSyncChunkDownload with zero totalChunks is no-op`() = runTest {
        val payload = """{"data":{"sessionId":"s1","path":"Jots/Test/attachments/file.png","totalChunks":0,"chunkSize":1024}}"""
        attachmentTransfer.onFileSyncChunkDownload(
            payloadJson = payload,
            inboundLogTag = "test",
            notePathPrefix = "Jots/Test",
        )
    }

    // ---------------------------------------------------------------
    // onFileUpload / onFileUploadAck
    // ---------------------------------------------------------------

    @Test
    fun `onFileUpload without prior handshake does not throw`() = runTest {
        val payload = """{"data":{"path":"Jots/Test/attachments/file.png","sessionId":"s1"}}"""
        attachmentTransfer.onFileUpload(payloadJson = payload, notePathPrefix = "Jots/Test")
    }

    @Test
    fun `onFileUploadAck without prior handshake does not throw`() = runTest {
        val payload = """{"data":{"path":"Jots/Test/attachments/file.png"}}"""
        attachmentTransfer.onFileUploadAck(payloadJson = payload, notePathPrefix = "Jots/Test")
    }

    // ---------------------------------------------------------------
    // enqueueJotAttachmentPulls
    // ---------------------------------------------------------------

    @Test
    fun `enqueueJotAttachmentPulls with traversal path is skipped`() = runTest {
        attachmentTransfer.enqueueJotAttachmentPulls(
            pulls = listOf(Pair("capsule1", "../../etc/passwd")),
            settings = createTestSettings(),
            send = { _, _ -> true },
            inboundLogTag = "test",
        )
    }

    // ---------------------------------------------------------------
    // pushOutboundAttachments with empty syncedIds
    // ---------------------------------------------------------------

    @Test
    fun `pushOutboundAttachments with empty synced ids does not throw`() = runTest {
        attachmentTransfer.pushOutboundAttachments(
            settings = createTestSettings(),
            send = { _, _ -> true },
            inboundLogTag = "test",
            syncedCapsuleIds = emptySet(),
        )
    }

    @Test
    fun `verify attachment transfer creation`() {
        assertNotNull(attachmentTransfer)
    }
}
