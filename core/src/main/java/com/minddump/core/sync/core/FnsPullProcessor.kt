package com.minddump.core.sync.core

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.sync.FnsSyncLog
import com.minddump.core.sync.protocol.FnsFileSyncAction
import com.minddump.core.sync.protocol.fnsPathHash
import org.json.JSONObject

/**
 * Handles inbound FNS pull frames for both NoteSync and FileSync protocols.
 *
 * Responsibilities:
 * - Dispatch inbound text frames to the correct handler (NoteSync vs FileSync)
 * - Apply incoming note modifications, deletes, renames
 * - Advance sync cursors
 * - Track [NoteSyncEnd] + [FileSyncEnd] to determine when the pull loop should exit
 * - Respond to [NoteSyncNeedPush] by re-sending the local jot file
 * - Delegate file-sync frame handling to [FnsAttachmentTransfer]
 */
class FnsPullProcessor(
    private val capsuleRepository: CapsuleRepository,
    private val noteSyncCursorStore: FnsNoteSyncCursorStore,
    private val fileSyncCursorStore: FnsFileSyncCursorStore,
    private val pushProcessor: FnsPushProcessor,
) {

    /** Tracks whether pull end markers have been received for one-shot pull. */
    class PullSessionEnds {
        var noteSyncEnd: Boolean = false
        var fileSyncEnd: Boolean = false
    }

    // ---------------------------------------------------------------
    // Top-level dispatch
    // ---------------------------------------------------------------

    /**
     * Dispatches an inbound frame. Returns true when the pull loop should exit
     * (one-shot pull mode, both [NoteSyncEnd] and [FileSyncEnd] received).
     */
    suspend fun dispatchInboundFrame(
        action: String,
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        pullExit: PullSessionEnds?,
        attachmentTransfer: FnsAttachmentTransfer,
    ): Boolean {
        val dispatchResult =
            dispatchInboundFileSyncFrame(
                action = action,
                payloadJson = payloadJson,
                settings = settings,
                send = send,
                inboundLogTag = inboundLogTag,
                pullExit = pullExit,
                attachmentTransfer = attachmentTransfer,
            )
        return when (dispatchResult) {
            FileDispatchOutcome.NotHandled -> {
                dispatchInboundNoteSyncFrame(
                    action = action,
                    payloadJson = payloadJson,
                    settings = settings,
                    send = send,
                    inboundLogTag = inboundLogTag,
                    pullExit = pullExit,
                    attachmentTransfer = attachmentTransfer,
                )
            }
            FileDispatchOutcome.Continue -> false
            FileDispatchOutcome.ExitPull -> true
        }
    }

    // ---------------------------------------------------------------
    // File sync frame dispatch
    // ---------------------------------------------------------------

    private enum class FileDispatchOutcome {
        NotHandled,
        Continue,
        ExitPull,
    }

    private suspend fun dispatchInboundFileSyncFrame(
        action: String,
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        pullExit: PullSessionEnds?,
        attachmentTransfer: FnsAttachmentTransfer,
    ): FileDispatchOutcome {
        val prefix = settings.notePathPrefix
        when (action) {
            FnsFileSyncAction.FILE_UPLOAD -> {
                attachmentTransfer.onFileUpload(payloadJson, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_UPLOAD_ACK -> {
                attachmentTransfer.onFileUploadAck(payloadJson, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_UPDATE -> {
                attachmentTransfer.applyFileSyncUpdate(payloadJson, settings, send, inboundLogTag)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_DELETE -> {
                attachmentTransfer.applyFileSyncDelete(payloadJson, inboundLogTag, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_RENAME -> {
                attachmentTransfer.applyFileSyncRename(payloadJson, inboundLogTag, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_CHUNK_DOWNLOAD -> {
                attachmentTransfer.onFileSyncChunkDownload(payloadJson, inboundLogTag, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_MTIME -> {
                FnsSyncLog.v("$inboundLogTag recv $action (cursor unchanged until FileSyncEnd)")
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_END -> {
                advanceFileSyncCursorFromPayload(payloadJson, inboundLogTag, action)
                if (pullExit != null) {
                    pullExit.fileSyncEnd = true
                    if (pullExit.noteSyncEnd && pullExit.fileSyncEnd) {
                        return FileDispatchOutcome.ExitPull
                    }
                }
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC -> {
                FnsSyncLog.v("$inboundLogTag recv $action (server initial)")
                return FileDispatchOutcome.Continue
            }
            else -> return FileDispatchOutcome.NotHandled
        }
    }

    // ---------------------------------------------------------------
    // Note sync frame dispatch
    // ---------------------------------------------------------------

    private suspend fun dispatchInboundNoteSyncFrame(
        action: String,
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        pullExit: PullSessionEnds?,
        attachmentTransfer: FnsAttachmentTransfer,
    ): Boolean {
        when (action) {
            "NoteSyncModify" -> applyIncomingNoteModify(payloadJson, settings, send, inboundLogTag, attachmentTransfer)
            "NoteSyncDelete" -> applyIncomingNoteDelete(payloadJson, settings, inboundLogTag)
            "NoteSyncNeedPush" -> applyIncomingNoteNeedPush(payloadJson, settings, send, inboundLogTag)
            "NoteSyncMtime" -> advanceNoteSyncCursorFromPayload(payloadJson, inboundLogTag, action)
            "NoteSyncRename" -> applyIncomingNoteRename(payloadJson, inboundLogTag)
            "NoteSyncEnd" -> {
                advanceNoteSyncCursorFromPayload(payloadJson, inboundLogTag, action)
                if (pullExit != null) {
                    pullExit.noteSyncEnd = true
                    return pullExit.noteSyncEnd && pullExit.fileSyncEnd
                }
                return false
            }
            "Authorization", "ClientInfo" ->
                FnsSyncLog.v("$inboundLogTag recv action=$action (no-op)")
            else -> FnsSyncLog.v("$inboundLogTag recv action=$action (ignored)")
        }
        return false
    }

    // ---------------------------------------------------------------
    // Note sync apply operations
    // ---------------------------------------------------------------

    private suspend fun applyIncomingNoteModify(
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        attachmentTransfer: FnsAttachmentTransfer,
    ) {
        val data = extractInnerPayload(payloadJson)
        val path = data?.optString("path").orEmpty()
        val content = data?.optString("content").orEmpty()
        if (path.isBlank()) {
            FnsSyncLog.w("$inboundLogTag NoteSyncModify skipped path missing")
            return
        }
        val jotPath = pushProcessor.isVaultRelativeJotDayFile(path, settings.notePathPrefix, settings.multiFileFormat)
        if (!jotPath && content.isBlank()) {
            FnsSyncLog.w("$inboundLogTag NoteSyncModify skipped empty content non-jot path=$path")
            return
        }
        val mtime = data?.optLong("mtime")?.takeIf { it > 0L }
        val ctime = data?.optLong("ctime")?.takeIf { it > 0L }
        val result =
            capsuleRepository.applyRemoteNoteModify(
                path = path,
                content = content,
                mtime = mtime,
                ctime = ctime,
                notePathPrefix = settings.notePathPrefix,
                filenameFormat = settings.multiFileFormat,
            ) { pulls ->
                attachmentTransfer.enqueueJotAttachmentPulls(
                    pulls = pulls,
                    settings = settings,
                    send = send,
                    inboundLogTag = inboundLogTag,
                )
            }
        val cursorCandidates = mutableListOf<Long>()
        extractMaxPositiveTimeMillisFromJson(payloadJson)?.let { cursorCandidates.add(it) }
        mtime?.let { cursorCandidates.add(it) }
        val cursorBump = cursorCandidates.maxOrNull()
        if (cursorBump != null) {
            noteSyncCursorStore.advanceIfGreater(cursorBump)
        }
        FnsSyncLog.i("$inboundLogTag NoteSyncModify applied path=$path result=$result")
    }

    private suspend fun applyIncomingNoteRename(payloadJson: String, inboundLogTag: String) {
        val data = extractInnerPayload(payloadJson)
        val oldPath = data?.optString("oldPath").orEmpty().trim()
        val newPath =
            data?.optString("path").orEmpty().trim()
                .ifBlank { data?.optString("newPath").orEmpty().trim() }
        if (newPath.isBlank() || oldPath.isBlank()) {
            FnsSyncLog.v("$inboundLogTag NoteSyncRename skipped (missing old/new path)")
            advanceNoteSyncCursorFromPayload(payloadJson, inboundLogTag, "NoteSyncRename")
            return
        }
        val result = capsuleRepository.applyRemoteNoteRename(oldPath = oldPath, newPath = newPath)
        advanceNoteSyncCursorFromPayload(payloadJson, inboundLogTag, "NoteSyncRename")
        FnsSyncLog.i("$inboundLogTag NoteSyncRename applied old=$oldPath new=$newPath result=$result")
    }

    private suspend fun applyIncomingNoteDelete(
        payloadJson: String,
        settings: TriggerSettings,
        inboundLogTag: String,
    ) {
        val data = extractInnerPayload(payloadJson)
        val path = data?.optString("path").orEmpty()
        if (path.isBlank()) {
            FnsSyncLog.w("$inboundLogTag NoteSyncDelete skipped path missing")
            return
        }
        val remoteContent = data?.optString("content").orEmpty().takeIf { it.isNotBlank() }
        val result = capsuleRepository.applyRemoteNoteDelete(
            path = path,
            notePathPrefix = settings.notePathPrefix,
            filenameFormat = settings.multiFileFormat,
            remoteContent = remoteContent,
        )
        advanceNoteSyncCursorFromPayload(payloadJson, inboundLogTag, "NoteSyncDelete")
        FnsSyncLog.i("$inboundLogTag NoteSyncDelete applied path=$path result=$result")
    }

    private suspend fun applyIncomingNoteNeedPush(
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        val data = extractInnerPayload(payloadJson)
        val path = data?.optString("path").orEmpty()
        if (path.isBlank()) {
            FnsSyncLog.w("$inboundLogTag NoteSyncNeedPush skipped path missing")
            return
        }
        if (pushProcessor.isVaultRelativeJotDayFile(path, settings.notePathPrefix, settings.multiFileFormat)) {
            val day =
                pushProcessor.dateStrYYYYMMDDFromJotVaultPath(path, settings.notePathPrefix, settings.multiFileFormat) ?: run {
                    FnsSyncLog.w("$inboundLogTag NoteSyncNeedPush bad jot path=$path")
                    return
                }
            val wireContent = capsuleRepository.readJotDayFileCache(day)
            val mtimeMs = System.currentTimeMillis()
            val payload =
                JSONObject()
                    .put("vault", settings.fnsVault)
                    .put("ctime", mtimeMs)
                    .put("mtime", mtimeMs)
                    .put("path", path)
                    .put("pathHash", fnsPathHash(path))
                    .put("content", wireContent)
                    .put("contentHash", com.minddump.core.sync.protocol.fnsContentHash(wireContent))
                    .toString()
            val sent = send("NoteModify", payload)
            FnsSyncLog.i("$inboundLogTag NoteSyncNeedPush jot path=$path sent=$sent")
            return
        }
        FnsSyncLog.w("$inboundLogTag observability code=needpush_non_jot_ignored path=$path")
    }

    // ---------------------------------------------------------------
    // Cursor advancement
    // ---------------------------------------------------------------

    private suspend fun advanceNoteSyncCursorFromPayload(
        payloadJson: String,
        inboundLogTag: String,
        action: String,
    ) {
        val max = extractMaxPositiveTimeMillisFromJson(payloadJson)
        if (max != null) {
            noteSyncCursorStore.advanceIfGreater(max)
        }
        FnsSyncLog.v("$inboundLogTag $action cursorCandidate=$max")
    }

    private suspend fun advanceFileSyncCursorFromPayload(
        payloadJson: String,
        inboundLogTag: String,
        action: String,
    ) {
        val t = extractFileSyncCursorMillisFromPayload(payloadJson)
        if (t != null) {
            fileSyncCursorStore.advanceIfGreater(t)
        }
        FnsSyncLog.v("$inboundLogTag $action fileCursorCandidate=$t")
    }

    // ---------------------------------------------------------------
    // Payload parsing
    // ---------------------------------------------------------------

    private fun extractInnerPayload(payloadJson: String): JSONObject? {
        val root = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return null
        val nested = root.opt("data")
        return if (nested is JSONObject) nested else root
    }

    private fun extractMaxPositiveTimeMillisFromJson(payloadJson: String): Long? {
        if (payloadJson.isBlank()) return null
        return TIME_FIELD_REGEX.findAll(payloadJson)
            .mapNotNull { m ->
                val s = m.groupValues[1].ifEmpty { m.groupValues[2] }
                s.toLongOrNull()?.takeIf { it > 0L }
            }
            .maxOrNull()
    }

    private fun extractFileSyncCursorMillisFromPayload(payloadJson: String): Long? {
        if (payloadJson.isBlank()) return null
        return FILE_SYNC_CURSOR_REGEX.findAll(payloadJson)
            .mapNotNull { m ->
                val s = m.groupValues[1].ifEmpty { m.groupValues[2] }
                s.toLongOrNull()?.takeIf { it > 0L }
            }
            .maxOrNull()
    }

    companion object {
        private val FILE_SYNC_CURSOR_REGEX = Regex(
            """"(?:lastFileSyncTime|lastTime)"\s*:\s*(?:"(\d+)"|(\d+))""",
            RegexOption.IGNORE_CASE,
        )

        private val TIME_FIELD_REGEX =
            Regex(
                """"(?:mtime|lastTime|time)"\s*:\s*(?:"(\d+)"|(\d+))""",
                RegexOption.IGNORE_CASE,
            )
    }
}
