package com.example.minddump.feature.flashnote.ui

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object MarkdownNoteExportBundle {

    private val legacyRefRegex = Regex("!\\[[^\\]]*\\]\\(minddump-media://([^\\)]+)\\)")

    fun buildZipAndGetUri(
        context: Context,
        markdown: String,
        mediaItems: List<FlashMediaEditorItem>,
    ): Result<Uri> = runCatching {
        val tokenToUri = mediaItems.associateNotNull { item ->
            val token = item.tempRef?.takeIf { it.isNotBlank() } ?: item.id?.toString() ?: return@associateNotNull null
            val uri = item.uri.trim()
            if (uri.isBlank()) null else token to uri
        }
        val tokens = MarkdownMediaAdapter.orderedDistinctTokens(markdown)
        val attachments = linkedMapOf<String, File>()
        var exportedMarkdown = markdown
        for (token in tokens) {
            val uriString = tokenToUri[token] ?: continue
            val relativePath = when {
                token.startsWith("attachments/") -> token
                else -> MarkdownMediaAdapter.relativeAttachmentPathFromStoredUri(uriString)
            } ?: continue
            val file = fileFromAppAttachmentUri(context.filesDir, uriString) ?: continue
            attachments.putIfAbsent(relativePath, file)
            if (!token.startsWith("attachments/")) {
                exportedMarkdown = rewriteLegacyTokenToWikilink(exportedMarkdown, token, relativePath)
            }
        }

        val bundleDir = File(context.cacheDir, "note_exports").apply { mkdirs() }
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)
            .withZone(ZoneId.systemDefault())
            .format(Instant.now())
        val baseName = buildFileSafeBaseName(exportedMarkdown)
        val zipFile = File(bundleDir, "${baseName}_$timestamp.zip")
        if (zipFile.exists()) zipFile.delete()

        ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
            val mdName = "$baseName.md"
            zip.putNextEntry(ZipEntry(mdName))
            zip.write(exportedMarkdown.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            attachments.forEach { (relativePath, file) ->
                val entryName = relativePath.replace('\\', '/')
                zip.putNextEntry(ZipEntry(entryName))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            zipFile,
        )
    }

    private fun fileFromAppAttachmentUri(filesDir: File, uriString: String): File? {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (parsed.scheme != "file") return null
        val path = parsed.path ?: return null
        val f = File(path).canonicalFile
        val attachmentsRoot = File(filesDir, "attachments").canonicalFile
        if (!f.path.startsWith(attachmentsRoot.path + File.separator)) return null
        if (!f.isFile) return null
        return f
    }

    internal fun rewriteLegacyTokenToWikilink(
        markdown: String,
        token: String,
        relativePath: String,
    ): String {
        val escaped = Regex.escape(token)
        val regex = Regex("!\\[[^\\]]*\\]\\(minddump-media://$escaped\\)")
        return regex.replace(markdown) { "![[${relativePath}]]" }
    }

    internal fun buildFileSafeBaseName(markdown: String): String {
        val firstLine = markdown.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val raw = firstLine.removePrefix("#").trim().ifBlank { "minddump_note" }
        val cleaned = raw.replace(legacyRefRegex, "").trim()
        val safe = cleaned.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(40).trim('_')
        return safe.ifBlank { "minddump_note" }
    }
}

private inline fun <T, R> Iterable<T>.associateNotNull(transform: (T) -> Pair<String, R>?): Map<String, R> {
    val out = LinkedHashMap<String, R>()
    for (item in this) {
        val pair = transform(item) ?: continue
        out[pair.first] = pair.second
    }
    return out
}
