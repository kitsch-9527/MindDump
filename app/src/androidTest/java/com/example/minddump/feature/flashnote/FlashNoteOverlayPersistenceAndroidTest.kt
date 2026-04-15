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
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import com.example.minddump.feature.flashnote.domain.QuickCaptureBackend
import com.example.minddump.feature.flashnote.ui.FlashNoteViewModel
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
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true
        )
        vm.onDraftChange("flush me")
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        val list = repository.observeAllDesc().first()
        assertEquals(1, list.size)
        assertEquals("flush me", list.first().content)
    }

    @Test
    fun overlayDebounce_persistsLatestAfterQuietWindow() = runBlocking {
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true
        )
        vm.onDraftChange("a")
        delay(200)
        vm.onDraftChange("ab")
        delay(200)
        vm.onDraftChange("abc")
        delay(700)
        val list = repository.observeAllDesc().first()
        assertEquals(1, list.size)
        assertEquals("abc", list.first().content)
    }

    @Test
    fun overlayDiscard_removesSessionDraft() = runBlocking {
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true
        )
        vm.onDraftChange("to discard")
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(1, repository.observeAllDesc().first().size)
        vm.discardOverlaySessionIfNeeded()
        assertEquals(0, repository.observeAllDesc().first().size)
    }

    @Test
    fun overlayDiscard_thenFlushDoesNotReinsert() = runBlocking {
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true
        )
        vm.onDraftChange("cancel me")
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(1, repository.observeAllDesc().first().size)
        vm.discardOverlaySessionIfNeeded()
        assertEquals(0, repository.observeAllDesc().first().size)
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(
            "onStop flush after cancel must not re-insert",
            0,
            repository.observeAllDesc().first().size
        )
    }

    @Test
    fun overlayDiscard_beforePersist_flushDoesNotInsert() = runBlocking {
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true
        )
        vm.onDraftChange("abandon without debounce")
        vm.discardOverlaySessionIfNeeded()
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(0, repository.observeAllDesc().first().size)
    }

    @Test
    fun overlayVolumeIdleAutosave_persistsAfterDelayWithoutSaveClick() = runBlocking {
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true,
            overlayVolumeIdleAutosaveMsForTests = 50L,
        )
        vm.onDraftChange("idle persist")
        delay(120)
        val list = repository.observeAllDesc().first()
        assertEquals(1, list.size)
        assertEquals("idle persist", list.first().content)
    }

    @Test
    fun overlayResetForNewTrigger_clearsDraftAndStartsNewPersistSession() = runBlocking {
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true
        )
        vm.onDraftChange("first session")
        vm.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        assertEquals(1, repository.observeAllDesc().first().size)
        vm.resetOverlaySessionForNewTrigger()
        assertEquals("", vm.draft.first())
        vm.onDraftChange("second session")
        delay(700)
        val list = repository.observeAllDesc().first()
        assertEquals(2, list.size)
    }

    @Test
    fun overlayTileHasNoVolumeIdleAutosaveTimer() = runBlocking {
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            TRIGGER_SOURCE_TILE,
            enableOverlayAutoSave = true,
            overlayVolumeIdleAutosaveMsForTests = 50L,
        )
        vm.onDraftChange("tile only")
        delay(120)
        assertEquals(0, repository.observeAllDesc().first().size)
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
    fun overlayFlush_capsule_restoresMediaWhenEditingSameCapsule() = runBlocking {
        val capsuleRepo = CapsuleRepository(
            db,
            db.flashCapsuleDao(),
            db.todoItemDao(),
            db.capsuleMediaItemDao(),
        )
        val vmSave = FlashNoteViewModel(
            app,
            QuickCaptureBackend.Capsules(capsuleRepo),
            initialEditNoteId = null,
            newNoteDisplaySource = TRIGGER_SOURCE_VOLUME_KEY,
            enableOverlayAutoSave = true,
        )
        vmSave.onDraftChange("overlay capsule with image")
        vmSave.onAddPickedMedia(listOf(writeOneByOnePngToCache()))
        vmSave.flushOverlayDraftNow(TRIGGER_SOURCE_VOLUME_KEY)
        val capsuleId = db.flashCapsuleDao().observeActiveDesc().first().first().id

        val vmReload = FlashNoteViewModel(
            app,
            QuickCaptureBackend.Capsules(capsuleRepo),
            initialEditNoteId = capsuleId,
            newNoteDisplaySource = TRIGGER_SOURCE_HOME_LIST,
            enableOverlayAutoSave = false,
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
