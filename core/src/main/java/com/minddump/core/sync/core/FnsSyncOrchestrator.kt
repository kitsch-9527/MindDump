package com.minddump.core.sync.core

import android.graphics.BitmapFactory
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.local.ContentModeValues
import com.minddump.core.data.local.SyncStatusValues
import com.minddump.core.sync.FnsSyncLog
import com.minddump.core.sync.protocol.FnsBinaryFrameCodec
import com.minddump.core.sync.protocol.FnsFileSyncAction
import com.minddump.core.sync.protocol.fnsContentHash
import com.minddump.core.sync.protocol.fnsPathHash
import com.minddump.core.sync.protocol.sha256HexOfBytes
import com.minddump.core.sync.ws.FnsWsClientIdentity
import com.minddump.core.sync.ws.FnsWebSocketTransport
import com.minddump.core.settings.FnsSyncMode
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.UNLIMITED
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * FNS one-shot sync: push NOTE capsules that are pending (`PENDING_PUSH` / `SYNC_FAILED` / stale
 * `LOCAL_ONLY` when FNS is on). When the push queue is empty, opens a short WebSocket session,
 * sends `NoteSync` / `FileSync`, and applies inbound frames until `NoteSyncEnd` and `FileSyncEnd`
 * on pull (or timeout) so remote edits reach the local DB. TODO-mode capsules are never sent (remain local-only).
 */
