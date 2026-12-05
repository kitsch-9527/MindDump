package com.example.minddump.feature.share

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.minddump.app.navigation.TRIGGER_SOURCE_SYSTEM_SHARE
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import com.example.minddump.feature.share.domain.SaveSharedPayloadUseCase
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import com.example.minddump.feature.sharednote.data.DefaultCapsuleNoteGateway
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShareIngressSaveAndroidTest {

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

    private fun gateway(): CapsuleNoteGateway {
        val repo = CapsuleRepository(db, db.flashCapsuleDao(), db.todoItemDao(), db.capsuleMediaItemDao(), app.filesDir)
        return DefaultCapsuleNoteGateway(repo)
    }

    @Test
    fun save_textPlain_persistsCapsule() = runBlocking {
        val useCase = SaveSharedPayloadUseCase(gateway())
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "share text from test")
        }
        val id = useCase.execute(app, intent).getOrThrow()
        val capsule = db.flashCapsuleDao().observeActiveDesc().first().single()
        assertEquals(id, capsule.id)
        assertEquals("share text from test", capsule.content)
        assertEquals(TRIGGER_SOURCE_SYSTEM_SHARE, capsule.source)
    }

    @Test
    fun save_imageStream_importsAndPersists() = runBlocking {
        val bytes = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
            Base64.DEFAULT,
        )
        val f = File(app.cacheDir, "share_test_${System.currentTimeMillis()}.png")
        f.writeBytes(bytes)
        val uri = Uri.fromFile(f)

        val useCase = SaveSharedPayloadUseCase(gateway())
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
        }
        val id = useCase.execute(app, intent).getOrThrow()
        val capsule = db.flashCapsuleDao().getById(id)!!
        assertTrue(capsule.content.contains("minddump-media://"))
        val media = db.capsuleMediaItemDao().listByCapsuleIdSync(id)
        assertEquals(1, media.size)
        assertTrue(media.first().uri.startsWith("file://"))
    }
}
