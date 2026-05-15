package com.minddump.app.web.usecase

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.domain.FlashCapsule
import com.minddump.core.voice.VoiceCapture
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VoiceUseCasesTest {

    private lateinit var capsuleRepository: CapsuleRepository
    private lateinit var voiceCapture: VoiceCapture
    private lateinit var voiceUseCases: VoiceUseCases

    private val fixedNow: Long = 1718452800000L

    @Before
    fun setup() {
        capsuleRepository = mockk(relaxUnitFun = true)
        voiceCapture = mockk(relaxUnitFun = true)
        every { voiceCapture.isModelInstalled() } returns false
        voiceUseCases = VoiceUseCases(
            capsuleRepository = capsuleRepository,
            sherpaVoiceCapture = voiceCapture,
        )
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun capsule(
        id: String = "c1",
        voiceRecordingPath: String? = null,
    ): FlashCapsule = FlashCapsule(
        id = id,
        content = "Test note",
        capsuleType = "FLASH",
        inputMethod = "MANUAL",
        triggerSource = "web",
        createdAt = fixedNow,
        updatedAt = fixedNow,
        deletedAt = null,
        syncStatus = "LOCAL_ONLY",
        contentMode = "NOTE",
        voiceRecordingPath = voiceRecordingPath,
        tags = null,
        attributionSource = null,
    )

    @Test
    fun `startVoiceCapture returns voice_unavailable without voice engine`() {
        val withoutEngine = VoiceUseCases(
            capsuleRepository = capsuleRepository,
            sherpaVoiceCapture = null,
        )
        val result = withoutEngine.startVoiceCapture("single", onEvent = { _, _ -> })
        assertEquals("voice_unavailable", result.error)
    }

    @Test
    fun `stopVoiceCapture returns empty result`() {
        val result = voiceUseCases.stopVoiceCapture()
        assertTrue(result.isEmpty())
    }

    @Test
    fun `playVoiceRecording returns error for missing capsule`() = runBlocking {
        coEvery { capsuleRepository.getById("missing") } returns null

        val result = voiceUseCases.playVoiceRecording("missing")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("capsule_not_found") == true)
    }

    @Test
    fun `playVoiceRecording returns no_recording when path is null`() = runBlocking {
        coEvery { capsuleRepository.getById("c1") } returns capsule(voiceRecordingPath = null)

        val result = voiceUseCases.playVoiceRecording("c1")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("no_recording") == true)
    }

    @Test
    fun `playVoiceRecording returns no_recording when path is blank`() = runBlocking {
        coEvery { capsuleRepository.getById("c1") } returns capsule(voiceRecordingPath = "  ")

        val result = voiceUseCases.playVoiceRecording("c1")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("no_recording") == true)
    }

    @Test
    fun `isModelInstalled returns false when voice engine is null`() {
        val withoutEngine = VoiceUseCases(
            capsuleRepository = capsuleRepository,
            sherpaVoiceCapture = null,
        )
        assertFalse(withoutEngine.isModelInstalled())
    }

    @Test
    fun `isModelInstalled delegates to voice capture`() {
        every { voiceCapture.isModelInstalled() } returns true
        assertTrue(voiceUseCases.isModelInstalled())
    }

    @Test
    fun `startModelInstall returns started status even with engine`() {
        val result = voiceUseCases.startModelInstall()
        assertEquals("started", result.first)
    }
}
