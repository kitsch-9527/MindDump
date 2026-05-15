package com.minddump.core.sync.core

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.minddump.core.sync.ws.FnsWebSocketTransport
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

/**
 * Tests for [FnsPullProcessor].
 *
 * Covers:
 * - PullSessionEnds tracking
 * - dispatchInboundFrame routing for FileSync and NoteSync frames
 * - NoteSyncEnd + FileSyncEnd exit condition
 * - Edge cases (empty payload, unknown actions)
 */
class FnsPullProcessorTest {

    private lateinit var capsuleRepository: com.minddump.core.data.CapsuleRepository
    private lateinit var appFilesDir: File
    private lateinit var noteSyncStore: FnsNoteSyncCursorStore
    private lateinit var fileSyncStore: FnsFileSyncCursorStore
    private lateinit var wsTransport: FnsWebSocketTransport
    private lateinit var pushProcessor: FnsPushProcessor
    private lateinit var pullProcessor: FnsPullProcessor
    private lateinit var attachmentTransfer: FnsAttachmentTransfer
    private lateinit var noteCursorDs: DataStore<Preferences>
    private lateinit var fileCursorDs: DataStore<Preferences>

    @Before
    fun setup() {
        appFilesDir = File(System.getProperty("java.io.tmpdir"), "fns_pull_test_${System.nanoTime()}")
        appFilesDir.mkdirs()
        noteCursorDs = createTempPrefStore()
        fileCursorDs = createTempPrefStore()
        noteSyncStore = FnsNoteSyncCursorStore(noteCursorDs)
        fileSyncStore = FnsFileSyncCursorStore(fileCursorDs)
        wsTransport = FnsWebSocketTransport(OkHttpClient.Builder().build())
        capsuleRepository = createTestRepository(appFilesDir)
        pushProcessor = FnsPushProcessor(capsuleRepository, noteSyncStore, fileSyncStore, appFilesDir, "1.0")
        pullProcessor = FnsPullProcessor(capsuleRepository, noteSyncStore, fileSyncStore, pushProcessor)
        attachmentTransfer = FnsAttachmentTransfer(capsuleRepository, appFilesDir, wsTransport)
    }

    private fun createTempPrefStore(): DataStore<Preferences> {
        val dir = File(System.getProperty("java.io.tmpdir"), "fns_ds_${UUID.randomUUID()}")
        dir.mkdirs()
        return PreferenceDataStoreFactory.create(
            produceFile = { File(dir, "store.preferences_pb") },
        )
    }

    // ---------------------------------------------------------------
    // PullSessionEnds
    // ---------------------------------------------------------------

    @Test
    fun `PullSessionEnds defaults to false`() {
        val ends = FnsPullProcessor.PullSessionEnds()
        assertFalse("noteSyncEnd should be false initially", ends.noteSyncEnd)
        assertFalse("fileSyncEnd should be false initially", ends.fileSyncEnd)
    }

    @Test
    fun `PullSessionEnds can be marked done`() {
        val ends = FnsPullProcessor.PullSessionEnds()
        ends.noteSyncEnd = true
        ends.fileSyncEnd = true
        assertTrue("noteSyncEnd should be true", ends.noteSyncEnd)
        assertTrue("fileSyncEnd should be true", ends.fileSyncEnd)
    }

    // ---------------------------------------------------------------
    // dispatchInboundFrame — FileSync
    // ---------------------------------------------------------------

    @Test
    fun `dispatchInboundFrame FileSyncEnd advances cursor`() = runTest {
        val settings = createTestSettings()
        val pullEnds = FnsPullProcessor.PullSessionEnds()
        val payload = """{"lastFileSyncTime":1000}"""
        val done = pullProcessor.dispatchInboundFrame(
            action = com.minddump.core.sync.protocol.FnsFileSyncAction.FILE_SYNC_END,
            payloadJson = payload,
            settings = settings,
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = pullEnds,
            attachmentTransfer = attachmentTransfer,
        )
        // With only fileSyncEnd, should not exit pull because noteSyncEnd is still false
        assertFalse("Should not exit pull (noteSyncEnd still false)", done)
        assertTrue("fileSyncEnd should be true", pullEnds.fileSyncEnd)
        assertFalse("noteSyncEnd should be false", pullEnds.noteSyncEnd)
        // Check cursor advancement
        val cursor = fileSyncStore.getLastTimeMillis()
        assertTrue("File sync cursor should be 1000, was $cursor", cursor >= 1000)
    }