class FnsSyncOrchestrator(
    private val settingsStore: TriggerSettingsStore,
    private val capsuleRepository: CapsuleRepository,
    private val wsTransport: FnsWebSocketTransport,
    private val appVersionName: String,
    private val noteSyncCursorStore: FnsNoteSyncCursorStore,
    private val fileSyncCursorStore: FnsFileSyncCursorStore,
    private val appFilesDir: File,
) {
    private val echoAttachmentContentSha256ByPath = mutableMapOf<String, String>()
    private val downloadSessionsBySessionId = mutableMapOf<String, DownloadChunkSession>()
    /** Until `FileSyncChunkDownload` arrives, maps normalized vault path → pull owner. */
    private val pendingDownloadInfoByPath = mutableMapOf<String, DownloadAttachmentOwner>()
    /** After server assigns `sessionId`, maps chunk session → capsule row to update on completion. */
    private val downloadAttachmentOwnerBySessionId = mutableMapOf<String, DownloadAttachmentOwner>()
    private val uploadHandshakeByPath = mutableMapOf<String, UploadHandshake>()
    private val fileSyncSharedMutex = Mutex()

    private data class UploadHandshake(
        val check: CompletableDeferred<UploadCheckResult>,
        var ack: CompletableDeferred<Unit>?,
    )

    private class DownloadChunkSession(
        val vaultRelativePath: String,
        totalChunks: Int,
        val notePathPrefix: String = "",
    ) {
        val chunks: Array<ByteArray?> = arrayOfNulls(totalChunks)
    }

    private data class DownloadAttachmentOwner(
        val capsuleId: String,
        val remotePath: String,
    )

    private sealed class UploadCheckResult {
        data class Offer(val payload: JSONObject) : UploadCheckResult()

        data object SkipAck : UploadCheckResult()
    }

    private sealed class InboundEvt {
        data class Text(val action: String, val payloadJson: String) : InboundEvt()

        data class Bin(val sessionId: String, val chunkIndex: Int, val data: ByteArray) : InboundEvt()
    }

    private fun registerInboundChannels(
        events: Channel<InboundEvt>,
    ): Closeable {
        val text =
            wsTransport.addIncomingFrameListener { action, payloadJson ->
                events.trySend(InboundEvt.Text(action, payloadJson))
            }
        val bin =
            wsTransport.addBinaryFrameListener { sessionId, chunkIndex, data ->
                events.trySend(InboundEvt.Bin(sessionId, chunkIndex, data))
            }
        return Closeable {
            text.close()
            bin.close()
        }
    }

    sealed class SyncNowResult {
        data object Success : SyncNowResult()

        data class Failure(val message: String) : SyncNowResult()
    }

    private val syncMutex = Mutex()

    /**
     * Drops any in-flight pull download bookkeeping from a prior session. Entries can leak when a
     * session ends before binary chunks for an outstanding `FileChunkDownload` arrive (e.g., pull
     * timeout). Without this reset, [enqueueInboundJotAttachmentPulls] would keep skipping the
     * path on every later sync, breaking the spec 4.5 "next sync re-triggers" recovery.
     */
    private suspend fun clearInflightDownloadTrackingForNewSession() {
        fileSyncSharedMutex.withLock {
            pendingDownloadInfoByPath.clear()
            downloadAttachmentOwnerBySessionId.clear()
            downloadSessionsBySessionId.clear()
        }
    }

    suspend fun syncNow(): SyncNowResult {
        val runId = FnsSyncLog.newSyncRunId()
        val waitT0 = SystemClock.elapsedRealtime()
        FnsSyncLog.i("sync[$runId] syncNow requested (awaiting mutex)")
        return syncMutex.withLock {
            val waitMs = SystemClock.elapsedRealtime() - waitT0
            FnsSyncLog.i("sync[$runId] mutex acquired waitMs=$waitMs")
            syncNowLocked(runId)
        }
    }

    /**
     * Resets both note and file sync cursors to 0, then triggers a full sync.
     * Use when the local cursor state is known-bad (e.g., cursor advanced past remote data).
     */
    suspend fun resetCursorsAndSync(): SyncNowResult {
        val runId = FnsSyncLog.newSyncRunId()
        FnsSyncLog.i("sync[$runId] resetCursorsAndSync resetting note+file cursors, acquiring mutex")
        return syncMutex.withLock {
            noteSyncCursorStore.resetLastTime()
            fileSyncCursorStore.resetLastTime()
            FnsSyncLog.i("sync[$runId] resetCursorsAndSync cursors reset, starting full sync")
            syncNowLocked(runId)
        }
    }

    private suspend fun syncNowLocked(runId: String): SyncNowResult {
        val t0 = SystemClock.elapsedRealtime()
        FnsSyncLog.i("sync[$runId] phase=settings_load")
        val settings = settingsStore.settingsFlow.first()
        if (!settings.enableFnsSync) {
            FnsSyncLog.w("sync[$runId] phase=abort code=fns_disabled elapsedMs=${SystemClock.elapsedRealtime() - t0}")
            return SyncNowResult.Failure("fns_disabled")
        }
        if (settings.fnsServerUrl.isBlank() || settings.fnsVault.isBlank() || settings.fnsToken.isBlank()) {
            FnsSyncLog.w(
                "sync[$runId] phase=abort code=fns_config_incomplete " +
                    "urlBlank=${settings.fnsServerUrl.isBlank()} " +
                    "vaultBlank=${settings.fnsVault.isBlank()} " +
                    "tokenBlank=${settings.fnsToken.isBlank()} " +
                    "elapsedMs=${SystemClock.elapsedRealtime() - t0}",
            )
            return SyncNowResult.Failure("fns_config_incomplete")
        }
        if (settings.syncMode == FnsSyncMode.REST_ONLY) {
            FnsSyncLog.w(
                "sync[$runId] phase=abort code=fns_rest_only_not_supported mode=${settings.syncMode} " +
                    "elapsedMs=${SystemClock.elapsedRealtime() - t0}",
            )
            return SyncNowResult.Failure("fns_rest_only_not_supported")
        }

        FnsSyncLog.i(
            "sync[$runId] phase=settings_ok mode=${settings.syncMode} " +
                "serverUrlLen=${settings.fnsServerUrl.length} " +
                "serverUrlPreview=${settings.fnsServerUrl.trim().take(96)} " +
                "vaultLen=${settings.fnsVault.length} " +
                "tokenLen=${settings.fnsToken.length} " +
                "notePathPrefixLen=${settings.notePathPrefix.trim().length} " +
                "notePathPrefixPreview=${settings.notePathPrefix.trim().take(120)}",
        )

        val prefixChanged = fileSyncCursorStore.setPrefix(settings.notePathPrefix)
        if (prefixChanged) {
            noteSyncCursorStore.resetLastTime()
            FnsSyncLog.i("sync[$runId] phase=prefix_changed prefix=${settings.notePathPrefix} both_cursors_reset")
        }

        FnsSyncLog.i("sync[$runId] phase=list_pending includeStaleLocalOnly=true")
        val pending = capsuleRepository.listPendingPushNoteCapsules(includeStaleLocalOnlyNotes = true)
        val byStatus = pending.groupingBy { it.syncStatus }.eachCount()
        FnsSyncLog.i(
            "sync[$runId] phase=pending_loaded total=${pending.size} byStatus=$byStatus " +
                "contentModeBreakdown=" +
                pending.groupingBy { it.contentMode }.eachCount(),
        )

        val notesToSend = pending.filter { it.contentMode == ContentModeValues.NOTE }
        val skippedNonNote = pending.size - notesToSend.size
        if (skippedNonNote > 0) {
            FnsSyncLog.i(
                "sync[$runId] phase=filter_notes skipNonNote=$skippedNonNote " +
                    "(TODO/other modes excluded from NoteModify)",
            )
        }
        FnsSyncLog.i(
            "sync[$runId] phase=queue noteCount=${notesToSend.size} ids=" +
                notesToSend.joinToString(prefix = "[", postfix = "]", separator = ",") { "${it.id}" },
        )
        notesToSend.forEach { c ->
            FnsSyncLog.i(
                "sync[$runId] queue_item id=${c.id} status=${c.syncStatus} contentMode=${c.contentMode} " +
                    "contentLen=${c.content.length} firstLine=${FnsSyncLog.firstLinePreview(c.content)} " +
                    "createdAt=${c.createdAt} updatedAt=${c.updatedAt}",
            )
        }

        if (notesToSend.isEmpty()) {
            FnsSyncLog.i("sync[$runId] phase=note_sync_pull reason=empty_queue")
            val pullResult = pullRemoteChangesAfterNoteSync(settings, runId)
            FnsSyncLog.i(
                "sync[$runId] phase=done result=$pullResult reason=empty_queue_pull " +
                    "elapsedMs=${SystemClock.elapsedRealtime() - t0}",
            )
            return pullResult
        }

        FnsSyncLog.i(
            "sync[$runId] phase=ws_session_begin notesToSend=${notesToSend.size} " +
                "elapsedMs=${SystemClock.elapsedRealtime() - t0}",
        )
        clearInflightDownloadTrackingForNewSession()
        val syncedIds = mutableSetOf<String>()
        return try {
            wsTransport.withAuthorizedSession(
                httpBaseUrl = settings.fnsServerUrl,
                vault = settings.fnsVault,
                token = settings.fnsToken,
                syncRunId = runId,
                clientIdentity = fnsClientIdentity(settings),
            ) { send ->
                coroutineScope {
                    val inboundLogTag = "sync[$runId]"
                    val inbound = Channel<InboundEvt>(UNLIMITED)
                    val reg = registerInboundChannels(inbound)
                    val processor =
                        launch {
                            while (isActive) {
                                when (val ev = inbound.receive()) {
                                    is InboundEvt.Text ->
                                        dispatchInboundFrame(
                                            action = ev.action,
                                            payloadJson = ev.payloadJson,
                                            settings = settings,
                                            send = send,
                                            inboundLogTag = inboundLogTag,
                                            pullExit = null,
                                        )
                                    is InboundEvt.Bin ->
                                        handleInboundBinaryChunk(
                                            sessionId = ev.sessionId,
                                            chunkIndex = ev.chunkIndex,
                                            data = ev.data,
                                            inboundLogTag = inboundLogTag,
                                        )
                                }
                            }
                        }
                    try {
                        val initialLastTime = noteSyncCursorStore.getLastTimeMillis()
                        sendInitialNoteSync(settings, send, inboundLogTag, initialLastTime)
                        sendInitialFileSync(settings, send, inboundLogTag)
                        val groups = notesToSend.groupBy { jotDayKeyFromCapsule(it) }.toSortedMap()
                        FnsSyncLog.i(
                            "sync[$runId] phase=push_loop start capsuleCount=${notesToSend.size} jotDayGroups=${groups.size}",
                        )
                        var allOk = true
                        var groupIndex = 0
                        for ((dayKey, groupCapsules) in groups) {
                            groupIndex++
                            val path = jotVaultRelativePathForDate(dayKey, settings.notePathPrefix, settings.multiFileFormat)
                            var merged = capsuleRepository.readJotDayFileCache(dayKey)
                            val useFixedTag = settings.useFixedTag
                            val fixedTag = settings.fixedTag
                            if (merged.isBlank() && settings.enableTagsInFrontmatter) {
                                val firstCapsule = groupCapsules.minByOrNull { it.createdAt }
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
                            for (cap in groupCapsules.sortedBy { it.updatedAt }) {
                                val entity = capsuleRepository.ensureCapsuleHasJotIdentityForPush(cap.id)
                                if (entity == null) {
                                    FnsSyncLog.w("sync[$runId] jot_push skip id=${cap.id} (missing row or not NOTE)")
                                    continue
                                }
                                val block = capsuleRepository.buildJotBlockForOutbound(entity, path, useFixedTag, fixedTag)
                                merged = mergeJotBlockIntoDayMarkdown(merged, block, path)
                            }
                            capsuleRepository.writeJotDayFileCache(dayKey, merged)
                            val pathHash = fnsPathHash(path)
                            val wireContent = merged
                            val contentHash = fnsContentHash(wireContent)
                            val mtime = groupCapsules.maxOf { it.updatedAt }
                            val ctime = groupCapsules.minOf { it.createdAt }
                            val payload =
                                JSONObject()
                                    .put("vault", settings.fnsVault)
                                    .put("ctime", ctime)
                                    .put("mtime", mtime)
                                    .put("path", path)
                                    .put("pathHash", pathHash)
                                    .put("content", wireContent)
                                    .put("contentHash", contentHash)
                                    .toString()
                            FnsSyncLog.i(
                                "sync[$runId] push group=$groupIndex/${groups.size} day=$dayKey " +
                                    "path=$path capsules=${groupCapsules.size} pathHash=$pathHash contentHash=$contentHash " +
                                    "payloadBytes=${payload.length} firstLine=${FnsSyncLog.firstLinePreview(wireContent)}",
                            )
                            val sendT0 = SystemClock.elapsedRealtime()
                            val sent = send("NoteModify", payload)
                            FnsSyncLog.i(
                                "sync[$runId] push group=$groupIndex/${groups.size} day=$dayKey " +
                                    "NoteModify sent=$sent sendElapsedMs=${SystemClock.elapsedRealtime() - sendT0}",
                            )
                            if (sent) {
                                for (cap in groupCapsules) {
                                    val updated =
                                        capsuleRepository.markNoteSyncedAfterPushIfUpdatedAt(
                                            id = cap.id,
                                            expectedUpdatedAt = cap.updatedAt,
                                        )
                                    if (updated) {
                                        syncedIds.add(cap.id)
                                        FnsSyncLog.i(
                                            "sync[$runId] capsule id=${cap.id} -> SYNCED dbRowUpdated=true path=$path",
                                        )
                                    } else {
                                        FnsSyncLog.w(
                                            "sync[$runId] capsule id=${cap.id} ws_ok db_update=false " +
                                                "(concurrent local edit?) expectedUpdatedAt=${cap.updatedAt}",
                                        )
                                    }
                                }
                            } else {
                                allOk = false
                                for (cap in groupCapsules) {
                                    capsuleRepository.updateSyncStatusIfUpdatedAt(
                                        id = cap.id,
                                        status = SyncStatusValues.SYNC_FAILED,
                                        expectedUpdatedAt = cap.updatedAt,
                                    )
                                    FnsSyncLog.e(
                                        "sync[$runId] capsule id=${cap.id} -> SYNC_FAILED reason=ws_send_false jotDay=$dayKey",
                                    )
                                }
                            }
                        }
                        val result =
                            if (allOk) {
                                SyncNowResult.Success
                            } else {
                                SyncNowResult.Failure("fns_send_failed")
                            }
                        val resultLabel =
                            when (result) {
                                is SyncNowResult.Success -> "Success"
                                is SyncNowResult.Failure -> "Failure(${result.message})"
                            }
                        FnsSyncLog.i(
                            "sync[$runId] phase=push_loop_done result=$resultLabel allOk=$allOk syncedIds=$syncedIds " +
                                "elapsedMs=${SystemClock.elapsedRealtime() - t0}",
                        )
                        if (allOk && syncedIds.isNotEmpty()) {
                            runCatching {
                                pushOutboundAttachmentsForSyncedCapsules(
                                    settings = settings,
                                    send = send,
                                    inboundLogTag = inboundLogTag,
                                    syncedCapsuleIds = syncedIds,
                                )
                            }.onFailure { e ->
                                FnsSyncLog.w(
                                    "sync[$runId] phase=attachment_upload_failed ${e.javaClass.simpleName} ${e.message}",
                                    e,
                                )
                            }
                        }
                        result
                    } finally {
                        processor.cancel()
                        reg.close()
                        inbound.close()
                    }
                }
            }
        } catch (e: Exception) {
            FnsSyncLog.e("sync[$runId] phase=exception ${e.javaClass.simpleName}: ${e.message}", e)
            for (capsule in notesToSend) {
                if (capsule.id !in syncedIds) {
                    capsuleRepository.updateSyncStatusIfUpdatedAt(
                        id = capsule.id,
                        status = SyncStatusValues.SYNC_FAILED,
                        expectedUpdatedAt = capsule.updatedAt,
                    )
                    FnsSyncLog.w("sync[$runId] capsule id=${capsule.id} marked SYNC_FAILED after exception")
                }
            }
            val code = e.message ?: "fns_connect_failed"
            FnsSyncLog.i(
                "sync[$runId] phase=done result=Failure code=$code elapsedMs=${SystemClock.elapsedRealtime() - t0}",
            )
            SyncNowResult.Failure(code)
        }
    }

    /**
     * Opens WS, sends `NoteSync` + `FileSync`, applies inbound until both `NoteSyncEnd` and `FileSyncEnd`
     * or [PULL_NOTE_SYNC_WAIT_END_TIMEOUT_MS]. Used for empty push queue (including periodic sync via [syncNow]).
     */
    private suspend fun pullRemoteChangesAfterNoteSync(
        settings: TriggerSettings,
        runId: String,
    ): SyncNowResult {
        val inboundLogTag = "sync[$runId]"
        clearInflightDownloadTrackingForNewSession()
        val inbound = Channel<InboundEvt>(UNLIMITED)
        val reg = registerInboundChannels(inbound)
        var outcome: SyncNowResult = SyncNowResult.Success
        try {
            outcome =
                wsTransport.withAuthorizedSession<SyncNowResult>(
                    httpBaseUrl = settings.fnsServerUrl,
                    vault = settings.fnsVault,
                    token = settings.fnsToken,
                    syncRunId = runId,
                    clientIdentity = fnsClientIdentity(settings),
                ) { send ->
                    val initialLastTime = noteSyncCursorStore.getLastTimeMillis()
                    sendInitialNoteSync(settings, send, inboundLogTag, initialLastTime)
                    sendInitialFileSync(settings, send, inboundLogTag)
                    val pullEnds = PullSessionEnds()
                    val pullResult: SyncNowResult =
                        try {
                            withTimeout<SyncNowResult>(PULL_NOTE_SYNC_WAIT_END_TIMEOUT_MS) {
                                while (true) {
                                    when (val ev = inbound.receive()) {
                                        is InboundEvt.Text -> {
                                            val done =
                                                dispatchInboundFrame(
                                                    action = ev.action,
                                                    payloadJson = ev.payloadJson,
                                                    settings = settings,
                                                    send = send,
                                                    inboundLogTag = inboundLogTag,
                                                    pullExit = pullEnds,
                                                )
                                            if (done) {
                                                return@withTimeout SyncNowResult.Success
                                            }
                                        }
                                        is InboundEvt.Bin ->
                                            handleInboundBinaryChunk(
                                                ev.sessionId,
                                                ev.chunkIndex,
                                                ev.data,
                                                inboundLogTag,
                                            )
                                    }
                                }
                                error("Unreachable: pull loop exits only via NoteSyncEnd+FileSyncEnd")
                            }
                        } catch (e: TimeoutCancellationException) {
                            FnsSyncLog.w(
                                "$inboundLogTag pull_note_file_sync timeout " +
                                    "noteEnd=${pullEnds.noteSyncEnd} fileEnd=${pullEnds.fileSyncEnd}",
                            )
                            SyncNowResult.Success
                        }
                    pullResult
                }
        } catch (e: Exception) {
            FnsSyncLog.e("$inboundLogTag pull_note_sync ${e.javaClass.simpleName}: ${e.message}", e)
            outcome = SyncNowResult.Failure(e.message ?: "fns_pull_failed")
        } finally {
            reg.close()
            inbound.close()
        }
        return outcome
    }

    /**
     * One-shot pull waits for both [noteSyncEnd] and [fileSyncEnd] before finishing (see [dispatchInboundFrame]).
     */
    private class PullSessionEnds {
        var noteSyncEnd: Boolean = false
        var fileSyncEnd: Boolean = false
    }

    /**
     * @param pullExit when non-null (one-shot pull), exit only after both `NoteSyncEnd` and `FileSyncEnd`.
     * Presence passes null so the session stays open.
     * @return true when the pull loop should stop (both ends received in pull mode).
     */
    private suspend fun dispatchInboundFrame(
        action: String,
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        pullExit: PullSessionEnds?,
    ): Boolean {
        when (
            val fileOutcome =
                dispatchInboundFileSyncFrame(
                    action = action,
                    payloadJson = payloadJson,
                    settings = settings,
                    send = send,
                    inboundLogTag = inboundLogTag,
                    pullExit = pullExit,
                )
        ) {
            FileDispatchOutcome.NotHandled -> Unit
            FileDispatchOutcome.Continue -> return false
            FileDispatchOutcome.ExitPull -> return true
        }
        return dispatchInboundNoteSyncFrame(
            action = action,
            payloadJson = payloadJson,
            settings = settings,
            send = send,
            inboundLogTag = inboundLogTag,
            pullExit = pullExit,
        )
    }

    private enum class FileDispatchOutcome {
        NotHandled,
        Continue,
        ExitPull,
    }

    /**
     * Handles FileSync-protocol frames. C→S-only actions are not listed so they fall through to note dispatch
     * (typically ignored there).
     */
    private suspend fun dispatchInboundFileSyncFrame(
        action: String,
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        pullExit: PullSessionEnds?,
    ): FileDispatchOutcome {
        val prefix = settings.notePathPrefix
        when (action) {
            FnsFileSyncAction.FILE_UPLOAD -> {
                onInboundFileUpload(payloadJson, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_UPLOAD_ACK -> {
                onInboundFileUploadAck(payloadJson, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_UPDATE -> {
                applyInboundFileSyncUpdate(payloadJson, settings, send, inboundLogTag)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_DELETE -> {
                applyInboundFileSyncDelete(payloadJson, inboundLogTag, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_RENAME -> {
                applyInboundFileSyncRename(payloadJson, inboundLogTag, prefix)
                return FileDispatchOutcome.Continue
            }
            FnsFileSyncAction.FILE_SYNC_CHUNK_DOWNLOAD -> {
                onInboundFileSyncChunkDownload(payloadJson, inboundLogTag, prefix)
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

    private suspend fun onInboundFileUpload(payloadJson: String, notePathPrefix: String) {
        val pathRaw = pathFromFileSyncPayload(payloadJson) ?: return
        val norm = fromVaultAttachmentPath(pathRaw, notePathPrefix) ?: return
        val data = extractInnerPayload(payloadJson) ?: JSONObject(payloadJson)
        fileSyncSharedMutex.withLock {
            val h = uploadHandshakeByPath[norm] ?: return@withLock
            h.check.takeIf { !it.isCompleted }?.complete(UploadCheckResult.Offer(data))
        }
    }

    private suspend fun onInboundFileUploadAck(payloadJson: String, notePathPrefix: String) {
        val pathRaw = pathFromFileSyncPayload(payloadJson) ?: return
        val norm = fromVaultAttachmentPath(pathRaw, notePathPrefix) ?: return
        fileSyncSharedMutex.withLock {
            val h = uploadHandshakeByPath[norm] ?: return@withLock
            h.ack?.takeIf { !it.isCompleted }?.complete(Unit)
            h.check.takeIf { !it.isCompleted }?.complete(UploadCheckResult.SkipAck)
        }
    }

    private suspend fun onInboundFileSyncChunkDownload(
        payloadJson: String,
        inboundLogTag: String,
        notePathPrefix: String,
    ) {
        val data = extractInnerPayload(payloadJson) ?: return
        val sessionId = data.optString("sessionId").trim()
        val pathRaw = data.optString("path").trim()
        val norm = fromVaultAttachmentPath(pathRaw, notePathPrefix)
        if (norm == null || sessionId.isEmpty()) {
            FnsSyncLog.w("$inboundLogTag FileSyncChunkDownload ignored bad path/session")
            return
        }
        val total = data.optInt("totalChunks", -1)
        val chunkSize = data.optInt("chunkSize", 0)
        if (total <= 0 || chunkSize <= 0) {
            FnsSyncLog.w("$inboundLogTag FileSyncChunkDownload invalid total=$total chunkSize=$chunkSize")
            return
        }
        fileSyncSharedMutex.withLock {
            downloadSessionsBySessionId[sessionId] = DownloadChunkSession(norm, total, notePathPrefix)
            val owner = pendingDownloadInfoByPath.remove(norm)
            if (owner != null) {
                downloadAttachmentOwnerBySessionId[sessionId] = owner
            }
        }
        FnsSyncLog.i("$inboundLogTag FileSyncChunkDownload session=$sessionId path=$norm totalChunks=$total")
    }

    private data class AssembledChunk(
        val path: String,
        val data: ByteArray,
        val owner: DownloadAttachmentOwner?,
        val notePathPrefix: String,
    )

    private suspend fun handleInboundBinaryChunk(
        sessionId: String,
        chunkIndex: Int,
        data: ByteArray,
        inboundLogTag: String,
    ) {
        val sid = sessionId.trim()
        val assembled =
            fileSyncSharedMutex.withLock {
                val session = downloadSessionsBySessionId[sid] ?: run {
                    FnsSyncLog.v("$inboundLogTag binary unknown session preview=${sid.take(8)} idx=$chunkIndex")
                    return@withLock null
                }
                if (chunkIndex < 0 || chunkIndex >= session.chunks.size) {
                    FnsSyncLog.w("$inboundLogTag binary bad chunkIndex=$chunkIndex")
                    return@withLock null
                }
                session.chunks[chunkIndex] = data
                if (session.chunks.any { it == null }) return@withLock null

                var totalLen = 0
                for (c in session.chunks) totalLen += c!!.size
                val out = ByteArray(totalLen)
                var off = 0
                for (c in session.chunks) {
                    val b = c!!
                    b.copyInto(destination = out, destinationOffset = off)
                    off += b.size
                }
                downloadSessionsBySessionId.remove(sid)
                val owner = downloadAttachmentOwnerBySessionId.remove(sid)
                AssembledChunk(session.vaultRelativePath, out, owner, session.notePathPrefix)
            }
        if (assembled == null) return
        val path = assembled.path
        val out = assembled.data
        val owner = assembled.owner
        val prefix = assembled.notePathPrefix
        writeAttachmentBytes(path, out, prefix)
        FnsSyncLog.i("$inboundLogTag binary download done path=$path bytes=${out.size}")
        if (owner != null) {
            val file =
                withContext(Dispatchers.IO) {
                    attachmentTargetFile(path, prefix)
                        ?: throw IllegalArgumentException("bad_attachment_path_after_write:$path")
                }
            val mime = mimeTypeForInboundAttachmentPath(path)
            val (w, h) = inboundImageSizeFromBytes(out, mime)
            capsuleRepository.updateMediaAfterDownload(
                capsuleId = owner.capsuleId,
                remotePath = owner.remotePath,
                localFile = file,
                mimeType = mime,
                width = w,
                height = h,
                sizeBytes = out.size.toLong(),
            )
        }
    }

    private suspend fun pushOutboundAttachmentsForSyncedCapsules(
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        syncedCapsuleIds: Set<String>,
    ) {
        val pairs = capsuleRepository.listAttachmentFilesForFnsSync(syncedCapsuleIds)
        var uploadsOk = true
        if (pairs.isEmpty()) {
            FnsSyncLog.v("$inboundLogTag phase=attachment_upload skip reason=no_files")
        } else {
            FnsSyncLog.i("$inboundLogTag phase=attachment_upload files=${pairs.size}")
            for ((relPath, file) in pairs) {
                val norm = normalizeVaultRelativeAttachmentPath(relPath) ?: continue
                val vaultPath = toVaultAttachmentPath(norm, settings.notePathPrefix) ?: continue
                val meta = fnsAttachmentMetaFromFile(file, vaultPath)
                val echo =
                    fileSyncSharedMutex.withLock {
                        echoAttachmentContentSha256ByPath[norm]
                    }
                if (echo == meta.contentHash) {
                    FnsSyncLog.v("$inboundLogTag attachment skip echo_hit path=$vaultPath")
                    continue
                }
                val checkPayload =
                    JSONObject()
                        .put("vault", settings.fnsVault)
                        .put("path", vaultPath)
                        .put("pathHash", meta.pathHash)
                        .put("contentHash", meta.contentHash)
                        .put("size", meta.size)
                        .put("ctime", meta.ctime)
                        .put("mtime", meta.mtime)
                        .toString()
                val check = CompletableDeferred<UploadCheckResult>()
                fileSyncSharedMutex.withLock {
                    uploadHandshakeByPath[norm] = UploadHandshake(check, null)
                }
                val sent = send(FnsFileSyncAction.FILE_UPLOAD_CHECK, checkPayload)
                if (!sent) {
                    FnsSyncLog.w("$inboundLogTag FileUploadCheck send failed path=$norm")
                    fileSyncSharedMutex.withLock { uploadHandshakeByPath.remove(norm) }
                    uploadsOk = false
                    continue
                }
                val first: UploadCheckResult? =
                    withTimeoutOrNull(FILE_SYNC_UPLOAD_WAIT_MS) {
                        check.await()
                    }
                if (first == null) {
                    FnsSyncLog.w("$inboundLogTag FileUpload wait timeout path=$norm")
                    fileSyncSharedMutex.withLock { uploadHandshakeByPath.remove(norm) }
                    uploadsOk = false
                    continue
                }
                when (first) {
                    UploadCheckResult.SkipAck -> {
                        fileSyncSharedMutex.withLock {
                            uploadHandshakeByPath.remove(norm)
                            echoAttachmentContentSha256ByPath[norm] = meta.contentHash
                        }
                        FnsSyncLog.i("$inboundLogTag FileUpload skip (ack) path=$norm")
                    }
                    is UploadCheckResult.Offer -> {
                        val p = first.payload
                        val sessionId = p.optString("sessionId").trim()
                        var chunkSize = p.optInt("chunkSize", 512 * 1024)
                        if (chunkSize <= 0) chunkSize = 512 * 1024
                        if (sessionId.isEmpty()) {
                            FnsSyncLog.w("$inboundLogTag FileUpload missing sessionId path=$norm")
                            fileSyncSharedMutex.withLock { uploadHandshakeByPath.remove(norm) }
                            uploadsOk = false
                            continue
                        }
                        val ackDef = CompletableDeferred<Unit>()
                        fileSyncSharedMutex.withLock {
                            uploadHandshakeByPath[norm]?.ack = ackDef
                        }
                        var chunkSendFailed = false
                        withContext(Dispatchers.IO) {
                            FileInputStream(file).use { ins ->
                                var idx = 0
                                val buf = ByteArray(chunkSize)
                                while (true) {
                                    val n = ins.read(buf)
                                    if (n == -1) break
                                    val chunk = if (n == buf.size) buf else buf.copyOf(n)
                                    val wire = FnsBinaryFrameCodec.buildChunk(sessionId, idx, chunk)
                                    idx++
                                    if (!wsTransport.sendBytes(wire, logPrefix = "$inboundLogTag ")) {
                                        FnsSyncLog.w(
                                            "$inboundLogTag chunk send failed idx=${idx - 1} path=$norm",
                                        )
                                        chunkSendFailed = true
                                        break
                                    }
                                }
                            }
                        }
                        val acked =
                            withTimeoutOrNull(FILE_SYNC_UPLOAD_WAIT_MS) {
                                ackDef.await()
                            }
                        fileSyncSharedMutex.withLock {
                            uploadHandshakeByPath.remove(norm)
                            if (acked != null && !chunkSendFailed) {
                                echoAttachmentContentSha256ByPath[norm] = meta.contentHash
                            }
                        }
                        when {
                            acked != null && !chunkSendFailed ->
                                FnsSyncLog.i("$inboundLogTag FileUpload ok path=$norm")
                            else -> {
                                uploadsOk = false
                                FnsSyncLog.w("$inboundLogTag FileUploadAck timeout or chunk_fail path=$norm")
                            }
                        }
                    }
                }
            }
        }
        if (!uploadsOk && syncedCapsuleIds.isNotEmpty()) {
            capsuleRepository.markPendingPushAfterAttachmentUploadFailure(syncedCapsuleIds)
            FnsSyncLog.w("$inboundLogTag phase=attachment_upload rollback capsules -> PENDING_PUSH count=${syncedCapsuleIds.size}")
        }
        pushOutboundAttachmentDeletes(settings, send, inboundLogTag)
    }

    private suspend fun pushOutboundAttachmentDeletes(
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        val pending = capsuleRepository.listPendingRemoteDeletions()
        if (pending.isEmpty()) return
        for (item in pending) {
            val pathRaw = item.remotePath.trim()
            val relPath = normalizeVaultRelativeAttachmentPath(pathRaw) ?: continue
            val vaultPath = toVaultAttachmentPath(relPath, settings.notePathPrefix) ?: continue
            val payload =
                JSONObject()
                    .put("vault", settings.fnsVault)
                    .put("path", vaultPath)
                    .put("pathHash", fnsPathHash(vaultPath))
                    .toString()
            val sent = send(FnsFileSyncAction.FILE_DELETE, payload)
            if (!sent) {
                FnsSyncLog.w("$inboundLogTag FileDelete send failed pendingId=${item.id} path=$vaultPath")
                continue
            }
            capsuleRepository.deletePendingRemoteDeletion(item.id)
            fileSyncSharedMutex.withLock {
                echoAttachmentContentSha256ByPath.remove(relPath)
            }
            FnsSyncLog.i("$inboundLogTag FileDelete sent pendingId=${item.id} path=$vaultPath")
        }
    }

    private suspend fun applyInboundFileSyncUpdate(
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        val data = extractInnerPayload(payloadJson) ?: return
        val pathRaw = data.optString("path").trim()
        val prefix = settings.notePathPrefix
        val norm = fromVaultAttachmentPath(pathRaw, prefix)
        if (norm == null) {
            FnsSyncLog.w("$inboundLogTag FileSyncUpdate ignored path=$pathRaw")
            return
        }
        val hasContent = data.has("content") && !data.isNull("content")
        if (!hasContent) {
            val vaultPath = toVaultAttachmentPath(norm, prefix) ?: return
            val req =
                JSONObject()
                    .put("vault", settings.fnsVault)
                    .put("path", vaultPath)
                    .put("pathHash", fnsPathHash(vaultPath))
                    .toString()
            val ok = send(FnsFileSyncAction.FILE_CHUNK_DOWNLOAD, req)
            FnsSyncLog.i("$inboundLogTag FileChunkDownload sent=$ok path=$vaultPath")
            return
        }
        val raw = data.get("content")
        if (raw !is String) {
            FnsSyncLog.w("$inboundLogTag FileSyncUpdate content not string path=$norm")
            return
        }
        val bytes = decodeInboundContentStringToBytes(raw)
        writeAttachmentBytes(norm, bytes, prefix)
    }

    private fun decodeInboundContentStringToBytes(s: String): ByteArray {
        val t = s.trim()
        return runCatching { Base64.decode(t, Base64.DEFAULT) }.getOrElse {
            s.toByteArray(StandardCharsets.UTF_8)
        }
    }

    private suspend fun applyInboundFileSyncDelete(payloadJson: String, inboundLogTag: String, notePathPrefix: String) {
        val data = extractInnerPayload(payloadJson) ?: return
        val pathRaw = data.optString("path").trim()
        val norm = fromVaultAttachmentPath(pathRaw, notePathPrefix)
        if (norm == null) {
            FnsSyncLog.w("$inboundLogTag FileSyncDelete ignored path=$pathRaw")
            return
        }
        withContext(Dispatchers.IO) {
            val f = attachmentTargetFile(norm, notePathPrefix) ?: return@withContext
            if (f.exists()) {
                f.delete()
            }
        }
        fileSyncSharedMutex.withLock {
            echoAttachmentContentSha256ByPath.remove(norm)
        }
        FnsSyncLog.i("$inboundLogTag FileSyncDelete path=$norm")
    }

    private suspend fun applyInboundFileSyncRename(payloadJson: String, inboundLogTag: String, notePathPrefix: String) {
        val data = extractInnerPayload(payloadJson) ?: return
        val oldRaw = data.optString("oldPath").trim()
        val newRaw =
            data.optString("path").trim().ifBlank {
                data.optString("newPath").trim()
            }
        val oldNorm = fromVaultAttachmentPath(oldRaw, notePathPrefix)
        val newNorm = fromVaultAttachmentPath(newRaw, notePathPrefix)
        if (oldNorm == null || newNorm == null) {
            FnsSyncLog.w("$inboundLogTag FileSyncRename ignored old=$oldRaw new=$newRaw")
            return
        }
        var renamedOk = false
        withContext(Dispatchers.IO) {
            val oldF = attachmentTargetFile(oldNorm, notePathPrefix) ?: return@withContext
            val newF = attachmentTargetFile(newNorm, notePathPrefix) ?: return@withContext
            newF.parentFile?.mkdirs()
            if (!oldF.renameTo(newF)) {
                FnsSyncLog.w("$inboundLogTag FileSyncRename failed os_rename old=$oldNorm new=$newNorm")
                return@withContext
            }
            renamedOk = true
            fileSyncSharedMutex.withLock {
                val h = echoAttachmentContentSha256ByPath.remove(oldNorm)
                if (h != null) {
                    echoAttachmentContentSha256ByPath[newNorm] = h
                }
            }
        }
        if (renamedOk) {
            FnsSyncLog.i("$inboundLogTag FileSyncRename $oldNorm -> $newNorm")
        }
    }

    private fun pathFromFileSyncPayload(payloadJson: String): String? {
        val d = extractInnerPayload(payloadJson) ?: return null
        val p = d.optString("path").trim()
        return p.takeIf { it.isNotEmpty() }
    }

    private fun normalizeVaultRelativeAttachmentPath(path: String): String? {
        if (path.isBlank()) return null
        val s = path.replace('\\', '/').trim().trimStart('/')
        if (s.contains("..")) return null
        if (!s.startsWith("attachments/")) return null
        return s
    }

    /** Strips [notePathPrefix] from a server-side vault path, then validates as `attachments/…`. */
    private fun fromVaultAttachmentPath(vaultPath: String, notePathPrefix: String): String? {
        val raw = vaultPath.replace('\\', '/').trim().trimStart('/')
        if (raw.contains("..")) return null
        val prefix = notePathPrefix.trim('/')
        if (prefix.isNotEmpty()) {
            val prefixPart = "$prefix/"
            if (!raw.startsWith(prefixPart)) return null
            return normalizeVaultRelativeAttachmentPath(raw.substring(prefixPart.length))
        }
        return normalizeVaultRelativeAttachmentPath(raw)
    }

    /** Prepends [notePathPrefix] to a relative `attachments/…` path for outbound requests. */
    private fun toVaultAttachmentPath(relPath: String, notePathPrefix: String): String? {
        val norm = normalizeVaultRelativeAttachmentPath(relPath) ?: return null
        val prefix = notePathPrefix.trim('/')
        return if (prefix.isNotEmpty()) "$prefix/$norm" else norm
    }

    private fun attachmentTargetFile(relativeAttachmentPath: String, notePathPrefix: String): File? {
        val norm = normalizeVaultRelativeAttachmentPath(relativeAttachmentPath) ?: return null
        val prefix = notePathPrefix.trim('/')
        val child = if (prefix.isNotEmpty()) "$prefix/$norm" else norm
        val file = File(appFilesDir, child.replace('/', File.separatorChar)).canonicalFile
        val base = appFilesDir.canonicalFile
        val attDir = if (prefix.isNotEmpty()) "$prefix/attachments" else "attachments"
        val attRoot = File(base, attDir.replace('/', File.separatorChar)).canonicalFile
        val fp = file.path
        val ap = attRoot.path
        if (fp != ap && !fp.startsWith(ap + File.separator)) {
            FnsSyncLog.w("attachment unsafe path prefix=$prefix norm=$norm resolved=$fp")
            return null
        }
        return file
    }

    private suspend fun writeAttachmentBytes(relativePath: String, bytes: ByteArray, notePathPrefix: String) {
        val prefix = notePathPrefix
        withContext(Dispatchers.IO) {
            val f =
                attachmentTargetFile(relativePath, prefix)
                    ?: throw IllegalArgumentException("bad_attachment_path:$relativePath")
            f.parentFile?.mkdirs()
            f.writeBytes(bytes)
        }
        val hash = sha256HexOfBytes(bytes)
        fileSyncSharedMutex.withLock {
            echoAttachmentContentSha256ByPath[relativePath] = hash
        }
    }

    /**
     * @param pullExit when non-null, [NoteSyncEnd] / [FileSyncEnd] cooperate to end the pull loop.
     */
    private suspend fun dispatchInboundNoteSyncFrame(
        action: String,
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        pullExit: PullSessionEnds?,
    ): Boolean {
        when (action) {
            "NoteSyncModify" -> applyIncomingNoteModify(payloadJson, settings, send, inboundLogTag)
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
            "Authorization",
            "ClientInfo",
            -> FnsSyncLog.v("$inboundLogTag recv action=$action (no-op)")
            else -> FnsSyncLog.v("$inboundLogTag recv action=$action (ignored)")
        }
        return false
    }

    private fun fnsClientIdentity(settings: TriggerSettings): FnsWsClientIdentity {
        val displayName =
            settings.fnsClientDeviceName.trim().ifBlank {
                Build.MODEL.orEmpty().trim().ifBlank { "MindDump" }
            }
        return FnsWsClientIdentity(
            displayName = displayName,
            appVersion = appVersionName.trim().ifBlank { "0" },
        )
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

    /**
     * Reads only structured file-sync cursor fields (`lastFileSyncTime`, then `lastTime`) from root or `data`.
     */
    private fun extractFileSyncCursorMillisFromPayload(payloadJson: String): Long? {
        val root = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return null
        val layers = buildList {
            root.optJSONObject("data")?.let { add(it) }
            add(root)
        }
        for (key in FILE_SYNC_CURSOR_FIELD_ORDER) {
            for (layer in layers) {
                readPositiveLongField(layer, key)?.let { return it }
            }
        }
        return null
    }

    private fun readPositiveLongField(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val raw = obj.get(key)
        val v =
            when (raw) {
                is Long -> raw
                is Int -> raw.toLong()
                is Double -> raw.toLong()
                is String -> raw.toLongOrNull() ?: return null
                else -> (raw as? java.lang.Number)?.longValue() ?: return null
            }
        return v.takeIf { it > 0L }
    }

    private suspend fun sendInitialFileSync(
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        val (payload, lastTime, fileCount) =
            withContext(Dispatchers.IO) {
                val lastTimeMs = fileSyncCursorStore.getLastTimeMillis()
                val pairs = capsuleRepository.listAllAttachmentFileMetasForInitialSync()
                val filesArr = org.json.JSONArray()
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
                        .put("context", UUID.randomUUID().toString())
                        .put("vault", settings.fnsVault)
                        .put("lastTime", lastTimeMs.coerceAtLeast(0L))
                        .put("files", filesArr)
                        .toString()
                Triple(payloadStr, lastTimeMs, included)
            }
        val sent = send(FnsFileSyncAction.FILE_SYNC, payload)
        FnsSyncLog.i(
            "$inboundLogTag FileSync initial_request sent=$sent lastTime=$lastTime files=$fileCount " +
                "payloadBytes=${payload.length}",
        )
    }

    private fun sendInitialNoteSync(
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        lastTimeMillis: Long,
    ) {
        val payload =
            JSONObject()
                .put("context", UUID.randomUUID().toString())
                .put("vault", settings.fnsVault)
                .put("lastTime", lastTimeMillis.coerceAtLeast(0L))
                .put("notes", org.json.JSONArray())
                .toString()
        val sent = send("NoteSync", payload)
        FnsSyncLog.i(
            "$inboundLogTag NoteSync initial_request sent=$sent lastTime=$lastTimeMillis " +
                "payloadBytes=${payload.length}",
        )
    }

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

    private suspend fun applyIncomingNoteModify(
        payloadJson: String,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        val data = extractInnerPayload(payloadJson)
        val path = data?.optString("path").orEmpty()
        val content = data?.optString("content").orEmpty()
        if (path.isBlank()) {
            FnsSyncLog.w("$inboundLogTag NoteSyncModify skipped path missing")
            return
        }
        val jotPath = isVaultRelativeJotDayFile(path, settings.notePathPrefix, settings.multiFileFormat)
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
                enqueueInboundJotAttachmentPulls(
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

    private suspend fun applyIncomingNoteDelete(payloadJson: String, settings: TriggerSettings, inboundLogTag: String) {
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
        if (isVaultRelativeJotDayFile(path, settings.notePathPrefix, settings.multiFileFormat)) {
            val day =
                dateStrYYYYMMDDFromJotVaultPath(path, settings.notePathPrefix, settings.multiFileFormat) ?: run {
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
                    .put("contentHash", fnsContentHash(wireContent))
                    .toString()
            val sent = send("NoteModify", payload)
            FnsSyncLog.i("$inboundLogTag NoteSyncNeedPush jot path=$path sent=$sent")
            return
        }
        FnsSyncLog.w(
            "$inboundLogTag observability code=needpush_non_jot_ignored path=$path",
        )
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

    private suspend fun enqueueInboundJotAttachmentPulls(
        pulls: List<Pair<String, String>>,
        settings: TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        for ((capsuleId, rawAttach) in pulls) {
            val candidate = normalizeInboundJotAttachmentVaultPath(rawAttach, settings.notePathPrefix) ?: continue
            val relPath = normalizeVaultRelativeAttachmentPath(candidate) ?: continue
            val alreadyPending =
                fileSyncSharedMutex.withLock {
                    pendingDownloadInfoByPath.containsKey(relPath)
                }
            if (alreadyPending) continue

            val existing = capsuleRepository.getMediaByRemotePath(capsuleId, relPath)
            val localFile = capsuleRepository.localAttachmentFileForRemotePath(relPath)
            val localOk = localFile != null && localFile.isFile
            if (existing != null && localOk) continue

            val mime = mimeTypeForInboundAttachmentPath(relPath)
            if (existing == null) {
                capsuleRepository.insertPlaceholderMedia(capsuleId, relPath, mime)
            }

            val vaultPath = toVaultAttachmentPath(relPath, settings.notePathPrefix) ?: continue
            val req =
                JSONObject()
                    .put("vault", settings.fnsVault)
                    .put("path", vaultPath)
                    .put("pathHash", fnsPathHash(vaultPath))
                    .toString()
            val ok = send(FnsFileSyncAction.FILE_CHUNK_DOWNLOAD, req)
            if (ok) {
                fileSyncSharedMutex.withLock {
                    pendingDownloadInfoByPath[relPath] = DownloadAttachmentOwner(capsuleId, relPath)
                }
                FnsSyncLog.i("$inboundLogTag FileChunkDownload requested path=$vaultPath capsule=$capsuleId")
            } else {
                FnsSyncLog.w("$inboundLogTag FileChunkDownload send failed path=$vaultPath capsule=$capsuleId")
            }
        }
    }

    private fun mimeTypeForInboundAttachmentPath(normalizedVaultPath: String): String {
        val ext = normalizedVaultPath.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            else -> "application/octet-stream"
        }
    }

    private fun inboundImageSizeFromBytes(bytes: ByteArray, mimeType: String): Pair<Int?, Int?> {
        if (!mimeType.startsWith("image/", ignoreCase = true)) return null to null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null to null
        }.getOrElse { null to null }
    }

    private fun extractInnerPayload(payloadJson: String): JSONObject? {
        val root = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return null
        val nested = root.opt("data")
        return if (nested is JSONObject) nested else root
    }

    /**
     * Normalizes a Jot attachment line path (inside `![[...]]`) to vault-relative `attachments/...`
     * for FileSync, without allowing traversal.
     */
    private fun normalizeInboundJotAttachmentVaultPath(raw: String, notePathPrefix: String): String? {
        var s = raw.trim().replace('\\', '/')
        if (s.isEmpty() || s.contains("..")) return null
        s = s.trimStart('/')
        val prefix = notePathPrefix.trim('/')
        if (prefix.isNotEmpty()) {
            val prefixPart = "$prefix/"
            if (s.startsWith(prefixPart)) {
                s = s.substring(prefixPart.length)
            }
        }
        val path =
            if (s.startsWith("attachments/", ignoreCase = true)) {
                val tail = s.substring("attachments/".length).trimStart('/')
                if (tail.isEmpty()) return null
                "attachments/$tail"
            } else {
                if (s.isEmpty()) return null
                "attachments/$s"
            }
        return path.takeIf { !it.contains("..") }
    }

    /**
     * Best-effort extraction of positive millisecond timestamps from FNS JSON text by scanning for
     * `"mtime"`, `"lastTime"`, and `"time"` numeric fields (quoted or unquoted scalars).
     */
    private fun extractMaxPositiveTimeMillisFromJson(payloadJson: String): Long? {
        if (payloadJson.isBlank()) return null
        return TIME_FIELD_REGEX.findAll(payloadJson)
            .mapNotNull { m ->
                val s = m.groupValues[1].ifEmpty { m.groupValues[2] }
                s.toLongOrNull()?.takeIf { it > 0L }
            }
            .maxOrNull()
    }

    /** Day key `YYYYMMDD` from local calendar date of [com.minddump.core.domain.FlashCapsule.createdAt]. */
    private fun jotDayKeyFromCapsule(
        capsule: com.minddump.core.domain.FlashCapsule,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(capsule.createdAt).atZone(zoneId).format(jotDayKeyFormatter)

    private fun isVaultRelativeJotDayFile(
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

    private fun dateStrYYYYMMDDFromJotVaultPath(
        path: String,
        notePathPrefix: String = "Jots/",
        filenameFormat: String = DEFAULT_JOT_FILENAME_FORMAT,
    ): String? {
        val p = path.trim().replace('\\', '/')
        return buildJotDayFileRegex(notePathPrefix, filenameFormat).matchEntire(p)?.groupValues?.get(1)
    }

    private fun jotVaultRelativePathForDate(
        dateStrYYYYMMDD: String,
        notePathPrefix: String = "Jots/",
        filenameFormat: String = DEFAULT_JOT_FILENAME_FORMAT,
    ): String {
        val prefix = notePathPrefix.trim().replace('\\', '/').trim('/')
        val format = if (filenameFormat.isBlank()) DEFAULT_JOT_FILENAME_FORMAT else filenameFormat
        return "$prefix/" + format.replace("{date}", dateStrYYYYMMDD)
    }

    private fun buildJotDayFileRegex(notePathPrefix: String, filenameFormat: String): Regex {
        val prefix = notePathPrefix.trim().replace('\\', '/').trim('/')
        val format = if (filenameFormat.isBlank()) DEFAULT_JOT_FILENAME_FORMAT else filenameFormat
        val escapedPrefix = Regex.escape(prefix)
        val escapedFormat = Regex.escape(format).replace(Regex.escape("{date}"), "(\\d{8})")
        return Regex("^$escapedPrefix/$escapedFormat$", RegexOption.IGNORE_CASE)
    }

    private fun fnsAttachmentMetaFromFile(
        file: File,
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

    private fun fileTimesMillis(file: File): Pair<Long, Long> {
        val mtime = file.lastModified().coerceAtLeast(0L)
        val ctime =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val attr = java.nio.file.Files.readAttributes(file.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java)
                    val c = attr.creationTime().toMillis()
                    if (c > 0L) c else mtime
                }.getOrElse { mtime }
            } else {
                mtime
            }
        return ctime to mtime
    }

    private data class FnsLocalAttachmentFileMeta(
        val vaultRelativePath: String,
        val pathHash: String,
        val contentHash: String,
        val mtime: Long,
        val ctime: Long,
        val size: Long,
    )

    private companion object {
        private const val PULL_NOTE_SYNC_WAIT_END_TIMEOUT_MS = 45_000L
        private const val FILE_SYNC_UPLOAD_WAIT_MS = 20_000L
        private const val DEFAULT_JOT_FILENAME_FORMAT = "mindump-{date}.md"

        private val FILE_SYNC_CURSOR_FIELD_ORDER =
            arrayOf("lastFileSyncTime", "lastTime")

        private val jotDayKeyFormatter: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE

        private val TIME_FIELD_REGEX =
            Regex(
                """"(?:mtime|lastTime|time)"\s*:\s*(?:"(\d+)"|(\d+))""",
                RegexOption.IGNORE_CASE,
            )

        /** Jot type tags that map to content mode types. */
        private val JOT_TYPE_TAGS =
            setOf("闪念/重要", "闪念/待办", "闪念/灵感", "闪念/聊天", "闪念/笔记")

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
    }
}
