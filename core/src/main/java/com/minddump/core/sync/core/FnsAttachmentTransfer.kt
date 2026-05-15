package com.minddump.core.sync.core

import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.sync.FnsSyncLog
import com.minddump.core.sync.protocol.FnsBinaryFrameCodec
import com.minddump.core.sync.protocol.FnsFileSyncAction
import com.minddump.core.sync.protocol.fnsPathHash
import com.minddump.core.sync.protocol.sha256HexOfBytes
import com.minddump.core.sync.ws.FnsWebSocketTransport
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Manages chunked attachment upload and download for the FNS protocol.
 *
 * Owns all transfer-related mutable state (download sessions, upload handshakes, echo hash cache)
 * and provides methods called by [FnsPushProcessor] / [FnsPullProcessor] / [FnsSyncOrchestrator].
 */
class FnsAttachmentTransfer(
    private val capsuleRepository: CapsuleRepository,
    private val appFilesDir: File,
    private val wsTransport: FnsWebSocketTransport,
) {

    // ---------------------------------------------------------------
    // Internal types
    // ---------------------------------------------------------------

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

    private data class AssembledChunk(
        val path: String,
        val data: ByteArray,
        val owner: DownloadAttachmentOwner?,
        val notePathPrefix: String,
    )

    private data class FnsLocalAttachmentFileMeta(
        val vaultRelativePath: String,
        val pathHash: String,
        val contentHash: String,
        val mtime: Long,
        val ctime: Long,
        val size: Long,
    )

    // ---------------------------------------------------------------
    // Mutable state (was on FnsSyncOrchestrator)
    // ---------------------------------------------------------------

    private val echoAttachmentContentSha256ByPath = mutableMapOf<String, String>()
    private val downloadSessionsBySessionId = mutableMapOf<String, DownloadChunkSession>()
    private val pendingDownloadInfoByPath = mutableMapOf<String, DownloadAttachmentOwner>()
    private val downloadAttachmentOwnerBySessionId = mutableMapOf<String, DownloadAttachmentOwner>()
    private val uploadHandshakeByPath = mutableMapOf<String, UploadHandshake>()
    private val fileSyncSharedMutex = Mutex()

    // ---------------------------------------------------------------
    // Session lifecycle
    // ---------------------------------------------------------------

    /**
     * Drops any in-flight pull download bookkeeping from a prior session. Entries can leak when a
     * session ends before binary chunks for an outstanding [FileChunkDownload] arrive (e.g., pull
     * timeout). Without this reset, [enqueueJotAttachmentPulls] would keep skipping the
     * path on every later sync, breaking the spec 4.5 "next sync re-triggers" recovery.
     */
    suspend fun clearInflightTracking() {
        fileSyncSharedMutex.withLock {
            pendingDownloadInfoByPath.clear()
            downloadAttachmentOwnerBySessionId.clear()
            downloadSessionsBySessionId.clear()
        }
    }

    // ---------------------------------------------------------------
    // Inbound file-sync frame handlers
    // ---------------------------------------------------------------

    suspend fun onFileUpload(payloadJson: String, notePathPrefix: String) {
        val pathRaw = pathFromPayload(payloadJson) ?: return
        val norm = fromVaultAttachmentPath(pathRaw, notePathPrefix) ?: return
        val data = extractInnerPayload(payloadJson) ?: JSONObject(payloadJson)
        fileSyncSharedMutex.withLock {
            val h = uploadHandshakeByPath[norm] ?: return@withLock
            h.check.takeIf { !it.isCompleted }?.complete(UploadCheckResult.Offer(data))
        }
    }

    suspend fun onFileUploadAck(payloadJson: String, notePathPrefix: String) {
        val pathRaw = pathFromPayload(payloadJson) ?: return
        val norm = fromVaultAttachmentPath(pathRaw, notePathPrefix) ?: return
        fileSyncSharedMutex.withLock {
            val h = uploadHandshakeByPath[norm] ?: return@withLock
            h.ack?.takeIf { !it.isCompleted }?.complete(Unit)
            h.check.takeIf { !it.isCompleted }?.complete(UploadCheckResult.SkipAck)
        }
    }

    suspend fun onFileSyncChunkDownload(
        payloadJson: String,
        inboundLogTag: String,
        notePathPrefix: String,
    ) {
        val data = extractInnerPayload(payloadJson) ?: return
        val sessionId = data.optString("sessionId").orEmpty().trim()
        val pathRaw = data.optString("path").orEmpty().trim()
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

    // ---------------------------------------------------------------
    // Binary chunk handling
    // ---------------------------------------------------------------

    /**
     * Handles an inbound binary chunk. When all chunks for a session arrive, reassembles and writes
     * the attachment file and updates the capsule media row.
     */
    suspend fun handleInboundBinaryChunk(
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
            val mime = mimeTypeForPath(path)
            val (w, h) = imageSizeFromBytes(out, mime)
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

    // ---------------------------------------------------------------
    // Outbound attachment push
    // ---------------------------------------------------------------

    /**
     * Pushes attachment files for capsules that were just synced.
     * Uses the FileUploadCheck / FileUpload / FileUploadAck handshake.
     */
    suspend fun pushOutboundAttachments(
        settings: com.minddump.core.settings.TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
        syncedCapsuleIds: Set<String>,
    ) {
        val pairs = capsuleRepository.listAttachmentFilesForFnsSync(syncedCapsuleIds)
        var uploadsOk = true
        if (pairs.isEmpty()) {
            FnsSyncLog.v("$inboundLogTag phase=attachment_upload skip reason=no_files")
            pushOutboundDeletes(settings, send, inboundLogTag)
            return
        }
        FnsSyncLog.i("$inboundLogTag phase=attachment_upload files=${pairs.size}")
        for ((relPath, file) in pairs) {
            val norm = normalizeVaultRelativeAttachmentPath(relPath) ?: continue
            val vaultPath = toVaultAttachmentPath(norm, settings.notePathPrefix) ?: continue
            val meta = attachmentMetaFromFile(file, vaultPath)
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
                    val sessionId = p.optString("sessionId").orEmpty().trim()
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
        if (!uploadsOk && syncedCapsuleIds.isNotEmpty()) {
            capsuleRepository.markPendingPushAfterAttachmentUploadFailure(syncedCapsuleIds)
            FnsSyncLog.w("$inboundLogTag phase=attachment_upload rollback capsules -> PENDING_PUSH count=${syncedCapsuleIds.size}")
        }
        pushOutboundDeletes(settings, send, inboundLogTag)
    }

    /**
     * Sends FileDelete frames for pending remote deletions, then removes them from the DB.
     */
    private suspend fun pushOutboundDeletes(
        settings: com.minddump.core.settings.TriggerSettings,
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

    // ---------------------------------------------------------------
    // Inbound file-sync apply operations
    // ---------------------------------------------------------------

    suspend fun applyFileSyncUpdate(
        payloadJson: String,
        settings: com.minddump.core.settings.TriggerSettings,
        send: (action: String, payloadJson: String) -> Boolean,
        inboundLogTag: String,
    ) {
        val data = extractInnerPayload(payloadJson) ?: return
        val pathRaw = data.optString("path").orEmpty().trim()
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
        val bytes = decodeContentStringToBytes(raw)
        writeAttachmentBytes(norm, bytes, prefix)
    }

    suspend fun applyFileSyncDelete(payloadJson: String, inboundLogTag: String, notePathPrefix: String) {
        val data = extractInnerPayload(payloadJson) ?: return
        val pathRaw = data.optString("path").orEmpty().trim()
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

    suspend fun applyFileSyncRename(payloadJson: String, inboundLogTag: String, notePathPrefix: String) {
        val data = extractInnerPayload(payloadJson) ?: return
        val oldRaw = data.optString("oldPath").orEmpty().trim()
        val newRaw =
            data.optString("path").orEmpty().trim().ifBlank {
                data.optString("newPath").orEmpty().trim()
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

    // ---------------------------------------------------------------
    // Attachment pull enqueue
    // ---------------------------------------------------------------

    /**
     * For each attachment reference in an inbound NoteModify, requests a [FileChunkDownload] from
     * the server unless a prior download is already in-flight or the file is already on disk.
     */
    suspend fun enqueueJotAttachmentPulls(
        pulls: List<Pair<String, String>>,
        settings: com.minddump.core.settings.TriggerSettings,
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

            val mime = mimeTypeForPath(relPath)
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

    // ---------------------------------------------------------------
    // Internal helpers
    // ---------------------------------------------------------------

    private fun pathFromPayload(payloadJson: String): String? {
        val d = extractInnerPayload(payloadJson) ?: return null
        val p = d.optString("path").orEmpty().trim()
        return p.takeIf { it.isNotEmpty() }
    }

    private fun normalizeVaultRelativeAttachmentPath(path: String): String? {
        if (path.isBlank()) return null
        val s = path.replace('\\', '/').trim().trimStart('/')
        if (s.contains("..")) return null
        if (!s.startsWith("attachments/")) return null
        return s
    }

    /** Strips [notePathPrefix] from a server-side vault path, then validates as `attachments/...`. */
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

    /** Prepends [notePathPrefix] to a relative `attachments/...` path for outbound requests. */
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

    private fun decodeContentStringToBytes(s: String): ByteArray {
        val t = s.trim()
        return runCatching { Base64.decode(t, Base64.DEFAULT) }.getOrElse {
            s.toByteArray(StandardCharsets.UTF_8)
        }
    }

    private fun mimeTypeForPath(normalizedVaultPath: String): String {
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

    private fun imageSizeFromBytes(bytes: ByteArray, mimeType: String): Pair<Int?, Int?> {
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

    private fun attachmentMetaFromFile(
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

    private companion object {
        private const val FILE_SYNC_UPLOAD_WAIT_MS = 20_000L
    }
}