    @Test
    fun `dispatchInboundFrame FileSyncEnd with both ends exits pull`() = runTest {
        val settings = createTestSettings()
        val pullEnds = FnsPullProcessor.PullSessionEnds()
        pullEnds.noteSyncEnd = true // pre-set note end
        val payload = """{"lastFileSyncTime":1000}"""
        val done = pullProcessor.dispatchInboundFrame(
            action = com.minddump.core.sync.protocol.FnsFileSyncAction.FILE_SYNC_END,
            payloadJson = payload,
            settings = settings,
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = pullEnds,
            attachmentTransfer = attachmentTransfer,
        )
        assertTrue("Should exit pull when both ends received", done)
    }

    @Test
    fun `dispatchInboundFrame FileSync is no-op`() = runTest {
        val done = pullProcessor.dispatchInboundFrame(
            action = com.minddump.core.sync.protocol.FnsFileSyncAction.FILE_SYNC,
            payloadJson = """{"context":"c1","vault":"v"}""",
            settings = createTestSettings(),
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = null,
            attachmentTransfer = attachmentTransfer,
        )
        assertFalse("FileSync init should not exit pull", done)
    }

    // ---------------------------------------------------------------
    // dispatchInboundFrame — NoteSync
    // ---------------------------------------------------------------

    @Test
    fun `dispatchInboundFrame NoteSyncEnd advances cursor`() = runTest {
        val settings = createTestSettings()
        val pullEnds = FnsPullProcessor.PullSessionEnds()
        val payload = """{"lastTime":2000}"""
        val done = pullProcessor.dispatchInboundFrame(
            action = "NoteSyncEnd",
            payloadJson = payload,
            settings = settings,
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = pullEnds,
            attachmentTransfer = attachmentTransfer,
        )
        assertFalse("Should not exit pull (fileSyncEnd still false)", done)
        assertTrue("noteSyncEnd should be true", pullEnds.noteSyncEnd)
        val cursor = noteSyncStore.getLastTimeMillis()
        assertTrue("Note sync cursor should be >= 2000, was $cursor", cursor >= 2000)
    }

    @Test
    fun `dispatchInboundFrame NoteSyncEnd with both ends exits pull`() = runTest {
        val settings = createTestSettings()
        val pullEnds = FnsPullProcessor.PullSessionEnds()
        pullEnds.fileSyncEnd = true // pre-set file end
        val payload = """{"lastTime":2000}"""
        val done = pullProcessor.dispatchInboundFrame(
            action = "NoteSyncEnd",
            payloadJson = payload,
            settings = settings,
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = pullEnds,
            attachmentTransfer = attachmentTransfer,
        )
        assertTrue("Should exit pull when both ends received", done)
    }

    @Test
    fun `dispatchInboundFrame NoteSyncMtime does not exit pull`() = runTest {
        val done = pullProcessor.dispatchInboundFrame(
            action = "NoteSyncMtime",
            payloadJson = """{"lastTime":3000}""",
            settings = createTestSettings(),
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = null,
            attachmentTransfer = attachmentTransfer,
        )
        assertFalse("NoteSyncMtime should not exit pull", done)
        // Cursor should advance
        val cursor = noteSyncStore.getLastTimeMillis()
        assertTrue("Note cursor should be >= 3000, was $cursor", cursor >= 3000)
    }

    // ---------------------------------------------------------------
    // dispatchInboundFrame — Unknown actions
    // ---------------------------------------------------------------

    @Test
    fun `dispatchInboundFrame unknown action is ignored`() = runTest {
        val done = pullProcessor.dispatchInboundFrame(
            action = "SomeUnknownAction",
            payloadJson = """{"key":"val"}""",
            settings = createTestSettings(),
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = null,
            attachmentTransfer = attachmentTransfer,
        )
        assertFalse("Unknown action should not exit pull", done)
    }

    @Test
    fun `dispatchInboundFrame Authorization action is ignored`() = runTest {
        val done = pullProcessor.dispatchInboundFrame(
            action = "Authorization",
            payloadJson = """{"key":"val"}""",
            settings = createTestSettings(),
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = null,
            attachmentTransfer = attachmentTransfer,
        )
        assertFalse("Authorization should not exit pull", done)
    }

    // ---------------------------------------------------------------
    // dispatchInboundFrame — null pullExit
    // ---------------------------------------------------------------

    @Test
    fun `dispatchInboundFrame with null pullExit never exits`() = runTest {
        val settings = createTestSettings()
        // Even with both ends, null pullExit means we don't track
        val payload = """{"lastTime":9999}"""
        val done = pullProcessor.dispatchInboundFrame(
            action = "NoteSyncEnd",
            payloadJson = payload,
            settings = settings,
            send = { _, _ -> true },
            inboundLogTag = "test",
            pullExit = null,
            attachmentTransfer = attachmentTransfer,
        )
        assertFalse("null pullExit should never exit pull", done)
    }

    @Test
    fun `verify module creation`() {
        assertNotNull(pullProcessor)
        assertNotNull(attachmentTransfer)
        assertNotNull(pushProcessor)
    }
}
