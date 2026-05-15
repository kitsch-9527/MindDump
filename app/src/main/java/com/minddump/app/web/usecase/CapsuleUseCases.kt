package com.minddump.app.web.usecase

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.domain.FlashCapsule
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Use-cases for capsule CRUD, archived capsule management, and capsule type mapping.
 *
 * All methods are [suspend] functions; callers (e.g. [com.minddump.app.web.MindDumpWebBridge])
 * should bridge with [kotlinx.coroutines.runBlocking] when needed for @JavascriptInterface.
 */
@Singleton
class CapsuleUseCases @Inject constructor(
    private val capsuleRepository: CapsuleRepository,
) {

    companion object {
        /**
         * Maps legacy color-based capsule type names to core [CapsuleType] enum names.
         */
        fun webColorToCoreType(type: String): String = when (type) {
            "BLUE" -> "FLASH"
            "RED" -> "IMPORTANT"
            "ORANGE" -> "TODO"
            "GREEN" -> "CHAT"
            "PURPLE" -> "INSPIRATION"
            "FLASH", "IMPORTANT", "TODO", "CHAT", "INSPIRATION" -> type
            else -> type
        }

        /**
         * Maps core [CapsuleType] semantic names back to legacy color names for the SPA.
         */
        fun coreTypeToWebColor(type: String): String = when (type) {
            "FLASH" -> "BLUE"
            "IMPORTANT" -> "RED"
            "TODO" -> "ORANGE"
            "CHAT" -> "GREEN"
            "INSPIRATION" -> "PURPLE"
            else -> type
        }
    }

    // =========================================================================
    // Capsule CRUD — listing & reading
    // =========================================================================

    /** Returns all active (non-deleted) capsules, newest first. */
    suspend fun listActiveCapsules(): List<FlashCapsule> =
        capsuleRepository.observeActiveDesc().first()

    /** Returns date strings for capsules with active capsules, optionally filtered by [filterType]. */
    suspend fun getCapsuleDates(filterType: String? = null): List<String> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return capsuleRepository.observeActiveDesc().first()
            .filter { filterType == null || it.capsuleType == filterType }
            .groupBy { fmt.format(Date(it.createdAt)) }
            .keys
            .sortedDescending()
    }

    /** Returns capsules for a specific [date] (formatted as "yyyy-MM-dd"), optionally filtered by [filterType]. */
    suspend fun getCapsulesByDate(date: String, filterType: String? = null): List<FlashCapsule> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        val dayStart = fmt.parse(date)!!.time
        val dayEnd = dayStart + 24 * 60 * 60 * 1000
        return capsuleRepository.observeActiveDesc().first()
            .filter { c ->
                c.createdAt in dayStart until dayEnd &&
                    (filterType == null || c.capsuleType == filterType)
            }
    }

    /** Returns a single capsule by [id], or null if not found. */
    suspend fun getCapsule(id: String): FlashCapsule? =
        capsuleRepository.getById(id)

    // =========================================================================
    // Save / Delete / Restore / Pin
    // =========================================================================

    /**
     * Inserts a new capsule (when [id] is null) or updates an existing one.
     * Returns the capsule id on success, or null on failure.
     */
    suspend fun saveCapsule(
        id: String?,
        content: String,
        capsuleType: String,
        source: String,
    ): String? {
        return if (id.isNullOrEmpty()) {
            capsuleRepository.insertNew(
                rawContent = content,
                capsuleType = capsuleType,
                inputMethod = "manual",
                source = source.ifBlank { "web" },
            ).getOrNull()
        } else {
            capsuleRepository.updateExisting(
                id = id,
                rawContent = content,
                capsuleType = capsuleType,
            ).fold(
                onSuccess = { id },
                onFailure = { null },
            )
        }
    }

    /** Soft-deletes a capsule by [id]. */
    suspend fun deleteCapsule(id: String): Result<Unit> =
        capsuleRepository.softDeleteById(id)

    /** Permanently deletes a capsule by [id]. */
    suspend fun permanentlyDeleteCapsule(id: String) {
        capsuleRepository.deleteHardById(id)
    }

    /** Restores a soft-deleted capsule by [id]. */
    suspend fun restoreCapsule(id: String): Result<Unit> =
        capsuleRepository.restoreById(id)

    /** Toggles the pinned state of a capsule. */
    suspend fun togglePin(id: String): Result<Unit> =
        capsuleRepository.togglePinned(id)

    // =========================================================================
    // Archived (deleted) capsules
    // =========================================================================

    /** Returns date strings for deleted capsules. */
    suspend fun getArchivedCapsuleDates(): List<String> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        return capsuleRepository.observeDeletedDesc().first()
            .groupBy { fmt.format(Date(it.createdAt)) }
            .keys
            .sortedDescending()
    }

    /** Returns all deleted capsules. */
    suspend fun listDeletedCapsules(): List<FlashCapsule> =
        capsuleRepository.observeDeletedDesc().first()

    /** Permanently deletes all archived capsules. */
    suspend fun deleteHardAllArchived(): Result<Unit> =
        capsuleRepository.deleteHardAllArchived()

    /** Returns deleted capsules for a specific [date] (formatted as "yyyy-MM-dd"). */
    suspend fun getArchivedCapsulesByDate(date: String): List<FlashCapsule> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        val dayStart = fmt.parse(date)!!.time
        val dayEnd = dayStart + 24 * 60 * 60 * 1000
        return capsuleRepository.observeDeletedDesc().first()
            .filter { it.createdAt in dayStart until dayEnd }
    }
}
