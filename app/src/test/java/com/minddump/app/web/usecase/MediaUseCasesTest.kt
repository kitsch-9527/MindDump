package com.minddump.app.web.usecase

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.domain.CapsuleMediaItem
import com.minddump.core.domain.FlashCapsule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import java.io.File
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MediaUseCasesTest {

    private lateinit var capsuleRepository: CapsuleRepository
    private lateinit var mediaUseCases: MediaUseCases

    private val fixedNow: Long = 1718452800000L

    @Before
    fun setup() {
        capsuleRepository = mockk(relaxUnitFun = true)
        mediaUseCases = MediaUseCases(capsuleRepository)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun capsule(
        id: String = "c1",
        capsuleType: String = "FLASH",
    ): FlashCapsule = FlashCapsule(
        id = id,
        content = "Test",
        capsuleType = capsuleType,
        inputMethod = "MANUAL",
        triggerSource = "web",
        createdAt = fixedNow,
        updatedAt = fixedNow,
        deletedAt = null,
        syncStatus = "LOCAL_ONLY",
        contentMode = "NOTE",
        tags = null,
        attributionSource = null,
    )

    // ======================================================================
    // removeMedia — remove by media ID
    // ======================================================================

    @Test
    fun `removeMedia calls removeMediaItem with correct id`() = runBlocking {
        coEvery { capsuleRepository.removeMediaItem(100L) } returns Result.success(Unit)

        val result = mediaUseCases.removeMedia(100L)
        assertEquals(Result.success(Unit), result)
        coVerify { capsuleRepository.removeMediaItem(100L) }
    }

    @Test
    fun `removeMedia returns error on repository failure`() = runBlocking {
        coEvery { capsuleRepository.removeMediaItem(999L) } returns
            Result.failure(IllegalStateException("media_item_not_found:999"))

        val result = mediaUseCases.removeMedia(999L)
        assert(result.isFailure)
    }

    // ======================================================================
    // deleteMedia — remove by capsule ID + media index
    // ======================================================================

    @Test
    fun `deleteMedia removes media item by index`() = runBlocking {
        every { capsuleRepository.observeMediaItems("c1") } returns flowOf(
            listOf(
                CapsuleMediaItem(id = 100L, capsuleId = "c1", uri = "file:///a.jpg", mimeType = "image/jpeg",
                    width = null, height = null, sizeBytes = null, sortOrder = 0, createdAt = 0L, updatedAt = 0L),
                CapsuleMediaItem(id = 101L, capsuleId = "c1", uri = "file:///b.jpg", mimeType = "image/jpeg",
                    width = null, height = null, sizeBytes = null, sortOrder = 1, createdAt = 0L, updatedAt = 0L),
            ),
        )
        coEvery { capsuleRepository.removeMediaItem(101L) } returns Result.success(Unit)

        mediaUseCases.deleteMedia("c1", 1)
        coVerify { capsuleRepository.removeMediaItem(101L) }
    }

    @Test
    fun `deleteMedia out-of-range index does nothing`() = runBlocking {
        every { capsuleRepository.observeMediaItems("c1") } returns flowOf(emptyList())

        mediaUseCases.deleteMedia("c1", 99)
        coVerify(exactly = 0) { capsuleRepository.removeMediaItem(any()) }
    }

    // ======================================================================
    // addMedia — add media to capsule
    // ======================================================================

    @Test
    fun `addMedia returns error for missing capsule`() = runBlocking {
        coEvery { capsuleRepository.getById("missing") } returns null

        val result = mediaUseCases.addMedia("missing", "file:///test.jpg", "image/jpeg")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("capsule_not_found") == true)
    }

    @Test
    fun `addMedia adds media record to repository`() = runBlocking {
        coEvery { capsuleRepository.getById("c1") } returns capsule()
        coEvery {
            capsuleRepository.addMedia(eq("c1"), eq("file:///test.jpg"), eq("image/jpeg"), any())
        } returns Result.success(
            CapsuleMediaItem(
                id = 100L, capsuleId = "c1", uri = "file:///test.jpg", mimeType = "image/jpeg",
                width = null, height = null, sizeBytes = null, sortOrder = 0, createdAt = 0L, updatedAt = 0L,
            ),
        )

        val result = mediaUseCases.addMedia("c1", "file:///test.jpg", "image/jpeg")
        assertTrue(result.isSuccess)
        assertEquals(100L, result.getOrNull()?.id)
        assertEquals("image/jpeg", result.getOrNull()?.mimeType)
    }

    // ======================================================================
    // guessExtension
    // ======================================================================

    @Test
    fun `guessExtension returns correct extension for image types`() {
        assertEquals(".jpg", MediaUseCases.guessExtension("image/jpeg"))
        assertEquals(".png", MediaUseCases.guessExtension("image/png"))
        assertEquals(".gif", MediaUseCases.guessExtension("image/gif"))
        assertEquals(".webp", MediaUseCases.guessExtension("image/webp"))
    }

    @Test
    fun `guessExtension returns correct extension for video types`() {
        assertEquals(".mp4", MediaUseCases.guessExtension("video/mp4"))
        assertEquals(".webm", MediaUseCases.guessExtension("video/webm"))
    }

    @Test
    fun `guessExtension returns correct extension for audio types`() {
        assertEquals(".mp3", MediaUseCases.guessExtension("audio/mpeg"))
        assertEquals(".wav", MediaUseCases.guessExtension("audio/wav"))
        assertEquals(".ogg", MediaUseCases.guessExtension("audio/ogg"))
    }

    @Test
    fun `guessExtension returns bin for unknown types`() {
        assertEquals(".bin", MediaUseCases.guessExtension("application/octet-stream"))
        assertEquals(".pdf", MediaUseCases.guessExtension("application/pdf"))
    }
}
