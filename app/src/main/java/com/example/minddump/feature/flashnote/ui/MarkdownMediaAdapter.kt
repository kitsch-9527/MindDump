package com.example.minddump.feature.flashnote.ui

internal data class MarkdownMediaRef(
    val altText: String,
    val token: String,
    val matchRange: IntRange,
)

/**
 * NOTE-mode markdown bridge: Obsidian-style image wikilinks `![[attachments/...]]`
 * plus legacy `![alt](minddump-media://<idOrTemp>)` for existing stored content.
 */
internal object MarkdownMediaAdapter {

    private val wikilinkImageRegex = Regex("!\\[\\[(attachments/[^\\]]+)\\]\\]")
    private val legacyMediaRefRegex = Regex("!\\[([^\\]]*)\\]\\(minddump-media://([^\\)]+)\\)")
    private val genericImageRegex = Regex("!\\[([^\\]]*)\\]\\(([^\\)]+)\\)")

    /**
     * If [uriString] is a `file:` URI under app files whose path includes `/attachments/`,
     * returns the relative key `attachments/...`; otherwise null.
     */
    fun relativeAttachmentPathFromStoredUri(uriString: String): String? {
        val u = uriString.trim()
        if (u.isEmpty()) return null
        if (!u.startsWith("file:")) return null
        val idx = u.indexOf("/attachments/")
        if (idx < 0) return null
        return u.substring(idx + 1)
    }

    fun parseRefs(markdown: String): List<MarkdownMediaRef> {
        val w = wikilinkImageRegex.findAll(markdown).map { match ->
            val path = match.groupValues[1].trim()
            MarkdownMediaRef(
                altText = "",
                token = path,
                matchRange = match.range,
            )
        }
        val l = legacyMediaRefRegex.findAll(markdown).map { match ->
            MarkdownMediaRef(
                altText = match.groupValues[1],
                token = match.groupValues[2].trim(),
                matchRange = match.range,
            )
        }
        return (w + l).sortedBy { it.matchRange.first }.toList()
    }

    fun appendReference(markdown: String, token: String, altText: String): String {
        val trimmed = markdown.trimEnd()
        val snippet = buildPersistedImageSnippet(token = token, altText = altText)
        return if (trimmed.isBlank()) {
            snippet
        } else {
            "$trimmed\n$snippet"
        }
    }

    fun removeReferencesByToken(markdown: String, token: String): String {
        val escaped = Regex.escape(token)
        val w = Regex("!\\[\\[$escaped\\]\\]\\n?")
        var out = w.replace(markdown, "")
        val leg = Regex("!\\[[^\\]]*\\]\\(minddump-media://$escaped\\)\\n?")
        out = leg.replace(out, "")
        return out.trimEnd()
    }

    fun clearAllReferences(markdown: String): String {
        var out = Regex("${wikilinkImageRegex.pattern}\\n?").replace(markdown, "")
        out = Regex("${legacyMediaRefRegex.pattern}\\n?").replace(out, "")
        return out.trimEnd()
    }

    fun orderedDistinctTokens(markdown: String): List<String> {
        val seen = linkedSetOf<String>()
        parseRefs(markdown).forEach { ref ->
            if (ref.token.isNotBlank()) {
                seen += ref.token
            }
        }
        return seen.toList()
    }

    fun tokenNearestCursor(markdown: String, cursor: Int): String? {
        val refs = parseRefs(markdown)
        if (refs.isEmpty()) return null
        val safeCursor = cursor.coerceIn(0, markdown.length)
        refs.firstOrNull { safeCursor in it.matchRange }?.let { return it.token }
        refs.lastOrNull { it.matchRange.first <= safeCursor }?.let { return it.token }
        return refs.first().token
    }

    /**
     * Converts persisted references to `![](uri)` for the rich editor.
     */
    fun materializeDisplayMarkdown(
        markdown: String,
        tokenToUri: Map<String, String>,
    ): String {
        if (markdown.isBlank() || tokenToUri.isEmpty()) return markdown
        var out = wikilinkImageRegex.replace(markdown) { match ->
            val path = match.groupValues[1].trim()
            val uri = tokenToUri[path]
            if (uri.isNullOrBlank()) {
                match.value
            } else {
                "![image]($uri)"
            }
        }
        out = legacyMediaRefRegex.replace(out) { match ->
            val altText = match.groupValues[1]
            val t = match.groupValues[2].trim()
            val uri = tokenToUri[t]
            if (uri.isNullOrBlank()) {
                match.value
            } else {
                val normalizedAlt = altText.trim().ifBlank { "image" }
                "![$normalizedAlt]($uri)"
            }
        }
        return out
    }

    /**
     * Converts `![](<uri>)` from the editor back into persisted token / wikilink form.
     */
    fun normalizeEditorMarkdownToTokens(
        markdown: String,
        uriToToken: Map<String, String>,
    ): String {
        if (markdown.isBlank() || uriToToken.isEmpty()) return markdown
        return genericImageRegex.replace(markdown) { match ->
            val altText = match.groupValues[1]
            val target = unwrapMarkdownDestination(match.groupValues[2])
            if (target.startsWith("minddump-media://")) {
                match.value
            } else {
                val token = uriToToken[target]
                if (token.isNullOrBlank()) {
                    match.value
                } else {
                    persistedFormForToken(token, altText)
                }
            }
        }
    }

    fun rebuildReferencesInOrder(markdown: String, orderedTokens: List<String>): String {
        if (orderedTokens.isEmpty()) return clearAllReferences(markdown)
        val refs = parseRefs(markdown)
        val tokenToAlt = buildMap {
            refs.forEach { ref ->
                if (ref.token.isNotBlank() && ref.token !in this) {
                    put(ref.token, ref.altText)
                }
            }
        }
        val textOnly = clearAllReferences(markdown)
        return orderedTokens.fold(textOnly) { acc, token ->
            appendReference(
                markdown = acc,
                token = token,
                altText = tokenToAlt[token].orEmpty(),
            )
        }
    }

    private fun isAttachmentPathToken(token: String): Boolean =
        token.startsWith("attachments/")

    private fun unwrapMarkdownDestination(raw: String): String {
        val target = raw.trim()
        return if (target.length >= 2 && target.first() == '<' && target.last() == '>') {
            target.substring(1, target.lastIndex).trim()
        } else {
            target
        }
    }

    private fun buildPersistedImageSnippet(token: String, altText: String): String {
        if (isAttachmentPathToken(token)) {
            return "![[$token]]"
        }
        val normalizedAlt = altText.trim().ifBlank { "image" }.replace("]", "")
        return "![$normalizedAlt](minddump-media://$token)"
    }

    private fun persistedFormForToken(token: String, altText: String): String {
        if (isAttachmentPathToken(token)) {
            return "![[$token]]"
        }
        val normalizedAlt = altText.trim().ifBlank { "image" }.replace("]", "")
        return "![$normalizedAlt](minddump-media://$token)"
    }
}
