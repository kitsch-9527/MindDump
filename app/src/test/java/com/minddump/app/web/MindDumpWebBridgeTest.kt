package com.minddump.app.web

import android.content.ContentResolver
import android.content.Context
import com.minddump.app.web.usecase.CapsuleUseCases
import com.minddump.app.web.usecase.MediaUseCases
import com.minddump.app.web.usecase.PermissionUseCases
import com.minddump.app.web.usecase.SettingsUseCases
import com.minddump.app.web.usecase.TodoUseCases
import com.minddump.app.web.usecase.VoiceUseCases
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.TodoLineDraft
import com.minddump.core.domain.CapsuleMediaItem
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.domain.TodoItem
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.settings.VolumeTriggerKey
import com.minddump.service.settings.AccessibilityStatusChecker
import com.minddump.service.settings.AutostartPermissionHelper
import com.minddump.service.settings.OverlayPermissionHelper
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import java.io.File
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class MindDumpWebBridgeTest {

    private lateinit var capsuleRepository: CapsuleRepository
    private lateinit var settingsStore: TriggerSettingsStore
    private lateinit var context: Context
    private lateinit var contentResolver: ContentResolver
    private lateinit var accessibilityStatusChecker: AccessibilityStatusChecker
    private lateinit var capsuleUseCases: CapsuleUseCases
    private lateinit var todoUseCases: TodoUseCases
    private lateinit var mediaUseCases: MediaUseCases
    private lateinit var voiceUseCases: VoiceUseCases
    private lateinit var settingsUseCases: SettingsUseCases
    private lateinit var permissionUseCases: PermissionUseCases
    private lateinit var bridge: MindDumpWebBridge

    // 2024-06-15T12:00:00Z — high noon in UTC, safe from TZ date-boundary issues
    private val fixedNow: Long = 1718452800000L

    @Before
    fun setup() {
        capsuleRepository = mockk(relaxUnitFun = true)
        settingsStore = mockk(relaxUnitFun = true)
        contentResolver = mockk(relaxUnitFun = true)
        context = mockk(relaxUnitFun = true)
        accessibilityStatusChecker = mockk(relaxUnitFun = true)
        every { context.contentResolver } returns contentResolver
        every { context.filesDir } returns File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        every { context.cacheDir } returns File(System.getProperty("java.io.tmpdir") ?: "/tmp")
        every { context.packageName } returns "com.minddump.app"
        every { context.getApplicationContext() } returns context
        capsuleUseCases = CapsuleUseCases(capsuleRepository)
        todoUseCases = TodoUseCases(capsuleRepository)
        mediaUseCases = MediaUseCases(capsuleRepository)
        voiceUseCases = VoiceUseCases(capsuleRepository, null)
        settingsUseCases = SettingsUseCases(settingsStore)
        permissionUseCases = PermissionUseCases(accessibilityStatusChecker)
        bridge = MindDumpWebBridge(
            capsuleRepository, settingsStore, context, accessibilityStatusChecker, null,
            capsuleUseCases, todoUseCases, mediaUseCases, voiceUseCases,
            settingsUseCases, permissionUseCases,
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private fun capsule(
        id: String = "c1",
        content: String = "Test note",
        capsuleType: String = "FLASH",
        createdAt: Long = fixedNow,
        triggerSource: String = "web",
    ): FlashCapsule = FlashCapsule(
        id = id,
        content = content,
        capsuleType = capsuleType,
        inputMethod = "MANUAL",
        triggerSource = triggerSource,
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = null,
        syncStatus = "LOCAL_ONLY",
        contentMode = "NOTE",
        tags = null,
        attributionSource = null,
    )

    /** Mocks the per-capsule flows that [MindDumpWebBridge.capsuleToJson] calls internally. */
    private fun mockCapsuleToJsonFlows(
        todos: List<TodoItem> = emptyList(),
        media: List<CapsuleMediaItem> = emptyList(),
    ) {
        every { capsuleRepository.observeTodoItems(any()) } returns flowOf(todos)
        every { capsuleRepository.observeMediaItems(any()) } returns flowOf(media)
    }

    private val dateFormat: SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }

    private fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

    // ======================================================================
    // Capsule CRUD — listing & reading
    // ======================================================================

    @Test
    fun `getCapsuleDates returns sorted descending date strings`() {
        val today = fixedNow
        val yesterday = fixedNow - 24 * 60 * 60 * 1000
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = today), capsule(id = "2", createdAt = yesterday)),
        )

        val arr = JSONArray(bridge.getCapsuleDates(""))

        assertEquals(2, arr.length())
        assertEquals(formatDate(today), arr.getString(0))
        assertEquals(formatDate(yesterday), arr.getString(1))
    }

    @Test
    fun `getCapsuleDates respects type filter`() {
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(
                capsule(id = "1", capsuleType = "FLASH"),
                capsule(id = "2", capsuleType = "IMPORTANT", createdAt = fixedNow - 48 * 60 * 60 * 1000L),
            ),
        )

        val flashOnly = JSONArray(bridge.getCapsuleDates("""{"type":"FLASH"}"""))
        assertEquals(1, flashOnly.length())
        // The returned date should correspond to the FLASH capsule's date
        assertEquals(formatDate(fixedNow), flashOnly.getString(0))
    }

    @Test
    fun `getCapsuleDates returns empty array on repository error`() {
        every { capsuleRepository.observeActiveDesc() } throws RuntimeException("db error")
        assertEquals("[]", bridge.getCapsuleDates(""))
    }

    @Test
    fun `getCapsuleDates treats invalid filter JSON as no filter`() {
        val today2 = fixedNow + 2 * 24 * 60 * 60 * 1000L
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = fixedNow), capsule(id = "2", createdAt = today2)),
        )

        val arr = JSONArray(bridge.getCapsuleDates("not even json"))
        // Both capsules have different dates, so both dates should appear
        assertEquals(2, arr.length())
    }

    @Test
    fun `getCapsulesByDate returns capsules for the matching day`() {
        val today = formatDate(fixedNow)
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = fixedNow)),
        )
        mockCapsuleToJsonFlows()

        val arr = JSONArray(bridge.getCapsulesByDate(today, ""))
        assertEquals(1, arr.length())
        assertEquals("1", arr.getJSONObject(0).getString("id"))
        assertEquals("Test note", arr.getJSONObject(0).getString("content"))
    }

    @Test
    fun `getCapsulesByDate returns empty for day with no capsules`() {
        val today = formatDate(fixedNow)
        val tomorrow = fixedNow + 2 * 24 * 60 * 60 * 1000L
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = tomorrow)),
        )

        val arr = JSONArray(bridge.getCapsulesByDate(today, ""))
        assertEquals(0, arr.length())
    }

    @Test
    fun `getCapsulesByDate returns empty array on error`() {
        every { capsuleRepository.observeActiveDesc() } throws RuntimeException("fail")
        assertEquals("[]", bridge.getCapsulesByDate("2024-06-15", ""))
    }

    @Test
    fun `getCapsulesByDate includes capsule JSON fields`() {
        val today = formatDate(fixedNow)
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "c1", content = "Hello", capsuleType = "FLASH")),
        )
        mockCapsuleToJsonFlows()

        val json = JSONArray(bridge.getCapsulesByDate(today, "")).getJSONObject(0)

        assertEquals("c1", json.getString("id"))
        assertEquals("Hello", json.getString("content"))
        // bridge.capsuleToJson maps semantic names to color names via mapCapsuleTypeReverse
        assertEquals("BLUE", json.getString("capsuleType"))
        assertEquals("web", json.getString("source"))
        assertTrue(json.getLong("createdAt") > 0)
        assertTrue(json.has("todoItems"))
        assertTrue(json.has("mediaItems"))
    }

    @Test
    fun `getCapsule returns JSON for existing capsule`() {
        coEvery { capsuleRepository.getById("c1") } returns capsule()
        mockCapsuleToJsonFlows()

        val json = JSONObject(bridge.getCapsule("c1"))
        assertEquals("c1", json.getString("id"))
        // bridge.capsuleToJson maps semantic "FLASH" to legacy color "BLUE"
        assertEquals("BLUE", json.getString("capsuleType"))
    }

    @Test
    fun `capsuleToJson roundtrip preserves capsuleType`() {
        // Sanity: JSONObject put/get works in test context
        val sanity = JSONObject()
        sanity.put("capsuleType", "FLASH")
        assertEquals("FLASH", sanity.getString("capsuleType"))

        // bridge.capsuleToJson maps semantic capsule type names to legacy color names
        // via mapCapsuleTypeReverse. We verify that mapping is applied.
        val expectedColor = mapOf(
            "FLASH" to "BLUE",
            "IMPORTANT" to "RED",
            "TODO" to "ORANGE",
            "CHAT" to "GREEN",
            "INSPIRATION" to "PURPLE",
            "CUSTOM" to "CUSTOM",
        )

        for ((semantic, color) in expectedColor) {
            val cap = FlashCapsule(
                id = "rt1", content = "rt", capsuleType = semantic,
                inputMethod = "manual", triggerSource = "web",
                createdAt = fixedNow, updatedAt = fixedNow,
                deletedAt = null, syncStatus = "LOCAL_ONLY", contentMode = "NOTE",
            )
            coEvery { capsuleRepository.getById("rt1") } returns cap
            every { capsuleRepository.observeTodoItems("rt1") } returns flowOf(emptyList())
            every { capsuleRepository.observeMediaItems("rt1") } returns flowOf(emptyList())

            val returned = runBlocking { capsuleRepository.getById("rt1") }
            assertEquals("Mock returns correct semantic type for $semantic",
                semantic, returned?.capsuleType)

            val result = bridge.getCapsule("rt1")
            val json = JSONObject(result)
            assertEquals("capsuleType for $semantic should be mapped to $color",
                color, json.getString("capsuleType"))
        }
    }

    @Test
    fun `getCapsule returns null literal for missing capsule`() {
        coEvery { capsuleRepository.getById("missing") } returns null
        assertEquals("null", bridge.getCapsule("missing"))
    }

    @Test
    fun `getCapsule returns null on error`() {
        coEvery { capsuleRepository.getById("err") } throws RuntimeException("fail")
        assertEquals("null", bridge.getCapsule("err"))
    }

    // ======================================================================
    // listActiveCapsules
    // ======================================================================

    @Test
    fun `listActiveCapsules returns all active capsules as JSON array`() {
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "c1", content = "Note 1"), capsule(id = "c2", content = "Note 2")),
        )
        mockCapsuleToJsonFlows()

        val arr = JSONArray(bridge.listActiveCapsules())
        assertEquals(2, arr.length())
        assertEquals("c1", arr.getJSONObject(0).getString("id"))
        assertEquals("Note 1", arr.getJSONObject(0).getString("content"))
        assertEquals("c2", arr.getJSONObject(1).getString("id"))
    }

    @Test
    fun `listActiveCapsules returns empty array when no active capsules`() {
        every { capsuleRepository.observeActiveDesc() } returns flowOf(emptyList())

        assertEquals("[]", bridge.listActiveCapsules())
    }

    @Test
    fun `listActiveCapsules returns empty array on error`() {
        every { capsuleRepository.observeActiveDesc() } throws RuntimeException("fail")
        assertEquals("[]", bridge.listActiveCapsules())
    }

    // ======================================================================
    // Save / Delete / Restore
    // ======================================================================

    @Test
    fun `saveCapsule inserts new capsule when id is empty`() {
        val newId = "new-capsule-id"
        coEvery {
            capsuleRepository.insertNew(
                rawContent = "Hello world",
                capsuleType = "FLASH",
                inputMethod = "manual",
                source = "web",
            )
        } returns Result.success(newId)

        val json = JSONObject(bridge.saveCapsule("""{"content":"Hello world","capsuleType":"FLASH"}"""))
        assertEquals(newId, json.getString("id"))
    }

    @Test
    fun `saveCapsule inserts with provided source when given`() {
        val newId = "provided-id"
        coEvery {
            capsuleRepository.insertNew(
                rawContent = "From share",
                capsuleType = "FLASH",
                inputMethod = "manual",
                source = "share_extension",
            )
        } returns Result.success(newId)

        val json = JSONObject(
            bridge.saveCapsule(
                """{"content":"From share","capsuleType":"FLASH","source":"share_extension"}""",
            ),
        )
        assertEquals(newId, json.getString("id"))
    }

    @Test
    fun `saveCapsule updates existing capsule when id is present`() {
        coEvery {
            capsuleRepository.updateExisting(
                id = "c1",
                rawContent = "Updated",
                capsuleType = "TODO",
            )
        } returns Result.success(Unit)

        val json = JSONObject(bridge.saveCapsule("""{"id":"c1","content":"Updated","capsuleType":"TODO"}"""))
        // Use-case now returns the actual capsule id on successful update
        assertEquals("c1", json.getString("id"))
    }

    @Test
    fun `saveCapsule returns error JSON on repository failure`() {
        coEvery { capsuleRepository.insertNew(any(), any(), any(), any()) } returns
            Result.failure(Exception("disk full"))

        val json = JSONObject(bridge.saveCapsule("""{"content":"Oops"}"""))
        assertTrue(json.has("error"))
    }

    @Test
    fun `saveCapsule returns error JSON on JSON parse failure`() {
        val result = bridge.saveCapsule("not json at all")
        assertTrue(result.startsWith("""{"error"""))
    }

    @Test
    fun `deleteCapsule calls softDelete and returns empty JSON`() {
        coEvery { capsuleRepository.softDeleteById("c1") } returns Result.success(Unit)
        assertEquals("{}", bridge.deleteCapsule("c1"))
        coVerify { capsuleRepository.softDeleteById("c1") }
    }

    @Test
    fun `permanentlyDeleteCapsule calls deleteHardById and returns empty JSON`() {
        assertEquals("{}", bridge.permanentlyDeleteCapsule("c1"))
        coVerify { capsuleRepository.deleteHardById("c1") }
    }

    @Test
    fun `restoreCapsule calls restoreById and returns empty JSON`() {
        coEvery { capsuleRepository.restoreById("c1") } returns Result.success(Unit)
        assertEquals("{}", bridge.restoreCapsule("c1"))
        coVerify { capsuleRepository.restoreById("c1") }
    }

    // ======================================================================
    // Settings
    // ======================================================================

    @Test
    fun `getSettings returns JSON from settingsStore`() {
        val settings = TriggerSettings(
            isVolumeTriggerEnabled = true,
            longPressThresholdMs = 500L,
            volumeTriggerKey = VolumeTriggerKey.VOLUME_UP,
            enableFnsSync = true,
            showSmartSidebarHandle = true,
        )
        every { settingsStore.settingsFlow } returns flowOf(settings)

        val json = JSONObject(bridge.getSettings())

        assertTrue(json.getBoolean("isVolumeTriggerEnabled"))
        assertEquals(500L, json.getLong("longPressThresholdMs"))
        assertEquals("volume_up", json.getString("volumeTriggerKey"))
        assertTrue(json.getBoolean("enableFnsSync"))
        assertTrue(json.getBoolean("showSmartSidebarHandle"))
    }

    @Test
    fun `getSettings returns empty JSON on error`() {
        every { settingsStore.settingsFlow } throws RuntimeException("fail")
        assertEquals("{}", bridge.getSettings())
    }

    @Test
    fun `updateSettings calls settingsStore and returns empty JSON`() {
        val payload = """{"isVolumeTriggerEnabled":true,"longPressThresholdMs":800}"""
        assertEquals("{}", bridge.updateSettings(payload))
        coVerify { settingsStore.updateSettings(payload) }
    }

    @Test
    fun `updateSettings returns error JSON on failure`() {
        coEvery { settingsStore.updateSettings(any()) } throws RuntimeException("fail")
        assertEquals("""{"error":"update_failed"}""", bridge.updateSettings("{}"))
    }

    @Test
    fun `getAppSettings returns hardcoded values`() {
        val json = JSONObject(bridge.getAppSettings())
        assertEquals("light", json.getString("theme"))
        assertEquals("BLUE", json.getString("defaultCapsuleType"))
        assertTrue(json.getBoolean("markdownEnabled"))
    }

    // ======================================================================
    // CapsuleType mapping (Web color name ↔ Core semantic name)
    // ======================================================================

    @Test
    fun `saveCapsule maps WEB color name to core semantic name via insertNew`() {
        val payload = """{"content":"Red capsule","capsuleType":"RED"}"""
        coEvery {
            capsuleRepository.insertNew(
                rawContent = "Red capsule",
                capsuleType = "IMPORTANT",
                inputMethod = "manual",
                source = "web",
            )
        } returns Result.success("mapped_id")

        assertEquals("""{"id":"mapped_id"}""", bridge.saveCapsule(payload))
        coVerify {
            capsuleRepository.insertNew(any(), capsuleType = "IMPORTANT", any(), any())
        }
    }

    @Test
    fun `saveCapsule maps PURPLE to INSPIRATION`() {
        coEvery {
            capsuleRepository.insertNew(
                rawContent = "Purple note", capsuleType = "INSPIRATION",
                inputMethod = "manual", source = "web",
            )
        } returns Result.success("p_id")

        assertEquals("""{"id":"p_id"}""", bridge.saveCapsule("""{"content":"Purple note","capsuleType":"PURPLE"}"""))
    }

    @Test
    fun `getCapsuleDates maps filter color name to semantic type`() {
        // The filter uses mapCapsuleType to convert WEB color to core semantic name
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(
                capsule(id = "1", capsuleType = "IMPORTANT", createdAt = fixedNow),
            ),
        )
        val arr = JSONArray(bridge.getCapsuleDates("""{"type":"RED"}"""))
        assertEquals(1, arr.length())
    }

    @Test
    fun `mapCapsuleType maps web color to core semantic`() {
        assertEquals("IMPORTANT", bridge.mapCapsuleType("RED"))
        assertEquals("TODO", bridge.mapCapsuleType("ORANGE"))
        assertEquals("FLASH", bridge.mapCapsuleType("BLUE"))
        assertEquals("CHAT", bridge.mapCapsuleType("GREEN"))
        assertEquals("INSPIRATION", bridge.mapCapsuleType("PURPLE"))
    }

    @Test
    fun `mapCapsuleType maps core semantic to web color`() {
        assertEquals("RED", bridge.mapCapsuleType("IMPORTANT"))
        assertEquals("ORANGE", bridge.mapCapsuleType("TODO"))
        assertEquals("BLUE", bridge.mapCapsuleType("FLASH"))
        assertEquals("GREEN", bridge.mapCapsuleType("CHAT"))
        assertEquals("PURPLE", bridge.mapCapsuleType("INSPIRATION"))
    }

    @Test
    fun `mapCapsuleType returns unknown type as-is`() {
        assertEquals("CUSTOM", bridge.mapCapsuleType("CUSTOM"))
        assertEquals("", bridge.mapCapsuleType(""))
    }

    // ======================================================================
    // Todo items
    // ======================================================================

    @Test
    fun `addTodoItem adds line to existing capsule`() {
        coEvery { capsuleRepository.getById("c1") } returns capsule()
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(TodoItem(id = 1L, capsuleId = "c1", content = "Existing", sortOrder = 0, isDone = false, doneAt = null)),
        )
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("FLASH")) } returns
            Result.success(Unit)

        val json = JSONObject(bridge.addTodoItem("c1", "New item"))

        assertEquals("New item", json.getString("text"))
        assertFalse(json.getBoolean("completed"))
        assertEquals(1, json.getInt("order"))
    }

    @Test
    fun `addTodoItem returns null for missing capsule`() {
        coEvery { capsuleRepository.getById("missing") } returns null
        assertEquals("null", bridge.addTodoItem("missing", "text"))
    }

    @Test
    fun `addTodoItem returns null on error`() {
        coEvery { capsuleRepository.getById("c1") } throws RuntimeException("fail")
        assertEquals("null", bridge.addTodoItem("c1", "text"))
    }

    @Test
    fun `toggleTodoItem flips done state at index`() {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(
                TodoItem(id = 10L, capsuleId = "c1", content = "A", sortOrder = 0, isDone = false, doneAt = null),
                TodoItem(id = 11L, capsuleId = "c1", content = "B", sortOrder = 1, isDone = true, doneAt = null),
            ),
        )
        coEvery { capsuleRepository.toggleTodoItemDone(itemId = 10L, isDone = true) } returns Result.success(Unit)

        assertEquals("{}", bridge.toggleTodoItem("c1", 0))
        coVerify { capsuleRepository.toggleTodoItemDone(itemId = 10L, isDone = true) }
    }

    @Test
    fun `toggleTodoItem out-of-range index does nothing`() {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(emptyList())
        assertEquals("{}", bridge.toggleTodoItem("c1", 99))
    }

    @Test
    fun `updateTodoItem replaces text at given index`() {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(TodoItem(id = 1L, capsuleId = "c1", content = "Old", sortOrder = 0, isDone = false, doneAt = null)),
        )
        // CapsuleTypeValues.ORANGE == "TODO", which is what the bridge passes
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("TODO")) } returns
            Result.success(Unit)

        assertEquals("{}", bridge.updateTodoItem("c1", 0, "New text"))
    }

    @Test
    fun `deleteTodoItem removes item at index`() {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(
                TodoItem(id = 1L, capsuleId = "c1", content = "Keep", sortOrder = 0, isDone = false, doneAt = null),
                TodoItem(id = 2L, capsuleId = "c1", content = "Remove", sortOrder = 1, isDone = false, doneAt = null),
            ),
        )
        // CapsuleTypeValues.ORANGE == "TODO"
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("TODO")) } returns
            Result.success(Unit)

        assertEquals("{}", bridge.deleteTodoItem("c1", 1))
    }

    @Test
    fun `reorderTodoItems moves item from index A to B`() {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(
                TodoItem(id = 1L, capsuleId = "c1", content = "A", sortOrder = 0, isDone = false, doneAt = null),
                TodoItem(id = 2L, capsuleId = "c1", content = "B", sortOrder = 1, isDone = false, doneAt = null),
                TodoItem(id = 3L, capsuleId = "c1", content = "C", sortOrder = 2, isDone = false, doneAt = null),
            ),
        )
        // CapsuleTypeValues.ORANGE == "TODO"
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("TODO")) } returns
            Result.success(Unit)

        assertEquals("{}", bridge.reorderTodoItems("c1", 0, 2))
    }

    @Test
    fun `reorderTodoItems out-of-range indices does nothing`() {
        every { capsuleRepository.observeTodoItems("c1") } returns flowOf(
            listOf(TodoItem(id = 1L, capsuleId = "c1", content = "A", sortOrder = 0, isDone = false, doneAt = null)),
        )

        assertEquals("{}", bridge.reorderTodoItems("c1", 5, 0))
        assertEquals("{}", bridge.reorderTodoItems("c1", 0, 5))
    }

    // ======================================================================
    // Media
    // ======================================================================

    @Test
    fun `deleteMedia removes media item by index`() {
        every { capsuleRepository.observeMediaItems("c1") } returns flowOf(
            listOf(
                CapsuleMediaItem(id = 100L, capsuleId = "c1", uri = "file:///a.jpg", mimeType = "image/jpeg",
                    width = null, height = null, sizeBytes = null, sortOrder = 0, createdAt = 0L, updatedAt = 0L),
                CapsuleMediaItem(id = 101L, capsuleId = "c1", uri = "file:///b.jpg", mimeType = "image/jpeg",
                    width = null, height = null, sizeBytes = null, sortOrder = 1, createdAt = 0L, updatedAt = 0L),
            ),
        )
        coEvery { capsuleRepository.removeMediaItem(101L) } returns Result.success(Unit)

        assertEquals("{}", bridge.deleteMedia("c1", 1))
        coVerify { capsuleRepository.removeMediaItem(101L) }
    }

    @Test
    fun `deleteMedia out-of-range index does nothing`() {
        every { capsuleRepository.observeMediaItems("c1") } returns flowOf(emptyList())
        assertEquals("{}", bridge.deleteMedia("c1", 99))
    }

    @Test
    fun `deleteMedia returns empty JSON on error`() {
        every { capsuleRepository.observeMediaItems("c1") } throws RuntimeException("fail")
        assertEquals("{}", bridge.deleteMedia("c1", 0))
    }

    @Test
    fun `pickMedia returns empty array`() {
        assertEquals("[]", bridge.pickMedia())
    }

    @Test
    fun `uploadMedia returns JSON with uri`() {
        val json = JSONObject(bridge.uploadMedia("/path/file.jpg", "image/jpeg"))
        assertEquals("/path/file.jpg", json.getString("uri"))
    }

    // ======================================================================
    // Archived (deleted) capsules
    // ======================================================================

    @Test
    fun `getArchivedCapsuleDates returns sorted dates`() {
        val today = fixedNow
        val yesterday = fixedNow - 24 * 60 * 60 * 1000
        every { capsuleRepository.observeDeletedDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = today), capsule(id = "2", createdAt = yesterday)),
        )

        val arr = JSONArray(bridge.getArchivedCapsuleDates())
        assertEquals(2, arr.length())
        assertEquals(formatDate(today), arr.getString(0))
        assertEquals(formatDate(yesterday), arr.getString(1))
    }

    @Test
    fun `getArchivedCapsuleDates returns empty array on error`() {
        every { capsuleRepository.observeDeletedDesc() } throws RuntimeException("fail")
        assertEquals("[]", bridge.getArchivedCapsuleDates())
    }

    @Test
    fun `getArchivedCapsulesByDate returns deleted capsules for date`() {
        val today = formatDate(fixedNow)
        every { capsuleRepository.observeDeletedDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = fixedNow)),
        )
        mockCapsuleToJsonFlows()

        val arr = JSONArray(bridge.getArchivedCapsulesByDate(today))
        assertEquals(1, arr.length())
        assertEquals("1", arr.getJSONObject(0).getString("id"))
    }

    @Test
    fun `getArchivedCapsulesByDate returns empty array on error`() {
        every { capsuleRepository.observeDeletedDesc() } throws RuntimeException("fail")
        assertEquals("[]", bridge.getArchivedCapsulesByDate("2024-06-15"))
    }

    // ======================================================================
    // replaceTodoItems — batch replace via JSON array
    // ======================================================================

    @Test
    fun `replaceTodoItems parses JSON array and replaces all items`() {
        val linesJson = """[{"text":"Task A","completed":false},{"text":"Task B","completed":true}]"""
        val capsule = capsule(id = "c1", capsuleType = "TODO")
        coEvery { capsuleRepository.getById("c1") } returns capsule
        coEvery { capsuleRepository.replaceTodoItems(eq("c1"), any<List<TodoLineDraft>>(), eq("TODO")) } returns
            Result.success(Unit)

        assertEquals("{}", bridge.replaceTodoItems("c1", linesJson))
        coVerify {
            capsuleRepository.replaceTodoItems(eq("c1"), match { lines ->
                lines.size == 2 && lines[0].text == "Task A" && !lines[0].isDone &&
                    lines[1].text == "Task B" && lines[1].isDone
            }, eq("TODO"))
        }
    }

    @Test
    fun `replaceTodoItems returns error for missing capsule`() {
        coEvery { capsuleRepository.getById("missing") } returns null
        val result = bridge.replaceTodoItems("missing", "[]")
        assertTrue(result.contains("capsule_not_found"))
    }

    @Test
    fun `replaceTodoItems returns error on repository failure`() {
        val linesJson = """[{"text":"Task","completed":false}]"""
        coEvery { capsuleRepository.getById("c1") } returns capsule(id = "c1")
        coEvery { capsuleRepository.replaceTodoItems(any(), any(), any()) } returns
            Result.failure(Exception("replace_failed"))

        val result = bridge.replaceTodoItems("c1", linesJson)
        assertTrue(result.contains("replace_failed"))
    }

    @Test
    fun `replaceTodoItems returns error on invalid JSON`() {
        val result = bridge.replaceTodoItems("c1", "not json")
        assertTrue(result.contains("error"))
    }

    // ======================================================================
    // toggleTodoDone — toggle by item ID
    // ======================================================================

    @Test
    fun `toggleTodoDone calls toggleTodoItemDone with correct params`() {
        coEvery { capsuleRepository.toggleTodoItemDone(itemId = 42L, isDone = true) } returns
            Result.success(Unit)

        assertEquals("{}", bridge.toggleTodoDone(42L, true))
        coVerify { capsuleRepository.toggleTodoItemDone(itemId = 42L, isDone = true) }
    }

    @Test
    fun `toggleTodoDone returns error on repository failure`() {
        coEvery { capsuleRepository.toggleTodoItemDone(itemId = 99L, isDone = true) } returns
            Result.failure(IllegalStateException("todo_item_not_found:99"))

        val result = bridge.toggleTodoDone(99L, true)
        assertTrue(result.contains("todo_item_not_found"))
    }

    // ======================================================================
    // addMedia — file copy + DB insert
    // ======================================================================

    @Test
    fun `addMedia copies file from source URI and inserts media record`() {
        val tempDir = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "addMediaTest")
        tempDir.mkdirs()
        val sourceFile = File(tempDir, "test_image.jpg")
        sourceFile.writeText("fake_image_data")
        val sourceUriStr = sourceFile.toURI().toString()

        every { context.contentResolver.openInputStream(any()) } returns
            sourceFile.inputStream()

        val capsule = capsule(id = "c1", capsuleType = "FLASH")
        coEvery { capsuleRepository.getById("c1") } returns capsule
        coEvery {
            capsuleRepository.addMedia(
                eq("c1"),
                any(),
                eq("image/jpeg"),
                any(),
            )
        } returns Result.success(
            CapsuleMediaItem(
                id = 100L,
                capsuleId = "c1",
                uri = "file://${tempDir.absolutePath}/attachments/uuid.jpg",
                mimeType = "image/jpeg",
                width = null,
                height = null,
                sizeBytes = sourceFile.length(),
                sortOrder = 0,
                createdAt = 0L,
                updatedAt = 0L,
            ),
        )

        val resultJson = bridge.addMedia("c1", sourceUriStr, "image/jpeg")
        val json = JSONObject(resultJson)

        assertEquals(100L, json.getLong("id"))
        assertEquals("image/jpeg", json.getString("mimeType"))
        assertTrue(json.has("uri"))
        assertTrue(json.has("sortOrder"))

        tempDir.deleteRecursively()
    }

    @Test
    fun `addMedia returns error for missing capsule`() {
        val tempDir = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "addMediaMissingTest")
        tempDir.mkdirs()
        val sourceFile = File(tempDir, "test.jpg")
        sourceFile.writeText("data")
        val sourceUriStr = sourceFile.toURI().toString()

        every { context.contentResolver.openInputStream(any()) } returns
            sourceFile.inputStream()
        coEvery { capsuleRepository.getById("missing") } returns null

        val result = bridge.addMedia("missing", sourceUriStr, "image/jpeg")
        assertTrue(result.contains("capsule_not_found"))

        tempDir.deleteRecursively()
    }

    @Test
    fun `addMedia returns error when source URI cannot be read`() {
        every { context.contentResolver.openInputStream(any()) } returns null

        val result = bridge.addMedia("c1", "file:///nonexistent/path.jpg", "image/jpeg")
        assertTrue(result.contains("cannot_read_source"))
    }

    // ======================================================================
    // removeMedia — remove by media ID
    // ======================================================================

    @Test
    fun `removeMedia calls removeMediaItem with correct id`() {
        coEvery { capsuleRepository.removeMediaItem(100L) } returns Result.success(Unit)

        assertEquals("{}", bridge.removeMedia(100L))
        coVerify { capsuleRepository.removeMediaItem(100L) }
    }

    @Test
    fun `removeMedia returns error on repository failure`() {
        coEvery { capsuleRepository.removeMediaItem(999L) } returns
            Result.failure(IllegalStateException("media_item_not_found:999"))

        val result = bridge.removeMedia(999L)
        assertTrue(result.contains("media_item_not_found"))
    }

    // ======================================================================
    // Voice capture (requires Sherpa AAR runtime — voice_unavailable in tests)
    // ======================================================================

    @Test
    fun `startVoiceCapture returns voice_unavailable without Sherpa engine`() {
        val json = JSONObject(bridge.startVoiceCapture("single"))
        assertEquals("voice_unavailable", json.getString("error"))
    }

    @Test
    fun `stopVoiceCapture returns empty JSON even without voice engine`() {
        assertEquals("{}", bridge.stopVoiceCapture())
    }

    @Test
    fun `playVoiceRecording returns error for missing capsule`() {
        coEvery { capsuleRepository.getById("missing") } returns null
        val json = JSONObject(bridge.playVoiceRecording("missing"))
        assertEquals("capsule_not_found", json.getString("error"))
    }

    @Test
    fun `playVoiceRecording returns no_recording when path is null`() {
        val capsule = capsule().copy(voiceRecordingPath = null)
        coEvery { capsuleRepository.getById("c1") } returns capsule
        val json = JSONObject(bridge.playVoiceRecording("c1"))
        assertEquals("no_recording", json.getString("error"))
    }

    @Test
    fun `playVoiceRecording returns path for valid recording`() {
        val recordingFile = File("/tmp/test_voice_recording.wav")
        recordingFile.writeText("fake_wav_data")
        val capsule = capsule().copy(voiceRecordingPath = recordingFile.absolutePath)
        coEvery { capsuleRepository.getById("c1") } returns capsule
        val json = JSONObject(bridge.playVoiceRecording("c1"))
        assertTrue(json.has("path"))
        assertEquals(recordingFile.absolutePath, json.getString("path"))
        recordingFile.delete()
    }

    @Test
    fun `isModelInstalled returns false when voice engine is null`() {
        val json = JSONObject(bridge.isModelInstalled())
        assertFalse(json.getBoolean("installed"))
    }

    @Test
    fun `startModelInstall returns install started even without voice engine`() {
        val json = JSONObject(bridge.startModelInstall())
        assertEquals("started", json.getString("status"))
    }

    // ======================================================================
    // Event emission
    // ======================================================================

    @Test
    fun `emit dispatches event via eventDispatcher`() {
        var capturedEvent: String? = null
        var capturedPayload: String? = null
        bridge.eventDispatcher = { event, payload ->
            capturedEvent = event
            capturedPayload = payload
        }

        bridge.emit("dataChanged", """{"reason":"test"}""")
        assertEquals("dataChanged", capturedEvent)
        assertEquals("""{"reason":"test"}""", capturedPayload)
    }

    @Test
    fun `emit with default payload`() {
        var capturedPayload: String? = null
        bridge.eventDispatcher = { _, payload -> capturedPayload = payload }

        bridge.emit("ping")
        assertEquals("{}", capturedPayload)
    }
}
