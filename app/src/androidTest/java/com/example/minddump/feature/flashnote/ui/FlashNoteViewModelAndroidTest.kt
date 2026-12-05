package com.example.minddump.feature.flashnote.ui

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.minddump.R
import com.example.minddump.app.navigation.TRIGGER_SOURCE_HOME_LIST
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.capture.domain.SubmitCaptureUseCase
import com.example.minddump.feature.capsule.data.MediaDraft
import com.example.minddump.feature.capsule.data.local.CapsuleTypeValues
import com.example.minddump.feature.capsule.data.local.ContentModeValues
import com.example.minddump.feature.capsule.data.local.InputMethodValues
import com.example.minddump.feature.editor.domain.LoadDraftUseCase
import com.example.minddump.feature.editor.domain.PublishDraftUseCase
import com.example.minddump.feature.editor.domain.UpdateDraftUseCase
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import com.example.minddump.feature.sharednote.data.DefaultCapsuleNoteGateway
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashNoteViewModelAndroidTest {

    private lateinit var db: MindDumpDatabase
    private lateinit var app: Application

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        app = context.applicationContext as Application
        db = Room.inMemoryDatabaseBuilder(context, MindDumpDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun capsuleRepo(): CapsuleRepository =
        CapsuleRepository(db, db.flashCapsuleDao(), db.todoItemDao(), db.capsuleMediaItemDao(), app.filesDir)

    private data class CapsuleNoteDeps(
        val gateway: CapsuleNoteGateway,
        val loadDraft: LoadDraftUseCase,
        val submitCapture: SubmitCaptureUseCase,
        val updateDraft: UpdateDraftUseCase,
        val publishDraft: PublishDraftUseCase,
    )

    private fun capsuleNoteDeps(repo: CapsuleRepository): CapsuleNoteDeps {
        val gw = DefaultCapsuleNoteGateway(repo)
        return CapsuleNoteDeps(
            gw,
            LoadDraftUseCase(gw),
            SubmitCaptureUseCase(gw),
            UpdateDraftUseCase(gw),
            PublishDraftUseCase(gw),
        )
    }

    private fun writeOneByOnePngToCache(): Uri {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
            Base64.DEFAULT,
        )
        val f = File(ctx.cacheDir, "flash_vm_media_${System.currentTimeMillis()}.png")
        f.writeBytes(bytes)
        return Uri.fromFile(f)
    }

    private suspend fun awaitNavAutosaveAfterFlush() {
        // Do not use waitForIdleSync() here: it deadlocks if invoked on the main thread.
        delay(600)
    }

    private suspend fun waitUntilTrue(timeoutMs: Long = 1_000L, predicate: () -> Boolean): Boolean {
        var waited = 0L
        while (waited < timeoutMs) {
            if (predicate()) return true
            delay(20)
            waited += 20
        }
        return predicate()
    }

    @Test
    fun saveWhitespace_setsEmptyErrorAndKeepsDraft() = runBlocking {
        val repo = capsuleRepo()
        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            null,
            "volume_key",
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.onDraftChange(" \t ")
        vm.saveForNavSource("volume_key")
        var waited = 0
        while (vm.errorMessage.value == null && waited < 2_000) {
            delay(10)
            waited += 10
        }
        assertEquals(app.getString(R.string.capsule_error_empty), vm.errorMessage.value)
        assertEquals(" \t ", vm.draft.value)
    }

    @Test
    fun navAutosave_newNote_persistsMediaAfterFlush() = runBlocking {
        val repo = capsuleRepo()
        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            initialEditNoteId = null,
            newNoteDisplaySource = null,
            enableOverlayAutoSave = false,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.configureNavAutoSaveSource(TRIGGER_SOURCE_HOME_LIST)
        vm.onDraftChange("caption for shot")
        vm.onAddPickedMedia(listOf(writeOneByOnePngToCache()))
        vm.flushNavEditAutosaveNow()
        awaitNavAutosaveAfterFlush()
        val capsules = db.flashCapsuleDao().observeActiveDesc().first()
        assertEquals(1, capsules.size)
        val id = capsules.first().id
        val media = repo.listMediaItemsSync(id)
        assertEquals(1, media.size)
        assertTrue(capsules.first().content.contains("minddump-media://"))
    }

    @Test
    fun navAutosave_editNote_removingMediaClearsDbRows() = runBlocking {
        val repo = capsuleRepo()
        val tempToken = "temp-nav-autosave-remove"
        val capsuleId = repo.upsertNoteWithMedia(
            id = null,
            rawContent = "x ![a](minddump-media://$tempToken)",
            capsuleType = CapsuleTypeValues.BLUE,
            inputMethod = InputMethodValues.MANUAL,
            source = "androidTest",
            items = listOf(
                MediaDraft(
                    tempRef = tempToken,
                    uri = "file:///android_asset/placeholder.png",
                    mimeType = "image/png",
                ),
            ),
        ).getOrThrow()
        assertEquals(1, repo.listMediaItemsSync(capsuleId).size)

        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            initialEditNoteId = capsuleId,
            newNoteDisplaySource = null,
            enableOverlayAutoSave = false,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.configureNavAutoSaveSource(TRIGGER_SOURCE_HOME_LIST)
        delay(200)
        val items = vm.noteMediaItems.first()
        assertEquals(1, items.size)
        vm.onRemoveMedia(items.first())
        vm.flushNavEditAutosaveNow()
        awaitNavAutosaveAfterFlush()
        assertTrue(repo.listMediaItemsSync(capsuleId).isEmpty())
        val row = db.flashCapsuleDao().getById(capsuleId)!!
        assertFalse(row.content.contains("minddump-media://"))
    }

    @Test
    fun noteToTodoWithMedia_dismissConfirm_fullRollback() = runBlocking {
        val repo = capsuleRepo()
        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            initialEditNoteId = null,
            newNoteDisplaySource = null,
            enableOverlayAutoSave = false,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.configureNavAutoSaveSource(TRIGGER_SOURCE_HOME_LIST)
        vm.onDraftChange("has media")
        vm.onAddPickedMedia(listOf(writeOneByOnePngToCache()))
        delay(50)
        val draftBefore = vm.draft.value
        val mediaBefore = vm.noteMediaItems.value
        assertTrue(mediaBefore.isNotEmpty())
        assertEquals(CapsuleTypeValues.BLUE, vm.selectedCapsuleType.value)

        vm.onSelectedCapsuleTypeChange(CapsuleTypeValues.ORANGE)
        assertTrue(
            "Expected NOTE->TODO media confirm flag to become true",
            waitUntilTrue { vm.requiresNoteToTodoMediaConfirm.value },
        )
        assertEquals(ContentModeValues.NOTE, vm.editorMode.value)
        assertEquals(CapsuleTypeValues.BLUE, vm.selectedCapsuleType.value)

        vm.dismissSwitchNoteToTodoConfirm()
        assertTrue(
            "Expected NOTE->TODO media confirm flag to clear after dismiss",
            waitUntilTrue { !vm.requiresNoteToTodoMediaConfirm.value },
        )
        assertEquals(draftBefore, vm.draft.value)
        assertEquals(mediaBefore.size, vm.noteMediaItems.value.size)
        assertEquals(mediaBefore.first().uri, vm.noteMediaItems.value.first().uri)
        assertEquals(ContentModeValues.NOTE, vm.editorMode.value)
    }

    @Test
    fun noteToTodoWithMedia_confirmClearsMediaAndSwitchesToTodo() = runBlocking {
        val repo = capsuleRepo()
        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            initialEditNoteId = null,
            newNoteDisplaySource = null,
            enableOverlayAutoSave = false,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.configureNavAutoSaveSource(TRIGGER_SOURCE_HOME_LIST)
        vm.onDraftChange("note with image")
        vm.onAddPickedMedia(listOf(writeOneByOnePngToCache()))
        delay(50)
        assertTrue(vm.noteMediaItems.value.isNotEmpty())

        vm.onSelectedCapsuleTypeChange(CapsuleTypeValues.ORANGE)
        assertTrue(waitUntilTrue { vm.requiresNoteToTodoMediaConfirm.value })

        vm.confirmSwitchNoteToTodoAndClearMedia()

        assertTrue(waitUntilTrue { !vm.requiresNoteToTodoMediaConfirm.value })
        assertEquals(ContentModeValues.TODO, vm.editorMode.value)
        assertEquals(CapsuleTypeValues.ORANGE, vm.selectedCapsuleType.value)
        assertTrue(vm.noteMediaItems.value.isEmpty())
        assertFalse(vm.draft.value.contains("minddump-media://"))
        assertTrue(vm.todoRows.value.isNotEmpty())
    }

    @Test
    fun navAutosave_newNote_twoImages_persistsBothAndKeepsReferenceOrder() = runBlocking {
        val repo = capsuleRepo()
        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            initialEditNoteId = null,
            newNoteDisplaySource = null,
            enableOverlayAutoSave = false,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.configureNavAutoSaveSource(TRIGGER_SOURCE_HOME_LIST)
        vm.onDraftChange("caption for two images")
        vm.onAddPickedMedia(listOf(writeOneByOnePngToCache(), writeOneByOnePngToCache()))
        vm.flushNavEditAutosaveNow()
        awaitNavAutosaveAfterFlush()

        val capsules = db.flashCapsuleDao().observeActiveDesc().first()
        assertEquals(1, capsules.size)
        val id = capsules.first().id
        val media = repo.listMediaItemsSync(id)
        assertEquals(2, media.size)
        assertEquals(listOf(0, 1), media.map { it.sortOrder })

        val tokens = Regex("minddump-media://([^\\)\\s]+)")
            .findAll(capsules.first().content)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(2, tokens.size)
        assertEquals(media.sortedBy { it.sortOrder }.map { it.id.toString() }, tokens)
    }

    @Test
    fun navAutosave_newNote_reorderMedia_updatesSortOrderAndMarkdownSequence() = runBlocking {
        val repo = capsuleRepo()
        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            initialEditNoteId = null,
            newNoteDisplaySource = null,
            enableOverlayAutoSave = false,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.configureNavAutoSaveSource(TRIGGER_SOURCE_HOME_LIST)
        vm.onDraftChange("reorder media")
        vm.onAddPickedMedia(listOf(writeOneByOnePngToCache(), writeOneByOnePngToCache()))
        val second = vm.noteMediaItems.value[1]
        vm.onMoveMediaUp(second)
        vm.flushNavEditAutosaveNow()
        awaitNavAutosaveAfterFlush()

        val capsules = db.flashCapsuleDao().observeActiveDesc().first()
        val id = capsules.first().id
        val media = repo.listMediaItemsSync(id).sortedBy { it.sortOrder }
        assertEquals(2, media.size)
        val tokens = Regex("minddump-media://([^\\)\\s]+)")
            .findAll(capsules.first().content)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(listOf(media[0].id.toString(), media[1].id.toString()), tokens)
    }

    @Test
    fun overlayFlush_capsule_persistsMediaWithoutDebounceWait() = runBlocking {
        val repo = capsuleRepo()
        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            initialEditNoteId = null,
            newNoteDisplaySource = TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.onDraftChange("overlay and image")
        vm.onAddPickedMedia(listOf(writeOneByOnePngToCache()))
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        val capsules = db.flashCapsuleDao().observeActiveDesc().first()
        assertEquals(1, capsules.size)
        val id = capsules.first().id
        assertEquals(1, repo.listMediaItemsSync(id).size)
    }

    @Test
    fun overlayFlush_capsule_twoImages_persistsMarkdownAndMedia() = runBlocking {
        val repo = capsuleRepo()
        val deps = capsuleNoteDeps(repo)
        val vm = FlashNoteViewModel(
            app,
            initialEditNoteId = null,
            newNoteDisplaySource = TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
        vm.onDraftChange("overlay two images")
        vm.onAddPickedMedia(listOf(writeOneByOnePngToCache(), writeOneByOnePngToCache()))
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)

        val capsules = db.flashCapsuleDao().observeActiveDesc().first()
        assertEquals(1, capsules.size)
        val id = capsules.first().id
        val media = repo.listMediaItemsSync(id)
        assertEquals(2, media.size)
        val tokens = Regex("minddump-media://([^\\)\\s]+)")
            .findAll(capsules.first().content)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(2, tokens.size)
        assertEquals(media.sortedBy { it.sortOrder }.map { it.id.toString() }, tokens)
    }
}
