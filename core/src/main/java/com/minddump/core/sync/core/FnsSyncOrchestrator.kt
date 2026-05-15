package com.minddump.core.sync.core

import android.os.SystemClock
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.settings.FnsSyncMode
import com.minddump.core.settings.TriggerSettings
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.sync.FnsSyncLog
import com.minddump.core.sync.ws.FnsWebSocketTransport
import java.io.File
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.UNLIMITED
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * FNS one-shot sync: push NOTE capsules that are pending (`PENDING_PUSH` / `SYNC_FAILED` / stale
 * `LOCAL_ONLY` when FNS is on). When the push queue is empty, opens a short WebSocket session,
 * sends `NoteSync` / `FileSync`, and applies inbound frames until `NoteSyncEnd` and `FileSyncEnd`
 * on pull (or timeout) so remote edits reach the local DB. TODO-mode capsules are never sent (remain local-only).
 *
 * Delegates to four sub-modules for focused responsibilities:
 * - [FnsConnectionManager] – inbound event channel registration
 * - [FnsPushProcessor] – outbound note push queue
 * - [FnsPullProcessor] – inbound frame dispatch
 * - [FnsAttachmentTransfer] – chunked upload/download of attachment files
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

    // Sub-modules
    private val connectionManager = FnsConnectionManager(wsTransport)
    private val attachmentTransfer =
        FnsAttachmentTransfer(capsuleRepository, appFilesDir, wsTransport)
    private val pushProcessor =
        FnsPushProcessor(capsuleRepository, noteSyncCursorStore, fileSyncCursorStore, appFilesDir, appVersionName)
    private val pullProcessor =
        FnsPullProcessor(capsuleRepository, noteSyncCursorStore, fileSyncCursorStore, pushProcessor)

    private val syncMutex = Mutex()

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

    // ---------------------------------------------------------------
    // Core sync logic
    // ---------------------------------------------------------------

    private suspend fun syncNowLocked(runId: String): SyncNowResult {
        val t0 = SystemClock.elapsedRealtime()
        FnsSyncLog.i("sync[$runId] phase=settings_load")
        val settings = settingsStore.settingsFlow.first()
        val guardResult = checkGuardClauses(settings, runId, t0)
        if (guardResult != null) return guardResult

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

        val inboundLogTag = "sync[$runId]"
        val notesToSend = pushProcessor.loadPendingForPush(settings, inboundLogTag)
        val elapsedMs = SystemClock.elapsedRealtime() - t0
        if (notesToSend.isEmpty()) {
            FnsSyncLog.i("sync[$runId] phase=note_sync_pull reason=empty_queue elapsedMs=$elapsedMs")
            return pullRemoteChangesAfterNoteSync(settings, runId)
        }

        FnsSyncLog.i(
            "sync[$runId] phase=ws_session_begin notesToSend=${notesToSend.size} elapsedMs=$elapsedMs",
        )
        attachmentTransfer.clearInflightTracking()
        val syncedIds = mutableSetOf<String>()
        return try {
            wsTransport.withAuthorizedSession(
                httpBaseUrl = settings.fnsServerUrl,
                vault = settings.fnsVault,
                token = settings.fnsToken,
                syncRunId = runId,
                clientIdentity = pushProcessor.fnsClientIdentity(settings),
            ) { send ->
                coroutineScope {
                    val inbound = Channel<FnsConnectionManager.InboundEvt>(UNLIMITED)
                    val reg = connectionManager.registerInboundChannels(inbound)
                    val processor =
                        launch {
                            while (isActive) {
                                when (val ev = inbound.receive()) {
                                    is FnsConnectionManager.InboundEvt.Text ->
                                        pullProcessor.dispatchInboundFrame(
                                            action = ev.action,
                                            payloadJson = ev.payloadJson,
                                            settings = settings,
                                            send = send,
                                            inboundLogTag = inboundLogTag,
                                            pullExit = null,
                                            attachmentTransfer = attachmentTransfer,
                                        )
                                    is FnsConnectionManager.InboundEvt.Bin ->
                                        attachmentTransfer.handleInboundBinaryChunk(
                                            sessionId = ev.sessionId,
                                            chunkIndex = ev.chunkIndex,
                                            data = ev.data,
                                            inboundLogTag = inboundLogTag,
                                        )
                                }
                            }
                        }
                    try {
                        pushProcessor.sendInitialNoteSync(settings, send, inboundLogTag)
                        pushProcessor.sendInitialFileSync(settings, send, inboundLogTag)
                        val pushResult =
                            pushProcessor.pushAllGroups(
                                settings = settings,
                                notesToSend = notesToSend,
                                send = send,
                                inboundLogTag = inboundLogTag,
                                runId = runId,
                                syncedIds = syncedIds,
                            )
                        val resultLabel =
                            when (pushResult) {
                                is SyncNowResult.Success -> "Success"
                                is SyncNowResult.Failure -> "Failure(${pushResult.message})"
                            }
                        FnsSyncLog.i(
                            "sync[$runId] phase=push_loop_done result=$resultLabel allOk=${pushResult is SyncNowResult.Success} " +
                                "syncedIds=$syncedIds elapsedMs=${SystemClock.elapsedRealtime() - t0}",
                        )
                        if (pushResult is SyncNowResult.Success && syncedIds.isNotEmpty()) {
                            runCatching {
                                attachmentTransfer.pushOutboundAttachments(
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
                        pushResult
                    } finally {
                        processor.cancel()
                        reg.close()
                        inbound.close()
                    }
                }
            }
        } catch (e: Exception) {
            FnsSyncLog.e("sync[$runId] phase=exception ${e.javaClass.simpleName}: ${e.message}", e)
            pushProcessor.markFailedOnException(notesToSend, syncedIds, inboundLogTag, runId)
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
        attachmentTransfer.clearInflightTracking()
        val inbound = Channel<FnsConnectionManager.InboundEvt>(UNLIMITED)
        val reg = connectionManager.registerInboundChannels(inbound)
        var outcome: SyncNowResult = SyncNowResult.Success
        try {
            outcome =
                wsTransport.withAuthorizedSession<SyncNowResult>(
                    httpBaseUrl = settings.fnsServerUrl,
                    vault = settings.fnsVault,
                    token = settings.fnsToken,
                    syncRunId = runId,
                    clientIdentity = pushProcessor.fnsClientIdentity(settings),
                ) { send ->
                    pushProcessor.sendInitialNoteSync(settings, send, inboundLogTag)
                    pushProcessor.sendInitialFileSync(settings, send, inboundLogTag)
                    val pullEnds = FnsPullProcessor.PullSessionEnds()
                    val pullResult: SyncNowResult =
                        try {
                            withTimeout<SyncNowResult>(PULL_NOTE_SYNC_WAIT_END_TIMEOUT_MS) {
                                while (true) {
                                    when (val ev = inbound.receive()) {
                                        is FnsConnectionManager.InboundEvt.Text -> {
                                            val done =
                                                pullProcessor.dispatchInboundFrame(
                                                    action = ev.action,
                                                    payloadJson = ev.payloadJson,
                                                    settings = settings,
                                                    send = send,
                                                    inboundLogTag = inboundLogTag,
                                                    pullExit = pullEnds,
                                                    attachmentTransfer = attachmentTransfer,
                                                )
                                            if (done) {
                                                return@withTimeout SyncNowResult.Success
                                            }
                                        }
                                        is FnsConnectionManager.InboundEvt.Bin ->
                                            attachmentTransfer.handleInboundBinaryChunk(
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

    // ---------------------------------------------------------------
    // Guard clauses
    // ---------------------------------------------------------------

    private suspend fun checkGuardClauses(
        settings: TriggerSettings,
        runId: String,
        t0: Long,
    ): SyncNowResult? {
        if (!settings.enableFnsSync) {
            FnsSyncLog.w(
                "sync[$runId] phase=abort code=fns_disabled elapsedMs=${SystemClock.elapsedRealtime() - t0}",
            )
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
        return null
    }

    private companion object {
        private const val PULL_NOTE_SYNC_WAIT_END_TIMEOUT_MS = 45_000L
    }
}
