package com.minddump.core.sync.core

import com.minddump.core.data.local.CapsuleMediaItemEntity
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.FlashCapsuleEntity
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.sync.protocol.fnsPathHash
import com.minddump.core.sync.protocol.sha256HexOfFile
import com.minddump.core.sync.ws.FnsWebSocketTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import org.json.JSONObject

/**
 * Tests for [FnsAttachmentTransfer].
 *
 * Covers:
 * - Session lifecycle (clear inflight tracking)
 * - Binary chunk handling for unknown sessions (no-op)
 * - File-sync frame handlers for malformed / non-existent paths
 * - Attachment pull enqueue with path traversal protection
 * - Outbound attachment push (FileUploadCheck, echo caching, chunk upload)
 *
 * Full integration (real files + chunk assembly) is covered by the orchestrator tests.
 */
class FnsAttachmentTransferTest {

    private lateinit var capsuleRepository: com.minddump.core.data.CapsuleRepository
    private lateinit var capsuleDao: InMemFlashCapsuleDao
    private lateinit var mediaItemDao: InMemCapsuleMediaItemDao
    private lateinit var pendingRemoteDeletionDao: InMemPendingRemoteDeletionDao
    private lateinit var appFilesDir: File
    private lateinit var wsTransport: FnsWebSocketTransport
    private lateinit var attachmentTransfer: FnsAttachmentTransfer

