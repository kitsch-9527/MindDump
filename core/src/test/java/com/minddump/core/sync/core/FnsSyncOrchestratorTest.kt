package com.minddump.core.sync.core

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.jot.JotBlockBuilder
import com.minddump.core.data.media.CapsuleMediaManager
import com.minddump.core.data.sync.CapsuleSyncHelper
import com.minddump.core.data.todo.CapsuleTodoManager
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.sync.ws.FnsWebSocketTransport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

// ---------------------------------------------------------------
// Real DataStores backed by temp files (no Android Context)
//
// PreferenceDataStoreFactory.create is the standard DataStore API
// for creating instances without an Android context.
// ---------------------------------------------------------------

private fun createTempDataStore(): androidx.datastore.core.DataStore<Preferences> {
    val dir = File(System.getProperty("java.io.tmpdir"), "fns_ds_${UUID.randomUUID()}")
    dir.mkdirs()
    return PreferenceDataStoreFactory.create(
        produceFile = { File(dir, "store.preferences_pb") },
    )
}

// ---------------------------------------------------------------
// Tests
// ---------------------------------------------------------------

class FnsSyncOrchestratorTest {

    private lateinit var settingsStore: TriggerSettingsStore
    private lateinit var capsuleRepository: CapsuleRepository
    private lateinit var wsTransport: FnsWebSocketTransport
    private lateinit var noteSyncCursorStore: FnsNoteSyncCursorStore
    private lateinit var fileSyncCursorStore: FnsFileSyncCursorStore
    private lateinit var appFilesDir: File
    private lateinit var orchestrator: FnsSyncOrchestrator
    private lateinit var settingsDataStore: androidx.datastore.core.DataStore<Preferences>
    private lateinit var noteCursorDataStore: androidx.datastore.core.DataStore<Preferences>
    private lateinit var fileCursorDataStore: androidx.datastore.core.DataStore<Preferences>

    @Before
    fun setup() {
        settingsDataStore = createTempDataStore()
        noteCursorDataStore = createTempDataStore()
        fileCursorDataStore = createTempDataStore()

        settingsStore = TriggerSettingsStore(settingsDataStore)
        noteSyncCursorStore = FnsNoteSyncCursorStore(noteCursorDataStore)
        fileSyncCursorStore = FnsFileSyncCursorStore(fileCursorDataStore)

        val capsuleDao = InMemFlashCapsuleDao()
        val todoItemDao = InMemTodoItemDao()
        val mediaItemDao = InMemCapsuleMediaItemDao()
        val pendingRemoteDeletionDao = InMemPendingRemoteDeletionDao()
        appFilesDir =
            File(System.getProperty("java.io.tmpdir"), "fns_test_${System.nanoTime()}")
        appFilesDir.mkdirs()
        val jotBlockBuilder = JotBlockBuilder()
        val capsuleMediaManager =
            CapsuleMediaManager(
                capsuleDao = capsuleDao,
                mediaItemDao = mediaItemDao,
                pendingRemoteDeletionDao = pendingRemoteDeletionDao,
                appFilesDir = appFilesDir,
                jotBlockBuilder = jotBlockBuilder,
            )
        val capsuleSyncHelper =
            CapsuleSyncHelper(
                capsuleDao = capsuleDao,
                pendingRemoteDeletionDao = pendingRemoteDeletionDao,
            )
        val capsuleTodoManager =
            CapsuleTodoManager(
                todoItemDao = todoItemDao,
                capsuleDao = capsuleDao,
            )
        capsuleRepository =
            CapsuleRepository(
                capsuleDao = capsuleDao,
                todoItemDao = todoItemDao,
                mediaItemDao = mediaItemDao,
                pendingRemoteDeletionDao = pendingRemoteDeletionDao,
                appFilesDir = appFilesDir,
                jotBlockBuilder = jotBlockBuilder,
                capsuleMediaManager = capsuleMediaManager,
                capsuleSyncHelper = capsuleSyncHelper,
                capsuleTodoManager = capsuleTodoManager,
            )

        wsTransport = FnsWebSocketTransport(OkHttpClient.Builder().build())

        orchestrator =
            FnsSyncOrchestrator(
                settingsStore = settingsStore,
                capsuleRepository = capsuleRepository,
                wsTransport = wsTransport,
                appVersionName = "test",
                noteSyncCursorStore = noteSyncCursorStore,
                fileSyncCursorStore = fileSyncCursorStore,
                appFilesDir = appFilesDir,
            )
    }

