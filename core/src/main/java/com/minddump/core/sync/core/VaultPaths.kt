package com.minddump.core.sync.core

import com.minddump.core.sync.FnsSyncLog
import com.minddump.core.sync.protocol.fnsPathHash
import com.minddump.core.sync.protocol.sha256HexOfFile
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes

/** Pure functions for vault-relative attachment path manipulation in the FNS sync layer. */
object VaultPaths {

    internal data class FnsLocalAttachmentFileMeta(
        val vaultRelativePath: String,
        val pathHash: String,
        val contentHash: String,
        val mtime: Long,
        val ctime: Long,
        val size: Long,
    )

    /** Validates and normalizes a path to `attachments/...` vault-relative form. */
    fun normalizeRelative(path: String): String? {
        if (path.isBlank()) return null
        val s = path.replace('\\', '/').trim().trimStart('/')
        if (s.contains("..")) return null
        if (!s.startsWith("attachments/")) return null
        return s
    }

    /** Prepends [notePathPrefix] to a vault-relative path for outbound requests. */
    fun toVaultPath(relPath: String, notePathPrefix: String): String? {
        val norm = normalizeRelative(relPath) ?: return null
        val prefix = notePathPrefix.trim('/')
        return if (prefix.isNotEmpty()) "$prefix/$norm" else norm
    }

    /** Strips [notePathPrefix] from a vault path, then validates as `attachments/...`. */
    fun fromVaultPath(vaultPath: String, notePathPrefix: String): String? {
        val raw = vaultPath.replace('\\', '/').trim().trimStart('/')
        if (raw.contains("..")) return null
        val prefix = notePathPrefix.trim('/')
        if (prefix.isNotEmpty()) {
            val prefixPart = "$prefix/"
            if (!raw.startsWith(prefixPart)) return null
            return normalizeRelative(raw.substring(prefixPart.length))
        }
        return normalizeRelative(raw)
    }

    /**
     * Normalizes a Jot attachment line path (inside `![[...]]`) to vault-relative `attachments/...`,
     * without allowing traversal.
     */
    fun normalizeInboundJotPath(raw: String, notePathPrefix: String): String? {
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

    /** Resolves a vault-relative path to a [File] under [appFilesDir] with traversal safety check. */
    fun targetFile(relativePath: String, notePathPrefix: String, appFilesDir: File): File? {
        val norm = normalizeRelative(relativePath) ?: return null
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

    /** Builds [FnsLocalAttachmentFileMeta] from a file on disk. */
    internal fun attachmentMetaFromFile(file: File, vaultRelativePath: String): FnsLocalAttachmentFileMeta {
        val (ctime, mtime) = fileTimesMillis(file)
        val size = file.length()
        return FnsLocalAttachmentFileMeta(
            vaultRelativePath = vaultRelativePath,
            pathHash = fnsPathHash(vaultRelativePath),
            contentHash = sha256HexOfFile(file),
            mtime = mtime,
            ctime = ctime,
            size = size,
        )
    }

    /** Gets the last-modified and creation timestamps of a file, in milliseconds. */
    fun fileTimesMillis(file: File): Pair<Long, Long> {
        val mtime = file.lastModified().coerceAtLeast(0L)
        val ctime =
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                runCatching {
                    val attr = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
                    val c = attr.creationTime().toMillis()
                    if (c > 0L) c else mtime
                }.getOrElse { mtime }
            } else {
                mtime
            }
        return ctime to mtime
    }
}