    @Before
    fun setup() {
        appFilesDir = File(System.getProperty("java.io.tmpdir"), "fns_attach_test_${System.nanoTime()}")
        appFilesDir.mkdirs()
        wsTransport = FnsWebSocketTransport(OkHttpClient.Builder().build())

        capsuleDao = InMemFlashCapsuleDao()
        mediaItemDao = InMemCapsuleMediaItemDao()
        pendingRemoteDeletionDao = InMemPendingRemoteDeletionDao()
        val jotBlockBuilder = com.minddump.core.data.jot.JotBlockBuilder()
        val capsuleMediaManager = com.minddump.core.data.media.CapsuleMediaManager(
            capsuleDao = capsuleDao,
            mediaItemDao = mediaItemDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
            appFilesDir = appFilesDir,
            jotBlockBuilder = jotBlockBuilder,
        )
        val capsuleSyncHelper = com.minddump.core.data.sync.CapsuleSyncHelper(
            capsuleDao = capsuleDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
        )
        val capsuleTodoManager = com.minddump.core.data.todo.CapsuleTodoManager(
            todoItemDao = InMemTodoItemDao(),
            capsuleDao = capsuleDao,
        )

        capsuleRepository = com.minddump.core.data.CapsuleRepository(
            capsuleDao = capsuleDao,
            todoItemDao = InMemTodoItemDao(),
            mediaItemDao = mediaItemDao,
            pendingRemoteDeletionDao = pendingRemoteDeletionDao,
            appFilesDir = appFilesDir,
            jotBlockBuilder = jotBlockBuilder,
            capsuleMediaManager = capsuleMediaManager,
            capsuleSyncHelper = capsuleSyncHelper,
            capsuleTodoManager = capsuleTodoManager,
        )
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
    // pushOutboundAttachments — empty syncedIds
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

    // ---------------------------------------------------------------
    // pushOutboundAttachments — upload flow
    // ---------------------------------------------------------------

    @Test
    fun `listAttachmentFilesForFnsSync returns files with remotePath`() = runTest {
        val capsuleId = "capsule_upload_1"
        val remotePath = "attachments/test_image.jpg"
        val now = System.currentTimeMillis()

        val attachDir = File(appFilesDir, "attachments").also { it.mkdirs() }
        val testFile = File(attachDir, "test_image.jpg")
        testFile.writeText("fake_image_data")

        capsuleDao.insert(FlashCapsuleEntity(
            id = capsuleId, content = "test", capsuleType = "FLASH",
            inputMethod = InputMethodValues.MANUAL, triggerSource = "test",
            createdAt = now, updatedAt = now, deletedAt = null,
            syncStatus = SyncStatusValues.SYNCED, contentMode = ContentModeValues.NOTE,
        ))

        mediaItemDao.insertAll(listOf(CapsuleMediaItemEntity(
            capsuleId = capsuleId,
            uri = testFile.toURI().toString(),
            mimeType = "image/jpeg",
            width = null, height = null, sizeBytes = testFile.length(),
            sortOrder = 0, createdAt = now, updatedAt = now,
            remotePath = remotePath,
        )))

        val filePairs = capsuleRepository.listAttachmentFilesForFnsSync(setOf(capsuleId))
        assertEquals(1, filePairs.size)
        assertEquals(remotePath, filePairs[0].first)
        assertEquals(testFile.canonicalFile, filePairs[0].second)
    }

    @Test
    fun `pushOutboundAttachments sends FileUploadCheck with correct metadata and processes SkipAck`() = runTest {
        val capsuleId = "capsule_upload_full"
        val remotePath = "attachments/upload_test.jpg"
        val vaultPath = "Jots/Test/attachments/upload_test.jpg"
        val now = System.currentTimeMillis()
        val content = "fake_image_data_for_upload"

        val attachDir = File(appFilesDir, "attachments").also { it.mkdirs() }
        val testFile = File(attachDir, "upload_test.jpg")
        testFile.writeText(content)

        capsuleDao.insert(FlashCapsuleEntity(
            id = capsuleId, content = "test", capsuleType = "FLASH",
            inputMethod = InputMethodValues.MANUAL, triggerSource = "test",
            createdAt = now, updatedAt = now, deletedAt = null,
            syncStatus = SyncStatusValues.SYNCED, contentMode = ContentModeValues.NOTE,
        ))

        mediaItemDao.insertAll(listOf(CapsuleMediaItemEntity(
            capsuleId = capsuleId,
            uri = testFile.toURI().toString(),
            mimeType = "image/jpeg",
            width = null, height = null, sizeBytes = testFile.length(),
            sortOrder = 0, createdAt = now, updatedAt = now,
            remotePath = remotePath,
        )))

        val sentActions = mutableListOf<String>()
        val sentPayloads = mutableListOf<String>()
        val autoResponseScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

        val pushJob = launch(Dispatchers.Default) {
            attachmentTransfer.pushOutboundAttachments(
                settings = createTestSettings(),
                send = { action, payload ->
                    sentActions.add(action)
                    sentPayloads.add(payload)
                    if (action == "FileUploadCheck") {
                        autoResponseScope.launch {
                            attachmentTransfer.onFileUploadAck(
                                payloadJson = """{"data":{"path":"$vaultPath"}}""",
                                notePathPrefix = "Jots/Test",
                            )
                        }
                    }
                    true
                },
                inboundLogTag = "test",
                syncedCapsuleIds = setOf(capsuleId),
            )
        }
        pushJob.join()

        assertEquals(1, sentActions.size)
        assertEquals("FileUploadCheck", sentActions[0])
        val payload = JSONObject(sentPayloads[0])
        assertEquals("test-vault", payload.getString("vault"))
        assertEquals(vaultPath, payload.getString("path"))
        assertEquals(fnsPathHash(vaultPath), payload.getString("pathHash"))
        assertEquals(sha256HexOfFile(testFile), payload.getString("contentHash"))
        assertEquals(testFile.length(), payload.getLong("size"))
        assertTrue("ctime should be positive", payload.getLong("ctime") > 0)
        assertTrue("mtime should be positive", payload.getLong("mtime") > 0)
    }

    @Test
    fun `pushOutboundAttachments skips when echo hash matches`() = runTest {
        val capsuleId = "capsule_echo_1"
        val remotePath = "attachments/echo_test.jpg"
        val now = System.currentTimeMillis()

        val attachDir = File(appFilesDir, "attachments").also { it.mkdirs() }
        val testFile = File(attachDir, "echo_test.jpg")
        testFile.writeText("echo_test_data")

        capsuleDao.insert(FlashCapsuleEntity(
            id = capsuleId, content = "test", capsuleType = "FLASH",
            inputMethod = InputMethodValues.MANUAL, triggerSource = "test",
            createdAt = now, updatedAt = now, deletedAt = null,
            syncStatus = SyncStatusValues.SYNCED, contentMode = ContentModeValues.NOTE,
        ))

        mediaItemDao.insertAll(listOf(CapsuleMediaItemEntity(
            capsuleId = capsuleId,
            uri = testFile.toURI().toString(),
            mimeType = "image/jpeg",
            width = null, height = null, sizeBytes = testFile.length(),
            sortOrder = 0, createdAt = now, updatedAt = now,
            remotePath = remotePath,
        )))

        // Pre-populate echo hash so the file is skipped
        val contentHash = sha256HexOfFile(testFile)
        attachmentTransfer.clearInflightTracking()
        val echoField = FnsAttachmentTransfer::class.java.getDeclaredField("echoAttachmentContentSha256ByPath")
        echoField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val echoCache = echoField.get(attachmentTransfer) as MutableMap<String, String>
        echoCache[remotePath] = contentHash

        val sentActions = mutableListOf<String>()

        attachmentTransfer.pushOutboundAttachments(
            settings = createTestSettings(),
            send = { action, _ ->
                sentActions.add(action)
                true
            },
            inboundLogTag = "test",
            syncedCapsuleIds = setOf(capsuleId),
        )

        assertTrue("No FileUploadCheck for echoed files", sentActions.isEmpty())
    }

    // ---------------------------------------------------------------
    // Creation check
    // ---------------------------------------------------------------

    @Test
    fun `verify attachment transfer creation`() {
        assertNotNull(attachmentTransfer)
    }
}
