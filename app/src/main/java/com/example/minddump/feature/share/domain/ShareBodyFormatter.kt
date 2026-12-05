package com.example.minddump.feature.share.domain

import java.net.URI

/**
 * Pure text shaping for system share payloads (unit-testable).
 * URL detection is intentionally conservative: http(s) schemes only.
 */
internal object ShareBodyFormatter {

    private val httpUrlRegex =
        Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)

    fun findHttpUrls(text: String): List<String> =
        httpUrlRegex.findAll(text).map { it.value.trimEnd('.', ',', ';') }.toList()

    /**
     * @param imageCount if > 0 and combined text is blank, [imageOnlyPlaceholder] is used as the base body.
     */
    fun formatBody(
        subject: String?,
        text: String?,
        imageCount: Int,
        imageOnlyPlaceholder: String,
    ): String {
        val combined = combineSubjectAndText(subject, text).trim()
        if (combined.isNotBlank()) {
            return promoteStandaloneUrlToMarkdown(combined, subject)
        }
        return if (imageCount > 0) imageOnlyPlaceholder.trim() else ""
    }

    private fun combineSubjectAndText(subject: String?, text: String?): String {
        val s = subject?.trim().orEmpty()
        val t = text?.trim().orEmpty()
        return when {
            s.isNotEmpty() && t.isNotEmpty() -> "$s\n$t"
            s.isNotEmpty() -> s
            else -> t
        }
    }

    private fun promoteStandaloneUrlToMarkdown(combined: String, subject: String?): String {
        val urls = findHttpUrls(combined)
        if (urls.size != 1) return combined
        val url = urls[0]
        fun matchesUrlLine(line: String): Boolean {
            val n = line.removeSurrounding("<", ">").trim()
            return n == url || line.trim() == url
        }
        val lines = combined.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size == 2) {
            val urlLineIndex = lines.indexOfFirst { matchesUrlLine(it) }
            if (urlLineIndex >= 0) {
                val otherLine = lines[1 - urlLineIndex]
                if (findHttpUrls(otherLine).isEmpty()) {
                    return "[$otherLine]($url)"
                }
            }
        }
        val trimmed = combined.trim()
        val normalized = trimmed.removeSurrounding("<", ">").trim()
        if (normalized != url && trimmed != url) return combined
        val title =
            subject?.trim()?.takeIf { it.isNotEmpty() && it != url }
                ?: runCatching { URI(url).host?.removePrefix("www.") }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                ?: url
        return "[$title]($url)"
    }
}
