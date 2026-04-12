package com.example.minddump.feature.flashnote.ui

import android.app.Application
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.minddump.R
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import com.example.minddump.feature.flashnote.domain.QuickCaptureBackend
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlashNoteViewModelAndroidTest {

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
    fun saveWhitespace_setsEmptyErrorAndKeepsDraft() = runBlocking {
        val vm = FlashNoteViewModel(
            app,
            QuickCaptureBackend.FlashNotes(repository),
            null,
            "volume_key",
        )
        vm.onDraftChange(" \t ")
        vm.saveForNavSource("volume_key")
        var waited = 0
        while (vm.errorMessage.value == null && waited < 2_000) {
            delay(10)
            waited += 10
        }
        assertEquals(app.getString(R.string.flash_note_error_empty), vm.errorMessage.value)
        assertEquals(" \t ", vm.draft.value)
    }
}
