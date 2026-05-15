package com.minddump.app.web.usecase

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.domain.FlashCapsule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class CapsuleUseCasesTest {

    private lateinit var capsuleRepository: CapsuleRepository
    private lateinit var capsuleUseCases: CapsuleUseCases

    private val fixedNow: Long = 1718452800000L // 2024-06-15T12:00:00Z

    @Before
    fun setup() {
        capsuleRepository = mockk(relaxUnitFun = true)
        capsuleUseCases = CapsuleUseCases(capsuleRepository)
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

    private val dateFormat: SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }

    private fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

    // ======================================================================
    // Capsule CRUD — listing & reading
    // ======================================================================

    @Test
    fun `listActiveCapsules returns capsules from repository`() = runBlocking {
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "c1", content = "Note 1"), capsule(id = "c2", content = "Note 2")),
        )

        val result = capsuleUseCases.listActiveCapsules()

        assertEquals(2, result.size)
        assertEquals("c1", result[0].id)
        assertEquals("Note 1", result[0].content)
        assertEquals("c2", result[1].id)
    }

    @Test
    fun `listActiveCapsules returns empty list when no active capsules`() = runBlocking {
        every { capsuleRepository.observeActiveDesc() } returns flowOf(emptyList())

        val result = capsuleUseCases.listActiveCapsules()

        assertEquals(0, result.size)
    }

    @Test
    fun `getCapsuleDates returns sorted descending date strings`() = runBlocking {
        val today = fixedNow
        val yesterday = fixedNow - 24 * 60 * 60 * 1000
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = today), capsule(id = "2", createdAt = yesterday)),
        )

        val dates = capsuleUseCases.getCapsuleDates(filterType = null)

        assertEquals(2, dates.size)
        assertEquals(formatDate(today), dates[0])
        assertEquals(formatDate(yesterday), dates[1])
    }

    @Test
    fun `getCapsuleDates respects type filter`() = runBlocking {
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(
                capsule(id = "1", capsuleType = "FLASH"),
                capsule(id = "2", capsuleType = "IMPORTANT", createdAt = fixedNow - 48 * 60 * 60 * 1000L),
            ),
        )

        val flashOnly = capsuleUseCases.getCapsuleDates(filterType = "FLASH")
        assertEquals(1, flashOnly.size)
        assertEquals(formatDate(fixedNow), flashOnly[0])
    }

    @Test
    fun `getCapsuleDates treats blank filter as no filter`() = runBlocking {
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = fixedNow)),
        )

        val result = capsuleUseCases.getCapsuleDates(filterType = null)
        assertEquals(1, result.size)
    }

    @Test
    fun `getCapsulesByDate returns capsules for the matching day`() = runBlocking {
        val today = formatDate(fixedNow)
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = fixedNow)),
        )

        val result = capsuleUseCases.getCapsulesByDate(today, filterType = null)
        assertEquals(1, result.size)
        assertEquals("1", result[0].id)
        assertEquals("Test note", result[0].content)
    }

    @Test
    fun `getCapsulesByDate returns empty for day with no capsules`() = runBlocking {
        val today = formatDate(fixedNow)
        val tomorrow = fixedNow + 2 * 24 * 60 * 60 * 1000L
        every { capsuleRepository.observeActiveDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = tomorrow)),
        )

        val result = capsuleUseCases.getCapsulesByDate(today, filterType = null)
        assertEquals(0, result.size)
    }

    @Test
    fun `getCapsule returns capsule for existing id`() = runBlocking {
        coEvery { capsuleRepository.getById("c1") } returns capsule()

        val result = capsuleUseCases.getCapsule("c1")
        assertEquals("c1", result?.id)
    }

    @Test
    fun `getCapsule returns null for missing capsule`() = runBlocking {
        coEvery { capsuleRepository.getById("missing") } returns null

        val result = capsuleUseCases.getCapsule("missing")
        assertNull(result)
    }

    // ======================================================================
    // Save / Delete / Restore / Pin
    // ======================================================================

    @Test
    fun `saveCapsule inserts new capsule when id is null`() = runBlocking {
        val newId = "new-capsule-id"
        coEvery {
            capsuleRepository.insertNew(
                rawContent = "Hello world",
                capsuleType = "FLASH",
                inputMethod = "manual",
                source = "web",
            )
        } returns Result.success(newId)

        val result = capsuleUseCases.saveCapsule(
            id = null,
            content = "Hello world",
            capsuleType = "FLASH",
            source = "web",
        )
        assertEquals(newId, result)
    }

    @Test
    fun `saveCapsule updates existing capsule when id is present`() = runBlocking {
        val updatedId = "c1"
        coEvery {
            capsuleRepository.updateExisting(
                id = "c1",
                rawContent = "Updated",
                capsuleType = "TODO",
            )
        } returns Result.success(Unit)

        val result = capsuleUseCases.saveCapsule(
            id = updatedId,
            content = "Updated",
            capsuleType = "TODO",
            source = "web",
        )
        assertEquals(updatedId, result)
    }

    @Test
    fun `deleteCapsule calls softDeleteById`() = runBlocking {
        coEvery { capsuleRepository.softDeleteById("c1") } returns Result.success(Unit)
        capsuleUseCases.deleteCapsule("c1")
        coVerify { capsuleRepository.softDeleteById("c1") }
    }

    @Test
    fun `permanentlyDeleteCapsule calls deleteHardById`() = runBlocking {
        capsuleUseCases.permanentlyDeleteCapsule("c1")
        coVerify { capsuleRepository.deleteHardById("c1") }
    }

    @Test
    fun `restoreCapsule calls restoreById`() = runBlocking {
        coEvery { capsuleRepository.restoreById("c1") } returns Result.success(Unit)
        capsuleUseCases.restoreCapsule("c1")
        coVerify { capsuleRepository.restoreById("c1") }
    }

    @Test
    fun `togglePin calls togglePinned`() = runBlocking {
        coEvery { capsuleRepository.togglePinned("c1") } returns Result.success(Unit)
        capsuleUseCases.togglePin("c1")
        coVerify { capsuleRepository.togglePinned("c1") }
    }

    // ======================================================================
    // Archived capsules
    // ======================================================================

    @Test
    fun `getArchivedCapsuleDates returns sorted dates`() = runBlocking {
        val today = fixedNow
        val yesterday = fixedNow - 24 * 60 * 60 * 1000
        every { capsuleRepository.observeDeletedDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = today), capsule(id = "2", createdAt = yesterday)),
        )

        val dates = capsuleUseCases.getArchivedCapsuleDates()
        assertEquals(2, dates.size)
        assertEquals(formatDate(today), dates[0])
        assertEquals(formatDate(yesterday), dates[1])
    }

    @Test
    fun `listDeletedCapsules returns deleted capsules`() = runBlocking {
        every { capsuleRepository.observeDeletedDesc() } returns flowOf(
            listOf(capsule(id = "d1", content = "Deleted note")),
        )

        val result = capsuleUseCases.listDeletedCapsules()
        assertEquals(1, result.size)
        assertEquals("d1", result[0].id)
    }

    @Test
    fun `getArchivedCapsulesByDate returns deleted capsules for date`() = runBlocking {
        val today = formatDate(fixedNow)
        every { capsuleRepository.observeDeletedDesc() } returns flowOf(
            listOf(capsule(id = "1", createdAt = fixedNow)),
        )

        val result = capsuleUseCases.getArchivedCapsulesByDate(today)
        assertEquals(1, result.size)
        assertEquals("1", result[0].id)
    }

    // ======================================================================
    // Capsule type mapping
    // ======================================================================

    @Test
    fun `mapCapsuleType maps web color to core semantic`() {
        assertEquals("IMPORTANT", CapsuleUseCases.webColorToCoreType("RED"))
        assertEquals("TODO", CapsuleUseCases.webColorToCoreType("ORANGE"))
        assertEquals("FLASH", CapsuleUseCases.webColorToCoreType("BLUE"))
        assertEquals("CHAT", CapsuleUseCases.webColorToCoreType("GREEN"))
        assertEquals("INSPIRATION", CapsuleUseCases.webColorToCoreType("PURPLE"))
    }

    @Test
    fun `mapCapsuleType maps core semantic to web color`() {
        assertEquals("RED", CapsuleUseCases.coreTypeToWebColor("IMPORTANT"))
        assertEquals("ORANGE", CapsuleUseCases.coreTypeToWebColor("TODO"))
        assertEquals("BLUE", CapsuleUseCases.coreTypeToWebColor("FLASH"))
        assertEquals("GREEN", CapsuleUseCases.coreTypeToWebColor("CHAT"))
        assertEquals("PURPLE", CapsuleUseCases.coreTypeToWebColor("INSPIRATION"))
    }

    @Test
    fun `webColorToCoreType returns unknown type as-is`() {
        assertEquals("CUSTOM", CapsuleUseCases.webColorToCoreType("CUSTOM"))
        assertEquals("", CapsuleUseCases.webColorToCoreType(""))
    }

    @Test
    fun `coreTypeToWebColor returns unknown type as-is`() {
        assertEquals("CUSTOM", CapsuleUseCases.coreTypeToWebColor("CUSTOM"))
        assertEquals("", CapsuleUseCases.coreTypeToWebColor(""))
    }

    @Test
    fun `deleteHardAllArchived calls repository method`() = runBlocking {
        coEvery { capsuleRepository.deleteHardAllArchived() } returns Result.success(Unit)
        capsuleUseCases.deleteHardAllArchived()
        coVerify { capsuleRepository.deleteHardAllArchived() }
    }
}
