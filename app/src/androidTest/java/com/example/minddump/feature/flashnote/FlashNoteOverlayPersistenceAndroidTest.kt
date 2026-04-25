package com.example.minddump.feature.flashnote

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.minddump.app.navigation.TRIGGER_SOURCE_HOME_LIST
import com.example.minddump.app.navigation.TRIGGER_SOURCE_TILE
import com.example.minddump.app.navigation.TRIGGER_SOURCE_VOLUME_KEY
import com.example.minddump.feature.capture.domain.SubmitCaptureUseCase
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.editor.domain.LoadDraftUseCase
import com.example.minddump.feature.editor.domain.PublishDraftUseCase
import com.example.minddump.feature.editor.domain.UpdateDraftUseCase
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModel
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import com.example.minddump.feature.sharednote.data.DefaultCapsuleNoteGateway
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashNoteOverlayPersistenceAndroidTest {

    private lateinit var db: MindDumpDatabase
    private lateinit var repository: FlashNoteRepository
    private lateinit var app: Application

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        app = context.applicationContext as Application
        db = Room.inMemoryDatabaseBuilder(context, MindDumpDatabase::class.java).build()
        repository = FlashNoteRepository(db.flashNoteDao())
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

    private fun overlayCapsuleVm(
        capsuleRepo: CapsuleRepository,
        newNoteDisplaySource: String,
        overlayVolumeIdleAutosaveMsForTests: Long? = null,
    ): FlashNoteViewModel {
        val deps = capsuleNoteDeps(capsuleRepo)
        return FlashNoteViewModel(
            app,
            null,
            newNoteDisplaySource,
            enableOverlayAutoSave = true,
            overlayVolumeIdleAutosaveMsForTests = overlayVolumeIdleAutosaveMsForTests,
            injectedCapsuleGateway = deps.gateway,
            injectedLoadDraftUseCase = deps.loadDraft,
            injectedSubmitCaptureUseCase = deps.submitCapture,
            injectedUpdateDraftUseCase = deps.updateDraft,
            injectedPublishDraftUseCase = deps.publishDraft,
        )
    }

    private fun writeOneByOnePngToCache(): Uri {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
            Base64.DEFAULT,
        )
        val f = File(ctx.cacheDir, "overlay_capsule_media_${System.currentTimeMillis()}.png")
        f.writeBytes(bytes)
        return Uri.fromFile(f)
    }

    @Test
    fun upsertDraft_insertsThenUpdates() = runBlocking {
        val r1 = repository.upsertDraft(null, "  first  ", "volume_key_long_press")
        val id = r1.getOrNull()
        requireNotNull(id)
        val r2 = repository.upsertDraft(id, "second", "volume_key_long_press")
        assertEquals(id, r2.getOrNull())
        val item = repository.getById(id)
        assertEquals("second", item?.content)
    }

    @Test
    fun upsertDraft_emptyDoesNotInsert() = runBlocking {
        val r = repository.upsertDraft(null, "   ", "volume_key_long_press")
        assertNull(r.getOrNull())
        assertEquals(0, repository.observeAllDesc().first().size)
    }

    @Test
    fun overlayFlush_persistsWithoutDebounceWait() = runBlocking {
        val repo = capsuleRepo()
        val vm = overlayCapsuleVm(repo, TRIGGER_SOURCE_VOLUME_KEY)
        vm.onDraftChange("flush me")
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        val list = repo.observeActiveDesc().first()
        assertEquals(1, list.size)
        assertEquals("flush me", list.first().content)
    }

    @Test
    fun overlayDebounce_persistsLatestAfterQuietWindow() = runBlocking {
        val repo = capsuleRepo()
        val vm = overlayCapsuleVm(repo, TRIGGER_SOURCE_VOLUME_KEY)
        vm.onDraftChange("a")
        delay(200)
        vm.onDraftChange("ab")
        delay(200)
        vm.onDraftChange("abc")
        delay(700)
        val list = repo.observeActiveDesc().first()
        assertEquals(1, list.size)
        assertEquals("abc", list.first().content)
    }

    @Test
    fun overlayDiscard_removesSessionDraft() = runBlocking {
        val repo = capsuleRepo()
        val vm = overlayCapsuleVm(repo, TRIGGER_SOURCE_VOLUME_KEY)
        vm.onDraftChange("to discard")
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(1, repo.observeActiveDesc().first().size)
        vm.discardOverlaySessionIfNeeded()
        assertEquals(0, repo.observeActiveDesc().first().size)
    }

    @Test
    fun overlayDiscard_thenFlushDoesNotReinsert() = runBlocking {
        val repo = capsuleRepo()
        val vm = overlayCapsuleVm(repo, TRIGGER_SOURCE_VOLUME_KEY)
        vm.onDraftChange("cancel me")
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(1, repo.observeActiveDesc().first().size)
        vm.discardOverlaySessionIfNeeded()
        assertEquals(0, repo.observeActiveDesc().first().size)
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(
            "onStop flush after cancel must not re-insert",
            0,
            repo.observeActiveDesc().first().size,
        )
    }

    @Test
    fun overlayDiscard_beforePersist_flushDoesNotInsert() = runBlocking {
        val repo = capsuleRepo()
        val vm = overlayCapsuleVm(repo, TRIGGER_SOURCE_VOLUME_KEY)
        vm.onDraftChange("abandon without debounce")
        vm.discardOverlaySessionIfNeeded()
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(0, repo.observeActiveDesc().first().size)
    }

    @Test
    fun overlayVolumeIdleAutosave_persistsAfterDelayWithoutSaveClick() = runBlocking {
        val repo = capsuleRepo()
        val vm = overlayCapsuleVm(
            repo,
            TRIGGER_SOURCE_VOLUME_KEY,
            overlayVolumeIdleAutosaveMsForTests = 50L,
        )
        vm.onDraftChange("idle persist")
        delay(120)
        val list = repo.observeActiveDesc().first()
        assertEquals(1, list.size)
        assertEquals("idle persist", list.first().content)
    }

    @Test
    fun overlayResetForNewTrigger_clearsDraftAndStartsNewPersistSession() = runBlocking {
        val repo = capsuleRepo()
        val vm = overlayCapsuleVm(repo, TRIGGER_SOURCE_VOLUME_KEY)
        vm.onDraftChange("first session")
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(1, repo.observeActiveDesc().first().size)
        vm.resetOverlaySessionForNewTrigger()
        assertEquals("", vm.draft.first())
        vm.onDraftChange("second session")
        delay(700)
        val list = repo.observeActiveDesc().first()
        assertEquals(2, list.size)
    }

    @Test
    fun overlayTileHasNoVolumeIdleAutosaveTimer() = runBlocking {
        val repo = capsuleRepo()
        val vm = overlayCapsuleVm(
            repo,
            TRIGGER_SOURCE_TILE,
            overlayVolumeIdleAutosaveMsForTests = 50L,
        )
        vm.onDraftChange("tile only")
        delay(120)
        assertEquals(0, repo.observeActiveDesc().first().size)
    }

    @Test
    fun overlayFlush_capsule_restoresMediaWhenEditingSameCapsule() = runBlocking {
        val repo = capsuleRepo()
        val depsSave = capsuleNoteDeps(repo)
        val vmSave = FlashNoteViewModel(
            app,
            initialEditNoteId = null,
            newNoteDisplaySource = TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true,
            injectedCapsuleGateway = depsSave.gateway,
            injectedLoadDraftUseCase = depsSave.loadDraft,
            injectedSubmitCaptureUseCase = depsSave.submitCapture,
            injectedUpdateDraftUseCase = depsSave.updateDraft,
            injectedPublishDraftUseCase = depsSave.publishDraft,
        )
        vmSave.onDraftChange("overlay capsule with image")
        vmSave.onAddPickedMedia(listOf(writeOneByOnePngToCache()))
        vmSave.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        val capsuleId = db.flashCapsuleDao().observeActiveDesc().first().first().id

        val depsReload = capsuleNoteDeps(repo)
        val vmReload = FlashNoteViewModel(
            app,
            initialEditNoteId = capsuleId,
            newNoteDisplaySource = TRIGGER_SOURCE_HOME_LIST,
            enableOverlayAutoSave = false,
            injectedCapsuleGateway = depsReload.gateway,
            injectedLoadDraftUseCase = depsReload.loadDraft,
            injectedSubmitCaptureUseCase = depsReload.submitCapture,
            injectedUpdateDraftUseCase = depsReload.updateDraft,
            injectedPublishDraftUseCase = depsReload.publishDraft,
        )
        var waited = 0
        while (vmReload.noteMediaItems.value.isEmpty() && waited < 3_000) {
            delay(20)
            waited += 20
        }
        assertEquals(1, vmReload.noteMediaItems.value.size)
        assertTrue(vmReload.draft.value.contains("minddump-media://"))
    }
}
