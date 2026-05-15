package com.minddump.core.sync.core

import android.os.Build
import android.os.SystemClock
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.sync.FnsSyncLog
import com.minddump.core.sync.protocol.fnsContentHash
import com.minddump.core.sync.protocol.fnsPathHash
import com.minddump.core.sync.ws.FnsWsClientIdentity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds and sends the outbound note push queue.
 *
 * Responsibilities:
 * - Queries [CapsuleRepository] for pending NOTE capsules
 * - Groups them by jot day and builds merged day-file content
 * - Sends [NoteModify] frames via the [send] lambda and marks capsules as synced or failed
 * - Delegates attachment upload to [FnsAttachmentTransfer] after all groups are pushed
 *
 * This class does **not** own the WebSocket event loop; the caller is responsible for
 * dispatching inbound events during the push phase (e.g. FileUpload / FileUploadAck).
 */
class FnsPushProcessor(
    private val capsuleRepository: CapsuleRepository,
    private val noteSyncCursorStore: FnsNoteSyncCursorStore,
    private val fileSyncCursorStore: FnsFileSyncCursorStore,
    private val appFilesDir: java.io.File,
    private val appVersionName: String,
) {

    // ---------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------

    /**
     * Returns pending capsules that should be pushed this session, or empty list if none.
     * Never returns null.
     */
    suspend fun loadPendingForPush(
        settings: TriggerSettings,
        inboundLogTag: String,
    ): List<com.minddump.core.domain.FlashCapsule> {
        FnsSyncLog.i("$inboundLogTag phase=list_pending includeStaleLocalOnly=true")
        val pending = capsuleRepository.listPendingPushNoteCapsules(includeStaleLocalOnlyNotes = true)
        val byStatus = pending.groupingBy { it.syncStatus }.eachCount()
        FnsSyncLog.i(
            "$inboundLogTag phase=pending_loaded total=${pending.size} byStatus=$byStatus " +
                "contentModeBreakdown=${pending.groupingBy { it.contentMode }.eachCount()}",
        )
        val notesToSend = pending.filter { it.contentMode == ContentModeValues.NOTE }
        if (notesToSend != pending) {
            FnsSyncLog.i(
                "$inboundLogTag phase=filter_notes skipNonNote=${pending.size - notesToSend.size} " +
                    "(TODO/other modes excluded from NoteModify)",
            )
        }
        FnsSyncLog.i(
            "$inboundLogTag phase=queue noteCount=${notesToSend.size} ids=" +
                notesToSend.joinToString(prefix = "[", postfix = "]", separator = ",") { "${it.id}" },
        )
        notesToSend.forEach { c ->
            FnsSyncLog.i(
                "$inboundLogTag queue_item id=${c.id} status=${c.syncStatus} contentMode=${c.contentMode} " +
                    "contentLen=${c.content.length} firstLine=${FnsSyncLog.firstLinePreview(c.content)} " +
                    "createdAt=${c.createdAt} updatedAt=${c.updatedAt}",
            )
        }
        return notesToSend
    }

    /**
     * Sends [NoteModify] for all pending notes grouped by jot day.
     *
     * @param syncedIds set to which successfully-pushed capsule IDs are added
     * @return [SyncNowResult.Success] if all groups pushed, [SyncNowResult.Failure] otherwise
     */
    suspend fun pushAllGroups(
        settings: TriggerSettings,
        notesToSend: List<com.minddump.core.domain.FlashCapsule>,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        runId: String,
        syncedIds: MutableSet<String>,
    ): SyncNowResult {
        val groups = notesToSend.groupBy { jotDayKeyFromCapsule(it) }.toSortedMap()
        FnsSyncLog.i(
            "$inboundLogTag phase=push_loop start capsuleCount=${notesToSend.size} jotDayGroups=${groups.size}",
        )
        var allOk = true
        var groupIndex = 0
        for ((dayKey, groupCapsules) in groups) {
            groupIndex++
            if (!pushSingleGroup(
                    dayKey = dayKey,
                    capsules = groupCapsules,
                    groupIndex = groupIndex,
                    totalGroups = groups.size,
                    settings = settings,
                    send = send,
                    inboundLogTag = inboundLogTag,
                    syncedIds = syncedIds,
                )
            ) {
                allOk = false
            }
        }
        val resultLabel =
            if (allOk) "Success" else "Failure(fns_send_failed)"
        FnsSyncLog.i(
            "$inboundLogTag phase=push_loop_done result=$resultLabel allOk=$allOk syncedIds=$syncedIds " +
                "elapsedMs=${SystemClock.elapsedRealtime()}",
        )
        return if (allOk) SyncNowResult.Success else SyncNowResult.Failure("fns_send_failed")
    }

    /**
     * Marks any capsules that weren't synced (not in [syncedIds]) as [SyncStatusValues.SYNC_FAILED].
     */
    suspend fun markFailedOnException(
        notesToSend: List<com.minddump.core.domain.FlashCapsule>,
        syncedIds: Set<String>,
        inboundLogTag: String,
        runId: String,
    ) {
        for (capsule in notesToSend) {
            if (capsule.id !in syncedIds) {
                capsuleRepository.updateSyncStatusIfUpdatedAt(
                    id = capsule.id,
                    status = SyncStatusValues.SYNC_FAILED,
                    expectedUpdatedAt = capsule.updatedAt,
                )
                FnsSyncLog.w("$inboundLogTag capsule id=${capsule.id} marked SYNC_FAILED after exception")
            }
        }
    }

    /**
     * Sends initial [NoteSync] frame.
     */
    suspend fun sendInitialNoteSync(
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        val lastTimeMillis = noteSyncCursorStore.getLastTimeMillis()
        val payload =
            JSONObject()
                .put("context", java.util.UUID.randomUUID().toString())
                .put("vault", settings.fnsVault)
                .put("lastTime", lastTimeMillis.coerceAtLeast(0L))
                .put("notes", JSONArray())
                .toString()
        val sent = send("NoteSync", payload)
        FnsSyncLog.i(
            "$inboundLogTag NoteSync initial_request sent=$sent lastTime=$lastTimeMillis " +
                "payloadBytes=${payload.length}",
        )
    }

    /**
     * Sends initial [FileSync] frame.
     */
    suspend fun sendInitialFileSync(
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        val (payload, lastTime, fileCount) =
            withContext(Dispatchers.IO) {
                val lastTimeMs = fileSyncCursorStore.getLastTimeMillis()
                val pairs = capsuleRepository.listAllAttachmentFileMetasForInitialSync()
                val filesArr = JSONArray()
                var included = 0
                val prefix = settings.notePathPrefix
                for ((remotePathRaw, file) in pairs) {
                    val norm = normalizeVaultRelativeAttachmentPath(remotePathRaw) ?: continue
                    if (!file.isFile) continue
                    val vaultPath = toVaultAttachmentPath(norm, prefix) ?: continue
                    val meta = fnsAttachmentMetaFromFile(file, vaultPath)
                    filesArr.put(
                        JSONObject()
                            .put("path", meta.vaultRelativePath)
                            .put("pathHash", meta.pathHash)
                            .put("contentHash", meta.contentHash)
                            .put("mtime", meta.mtime)
                            .put("ctime", meta.ctime)
                            .put("size", meta.size),
                    )
                    included++
                }
                val payloadStr =
                    JSONObject()
                        .put("context", java.util.UUID.randomUUID().toString())
                        .put("vault", settings.fnsVault)
                        .put("lastTime", lastTimeMs.coerceAtLeast(0L))
                        .put("files", filesArr)
                        .toString()
                Triple(payloadStr, lastTimeMs, included)
            }
        val sent = send(com.minddump.core.sync.protocol.FnsFileSyncAction.FILE_SYNC, payload)
        FnsSyncLog.i(
            "$inboundLogTag FileSync initial_request sent=$sent lastTime=$lastTime files=$fileCount " +
                "payloadBytes=${payload.length}",
        )
    }

    /**
     * Constructs [FnsWsClientIdentity] from trigger settings.
     */
    fun fnsClientIdentity(settings: TriggerSettings): FnsWsClientIdentity {
        val displayName =
            settings.fnsClientDeviceName.trim().ifBlank {
                Build.MODEL.orEmpty().trim().ifBlank { "MindDump" }
            }
        return FnsWsClientIdentity(
            displayName = displayName,
            appVersion = appVersionName.trim().ifBlank { "0" },
        )
    }

    // ---------------------------------------------------------------
    // Day-file path helpers (package-internal for test support)
    // ---------------------------------------------------------------

    fun jotDayKeyFromCapsule(
        capsule: com.minddump.core.domain.FlashCapsule,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(capsule.createdAt).atZone(zoneId).format(JOT_DAY_KEY_FORMATTER)

    fun isVaultRelativeJotDayFile(
        path: String,
        notePathPrefix: String = "Jots/",
        filenameFormat: String = DEFAULT_JOT_FILENAME_FORMAT,
    ): Boolean {
        val p = path.trim().replace('\\', '/')
        val prefix = notePathPrefix.trim().replace('\\', '/').trim('/')
        return p.startsWith("$prefix/", ignoreCase = true) &&
            p.endsWith(".md", ignoreCase = true) &&
            buildJotDayFileRegex(notePathPrefix, filenameFormat).matches(p)
    }

    fun dateStrYYYYMMDDFromJotVaultPath(
        path: String,
        notePathPrefix: String = "Jots/",
        filenameFormat: String = DEFAULT_JOT_FILENAME_FORMAT,
    ): String? {
        val p = path.trim().replace('\\', '/')
        return buildJotDayFileRegex(notePathPrefix, filenameFormat).matchEntire(p)?.groupValues?.get(1)
    }

    fun jotVaultRelativePathForDate(
        dateStrYYYYMMDD: String,
        notePathPrefix: String = "Jots/",
        filenameFormat: String = DEFAULT_JOT_FILENAME_FORMAT,
    ): String {
        val prefix = notePathPrefix.trim().replace('\\', '/').trim('/')
        val format = if (filenameFormat.isBlank()) DEFAULT_JOT_FILENAME_FORMAT else filenameFormat
        return "$prefix/" + format.replace("{date}", dateStrYYYYMMDD)
    }

    fun buildJotDayFileRegex(notePathPrefix: String, filenameFormat: String): Regex {
        val prefix = notePathPrefix.trim().replace('\\', '/').trim('/')
        val format = if (filenameFormat.isBlank()) DEFAULT_JOT_FILENAME_FORMAT else filenameFormat
        val escapedPrefix = Regex.escape(prefix)
        // NOTE: Manual escaping is required here because Regex.escape() uses \Q...\E
        // literal quoting, which would prevent {date} replacement from working.
        val escapedFormat = buildString {
            var i = 0
            while (i < format.length) {
                if (format.startsWith("{date}", i)) {
                    append("(\\d{8})")
                    i += "{date}".length
                } else {
                    val c = format[i]
                    if (c in setOf('<', '(', '[', '{', '\\', '^', '-', '=', '$', '!', '|', ']', '}', ')', '?', '*', '+', '.', '>')) {
                        append('\\')
                    }
                    append(c)
                    i++
                }
            }
        }
        return Regex("^$escapedPrefix/$escapedFormat$", RegexOption.IGNORE_CASE)
    }

    // ---------------------------------------------------------------
    // Private push helpers
    // ---------------------------------------------------------------

    private suspend fun pushSingleGroup(
        dayKey: String,
        capsules: List<com.minddump.core.domain.FlashCapsule>,
        groupIndex: Int,
        totalGroups: Int,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        syncedIds: MutableSet<String>,
    ): Boolean {
        val path = jotVaultRelativePathForDate(dayKey, settings.notePathPrefix, settings.multiFileFormat)
        var merged = capsuleRepository.readJotDayFileCache(dayKey)
        val useFixedTag = settings.useFixedTag
        val fixedTag = settings.fixedTag
        if (merged.isBlank() && settings.enableTagsInFrontmatter) {
            val firstCapsule = capsules.minByOrNull { it.createdAt }
            val userTags = decodeUserTagsFromJson(firstCapsule?.tags)
            val frontmatterTags = if (useFixedTag && fixedTag.isNotBlank()) {
                val fixedClean = fixedTag.trim().replace(Regex("^#+"), "")
                if (fixedClean.isNotEmpty() && fixedClean !in userTags) {
                    userTags + fixedClean
                } else {
                    userTags
                }
            } else {
                userTags
            }
            if (frontmatterTags.isNotEmpty()) {
                merged = buildYamlFrontmatter(frontmatterTags) + "\n"
            }
        }
        for (cap in capsules.sortedBy { it.updatedAt }) {
            val entity = capsuleRepository.ensureCapsuleHasJotIdentityForPush(cap.id)
            if (entity == null) {
                FnsSyncLog.w("$inboundLogTag jot_push skip id=${cap.id} (missing row or not NOTE)")
                continue
            }
            val block = capsuleRepository.buildJotBlockForOutbound(entity, path, useFixedTag, fixedTag)
            merged = mergeJotBlockIntoDayMarkdown(merged, block, path)
        }
        capsuleRepository.writeJotDayFileCache(dayKey, merged)
        val wireContent = merged
        val contentHash = fnsContentHash(wireContent)
        val mtime = capsules.maxOf { it.updatedAt }
        val ctime = capsules.minOf { it.createdAt }
        val payload =
            JSONObject()
                .put("vault", settings.fnsVault)
                .put("ctime", ctime)
                .put("mtime", mtime)
                .put("path", path)
                .put("pathHash", fnsPathHash(path))
                .put("content", wireContent)
                .put("contentHash", contentHash)
                .toString()
        FnsSyncLog.i(
            "$inboundLogTag push group=$groupIndex/$totalGroups day=$dayKey " +
                "path=$path capsules=${capsules.size} pathHash=${fnsPathHash(path)} " +
                "contentHash=$contentHash payloadBytes=${payload.length} " +
                "firstLine=${FnsSyncLog.firstLinePreview(wireContent)}",
        )
        val sendT0 = SystemClock.elapsedRealtime()
        val sent = send("NoteModify", payload)
        FnsSyncLog.i(
            "$inboundLogTag push group=$groupIndex/$totalGroups day=$dayKey " +
                "NoteModify sent=$sent sendElapsedMs=${SystemClock.elapsedRealtime() - sendT0}",
        )
        if (sent) {
            for (cap in capsules) {
                val updated =
                    capsuleRepository.markNoteSyncedAfterPushIfUpdatedAt(
                        id = cap.id,
                        expectedUpdatedAt = cap.updatedAt,
                    )
                if (updated) {
                    syncedIds.add(cap.id)
                    FnsSyncLog.i(
                        "$inboundLogTag capsule id=${cap.id} -> SYNCED dbRowUpdated=true path=$path",
                    )
                } else {
                    FnsSyncLog.w(
                        "$inboundLogTag capsule id=${cap.id} ws_ok db_update=false " +
                            "(concurrent local edit?) expectedUpdatedAt=${cap.updatedAt}",
                    )
                }
            }
            return true
        } else {
            for (cap in capsules) {
                capsuleRepository.updateSyncStatusIfUpdatedAt(
                    id = cap.id,
                    status = SyncStatusValues.SYNC_FAILED,
                    expectedUpdatedAt = cap.updatedAt,
                )
                FnsSyncLog.e(
                    "$inboundLogTag capsule id=${cap.id} -> SYNC_FAILED reason=ws_send_false jotDay=$dayKey",
                )
            }
            return false
        }
    }

    private fun mergeJotBlockIntoDayMarkdown(
        merged: String,
        block: JotBlock,
        path: String,
    ): String {
        val hasBlockId = JotBlockCodec.parseJotBlocks(merged, path).any { it.id == block.id }
        val piece = JotBlockCodec.formatJotBlock(block).trimEnd()
        return if (hasBlockId) {
            JotBlockCodec.replaceJotBlockById(merged, block.id, block, path)
        } else if (merged.isBlank()) {
            "$piece\n"
        } else {
            merged.trimEnd() + "\n\n" + piece + "\n"
        }
    }

    private fun normalizeVaultRelativeAttachmentPath(path: String): String? {
        if (path.isBlank()) return null
        val s = path.replace('\\', '/').trim().trimStart('/')
        if (s.contains("..")) return null
        if (!s.startsWith("attachments/")) return null
        return s
    }

    private fun toVaultAttachmentPath(relPath: String, notePathPrefix: String): String? {
        val norm = normalizeVaultRelativeAttachmentPath(relPath) ?: return null
        val prefix = notePathPrefix.trim('/')
        return if (prefix.isNotEmpty()) "$prefix/$norm" else norm
    }

    private fun fnsAttachmentMetaFromFile(
        file: java.io.File,
        vaultRelativePath: String,
    ): FnsLocalAttachmentFileMeta {
        val (ctime, mtime) = fileTimesMillis(file)
        val size = file.length()
        return FnsLocalAttachmentFileMeta(
            vaultRelativePath = vaultRelativePath,
            pathHash = fnsPathHash(vaultRelativePath),
            contentHash = com.minddump.core.sync.protocol.sha256HexOfFile(file),
            mtime = mtime,
            ctime = ctime,
            size = size,
        )
    }

    private fun fileTimesMillis(file: java.io.File): Pair<Long, Long> {
        val mtime = file.lastModified().coerceAtLeast(0L)
        val ctime =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val attr = java.nio.file.Files.readAttributes(
                        file.toPath(),
                        java.nio.file.attribute.BasicFileAttributes::class.java,
                    )
                    val c = attr.creationTime().toMillis()
                    if (c > 0L) c else mtime
                }.getOrElse { mtime }
            } else {
                mtime
            }
        return ctime to mtime
    }

    // ---------------------------------------------------------------
    // Helper types & companions
    // ---------------------------------------------------------------

    private data class FnsLocalAttachmentFileMeta(
        val vaultRelativePath: String,
        val pathHash: String,
        val contentHash: String,
        val mtime: Long,
        val ctime: Long,
        val size: Long,
    )

    private fun buildYamlFrontmatter(tags: List<String>): String {
        val tagLines = tags.joinToString("\n") { "  - $it" }
        return "---\ntags:\n$tagLines\n---"
    }

    private fun decodeUserTagsFromJson(tagsJson: String?): List<String> {
        if (tagsJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(tagsJson)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getString(i))
                }
            }.filter { it !in JOT_TYPE_TAGS }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val DEFAULT_JOT_FILENAME_FORMAT = "mindump-{date}.md"
        private val JOT_DAY_KEY_FORMATTER: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE
        private val JOT_TYPE_TAGS =
            setOf("闪念/重要", "闪念/待办", "闪念/灵感", "闪念/聊天", "闪念/笔记")
    }
}