    @After
    fun teardown() {
        if (::appFilesDir.isInitialized) {
            appFilesDir.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------
    // Guard clause tests
    //
    // These tests verify the early-return behaviour in syncNowLocked.
    // They exercise only the settings check path (lines 169-190 of the
    // production code) and never reach WebSocket or DB methods.
    //
    // Note: TriggerSettingsStore.updateSettings() cannot be used in
    // unit tests because it relies on org.json.JSONObject, which is
    // stubbed and does not actually parse JSON when
    // isReturnDefaultValues=true. We write settings directly via
    // settingsDataStore.edit() instead.
    // ---------------------------------------------------------------

    @Test
    fun `syncNow returns failure fns_disabled when enableFnsSync is false`() = runTest {
        // Default: enableFnsSync = false (DataStore is empty)
        val result = orchestrator.syncNow()

        assertTrue(
            "Expected Failure, got $result",
            result is SyncNowResult.Failure,
        )
        assertEquals(
            "fns_disabled",
            (result as SyncNowResult.Failure).message,
        )
    }

    @Test
    fun `syncNow returns failure fns_config_incomplete when serverUrl is blank`() = runTest {
        settingsDataStore.edit { prefs ->
            prefs[booleanPreferencesKey("enableFnsSync")] = true
            prefs[stringPreferencesKey("fnsVault")] = "test"
            prefs[stringPreferencesKey("fnsToken")] = "test"
        }

        val result = orchestrator.syncNow()

        assertTrue(
            "Expected Failure, got $result",
            result is SyncNowResult.Failure,
        )
        assertEquals(
            "fns_config_incomplete",
            (result as SyncNowResult.Failure).message,
        )
    }

    @Test
    fun `syncNow returns failure fns_config_incomplete when vault is blank`() = runTest {
        settingsDataStore.edit { prefs ->
            prefs[booleanPreferencesKey("enableFnsSync")] = true
            prefs[stringPreferencesKey("fnsServerUrl")] = "ws://test"
            prefs[stringPreferencesKey("fnsToken")] = "test"
        }

        val result = orchestrator.syncNow()

        assertTrue(
            "Expected Failure, got $result",
            result is SyncNowResult.Failure,
        )
        assertEquals(
            "fns_config_incomplete",
            (result as SyncNowResult.Failure).message,
        )
    }

    @Test
    fun `syncNow returns failure fns_config_incomplete when token is blank`() = runTest {
        settingsDataStore.edit { prefs ->
            prefs[booleanPreferencesKey("enableFnsSync")] = true
            prefs[stringPreferencesKey("fnsServerUrl")] = "ws://test"
            prefs[stringPreferencesKey("fnsVault")] = "test"
        }

        val result = orchestrator.syncNow()

        assertTrue(
            "Expected Failure, got $result",
            result is SyncNowResult.Failure,
        )
        assertEquals(
            "fns_config_incomplete",
            (result as SyncNowResult.Failure).message,
        )
    }

    @Test
    fun `syncNow returns failure fns_rest_only_not_supported in REST_ONLY mode`() = runTest {
        settingsDataStore.edit { prefs ->
            prefs[booleanPreferencesKey("enableFnsSync")] = true
            prefs[stringPreferencesKey("fnsServerUrl")] = "ws://test"
            prefs[stringPreferencesKey("fnsVault")] = "test"
            prefs[stringPreferencesKey("fnsToken")] = "test"
            prefs[stringPreferencesKey("syncMode")] = "REST_ONLY"
        }

        val result = orchestrator.syncNow()

        assertTrue(
            "Expected Failure, got $result",
            result is SyncNowResult.Failure,
        )
        assertEquals(
            "fns_rest_only_not_supported",
            (result as SyncNowResult.Failure).message,
        )
    }

    @Test
    fun `resetCursorsAndSync resets both cursors before returning failure when sync disabled`() =
        runTest {
            // Set initial cursor values (cursor stores have their own DataStores)
            noteSyncCursorStore.advanceIfGreater(5000L)
            fileSyncCursorStore.advanceIfGreater(8000L)

            val result = orchestrator.resetCursorsAndSync()

            assertTrue(
                "Expected Failure, got $result",
                result is SyncNowResult.Failure,
            )
            assertEquals(
                "fns_disabled",
                (result as SyncNowResult.Failure).message,
            )

            // Cursors should have been reset by resetCursorsAndSync before
            // the FNS-disabled guard clause short-circuits.
            assertEquals(
                "Note cursor should be reset",
                0L,
                noteSyncCursorStore.getLastTimeMillis(),
            )
            assertEquals(
                "File cursor should be reset",
                0L,
                fileSyncCursorStore.getLastTimeMillis(),
            )
        }
}
