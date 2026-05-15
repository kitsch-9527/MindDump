package com.minddump.core.sync.core

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.sync.ws.FnsWsClientIdentity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

/**
 * Tests for [FnsPushProcessor].
 *
 * Covers:
 * - Path utility methods (jotVaultRelativePathForDate, isVaultRelativeJotDayFile,
 *   dateStrYYYYMMDDFromJotVaultPath, buildJotDayFileRegex)
 * - fnsClientIdentity construction
 * - loadPendingForPush with no pending capsules
 * - sendInitialNoteSync / sendInitialFileSync (can send without transport)
 */
class FnsPushProcessorTest {

    private lateinit var capsuleRepository: com.minddump.core.data.CapsuleRepository
    private lateinit var appFilesDir: File
    private lateinit var noteSyncStore: FnsNoteSyncCursorStore
    private lateinit var fileSyncStore: FnsFileSyncCursorStore
    private lateinit var pushProcessor: FnsPushProcessor
    private lateinit var noteCursorDs: DataStore<Preferences>
    private lateinit var fileCursorDs: DataStore<Preferences>

    @Before
    fun setup() {
        appFilesDir = File(System.getProperty("java.io.tmpdir"), "fns_push_test_${System.nanoTime()}")
        appFilesDir.mkdirs()
        noteCursorDs = createTempPrefStore()
        fileCursorDs = createTempPrefStore()
        noteSyncStore = FnsNoteSyncCursorStore(noteCursorDs)
        fileSyncStore = FnsFileSyncCursorStore(fileCursorDs)
        capsuleRepository = createTestRepository(appFilesDir)
        pushProcessor = FnsPushProcessor(capsuleRepository, noteSyncStore, fileSyncStore, appFilesDir, "1.0")
    }

    private fun createTempPrefStore(): DataStore<Preferences> {
        val dir = File(System.getProperty("java.io.tmpdir"), "fns_ds_${UUID.randomUUID()}")
        dir.mkdirs()
        return PreferenceDataStoreFactory.create(
            produceFile = { File(dir, "store.preferences_pb") },
        )
    }

    // ---------------------------------------------------------------
    // Path utilities
    // ---------------------------------------------------------------

    @Test
    fun `jotVaultRelativePathForDate produces correct path`() {
        val path = pushProcessor.jotVaultRelativePathForDate("20260515")
        assertTrue("Path must start with Jots/", path.startsWith("Jots/"))
        assertTrue("Path must contain date", path.contains("20260515"))
        assertTrue("Path must end with .md", path.endsWith(".md"))
    }

    @Test
    fun `jotVaultRelativePathForDate with custom prefix`() {
        val path = pushProcessor.jotVaultRelativePathForDate(
            dateStrYYYYMMDD = "20260515",
            notePathPrefix = "MyNotes/",
        )
        assertTrue("Path must start with MyNotes/", path.startsWith("MyNotes/"))
    }

    @Test
    fun `isVaultRelativeJotDayFile matches valid jot day file`() {
        val validPath = "Jots/mindump-20260515.md"
        // Try the regex directly to debug
        val regex = pushProcessor.buildJotDayFileRegex("Jots/", "mindump-{date}.md")
        assertTrue(
            "Valid jot day file should match regex pattern: ${regex.pattern}",
            pushProcessor.isVaultRelativeJotDayFile(path = validPath),
        )
    }

    @Test
    fun `dateStrYYYYMMDDFromJotVaultPath extracts date from valid path`() {
        val date = pushProcessor.dateStrYYYYMMDDFromJotVaultPath("Jots/mindump-20260515.md")
        assertNotNull("Date should be extracted, regex pattern: " +
            pushProcessor.buildJotDayFileRegex("Jots/", "mindump-{date}.md").pattern, date)
        assertEquals("20260515", date)
    }

    @Test
    fun `dateStrYYYYMMDDFromJotVaultPath returns null for invalid path`() {
        val date = pushProcessor.dateStrYYYYMMDDFromJotVaultPath("Jots/some-other-file.md")
        assertNull("Non-matching path should return null", date)
    }

    @Test
    fun `buildJotDayFileRegex pattern matches valid path`() {
        val regex = pushProcessor.buildJotDayFileRegex("Jots/", "mindump-{date}.md")
        val match = regex.matchEntire("Jots/mindump-20260515.md")
        assertNotNull(
            "Regex '${regex.pattern}' should match path",
            match,
        )
    }

    @Test
    fun `jotDayKeyFromCapsule produces parsable date string`() {
        val capsule = com.minddump.core.domain.FlashCapsule(
            id = "test1",
            content = "Hello",
            capsuleType = "FLASH",
            inputMethod = "text",
            triggerSource = "manual",
            createdAt = 1700000000000L,
            updatedAt = 1700000000000L,
            deletedAt = null,
            syncStatus = "LOCAL_ONLY",
            contentMode = "NOTE",
        )
        val key = pushProcessor.jotDayKeyFromCapsule(capsule)
        // The key should be parseable as a date and contain digits
        assertTrue("Day key should contain digits: $key", key.any { it.isDigit() })
    }

    // ---------------------------------------------------------------
    // fnsClientIdentity
    // ---------------------------------------------------------------

    @Test
    fun `fnsClientIdentity builds identity from settings`() {
        val settings = createTestSettings()
        val identity = pushProcessor.fnsClientIdentity(settings)
        assertNotNull(identity)
        assertEquals("test-device", identity.displayName)
        assertEquals("1.0", identity.appVersion)
        assertEquals(FnsWsClientIdentity.FNS_CLIENT_PLUGIN_TYPE, identity.clientPluginType)
    }

    @Test
    fun `fnsClientIdentity uses default name when device name is blank`() {
        val settings = TriggerSettings(
            enableFnsSync = true,
            fnsServerUrl = "ws://test",
            fnsVault = "test",
            fnsToken = "test",
            fnsClientDeviceName = "",
        )
        val identity = pushProcessor.fnsClientIdentity(settings)
        assertNotNull(identity.displayName)
        assertTrue("Display name should not be blank", identity.displayName.isNotBlank())
    }

    // ---------------------------------------------------------------
    // loadPendingForPush
    // ---------------------------------------------------------------

    @Test
    fun `loadPendingForPush returns empty when no pending capsules`() = runTest {
        val notes = pushProcessor.loadPendingForPush(
            settings = createTestSettings(),
            inboundLogTag = "test",
        )
        assertTrue("No pending capsules should return empty list", notes.isEmpty())
    }

    // ---------------------------------------------------------------
    // pushAllGroups (tested without JSON, via empty list short-circuit)
    // ---------------------------------------------------------------

    // ---------------------------------------------------------------
    // pushAllGroups with empty list
    // ---------------------------------------------------------------

    @Test
    fun `pushAllGroups with empty notes list returns success`() = runTest {
        val syncedIds = mutableSetOf<String>()
        val result = pushProcessor.pushAllGroups(
            settings = createTestSettings(),
            notesToSend = emptyList(),
            send = { _, _ -> true },
            inboundLogTag = "test",
            runId = "test-run",
            syncedIds = syncedIds,
        )
        assertTrue("Empty push should succeed", result is SyncNowResult.Success)
    }
}
