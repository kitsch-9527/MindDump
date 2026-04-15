package com.example.minddump.feature.flashnote.ui

internal data class MarkdownMediaRef(
    val altText: String,
    val token: String,
    val matchRange: IntRange,
)

/**
 * Centralized NOTE-mode markdown/media bridge.
 *
 * This keeps the `minddump-media://<token>` protocol in one place so ViewModel and editor UI
 * share exactly the same parsing/removal behavior.
 */
internal object MarkdownMediaAdapter {
    private val mediaRefRegex = Regex("!\\[([^\\]]*)\\]\\(minddump-media://([^\\)]+)\\)")
    private val genericImageRegex = Regex("!\\[([^\\]]*)\\]\\(([^\\)]+)\\)")

    fun parseRefs(markdown: String): List<MarkdownMediaRef> =
        mediaRefRegex.findAll(markdown).map { match ->
            MarkdownMediaRef(
                altText = match.groupValues[1],
                token = match.groupValues[2].trim(),
                matchRange = match.range,
            )
        }.toList()

    fun appendReference(markdown: String, token: String, altText: String): String {
        val trimmed = markdown.trimEnd()
        val snippet = buildImageSnippet(token = token, altText = altText)
        return if (trimmed.isBlank()) {
            snippet
        } else {
            "$trimmed\n$snippet"
        }
    }

    fun removeReferencesByToken(markdown: String, token: String): String {
        val escapedToken = Regex.escape(token)
        val tokenRegex = Regex("!\\[[^\\]]*\\]\\(minddump-media://$escapedToken\\)\\n?")
        return markdown.replace(tokenRegex, "").trimEnd()
    }

    fun clearAllReferences(markdown: String): String {
        val allRefsRegex = Regex("!\\[[^\\]]*\\]\\(minddump-media://[^\\)]+\\)\\n?")
        return markdown.replace(allRefsRegex, "").trimEnd()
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
     * Converts persisted token references into renderable image URIs for the rich editor.
     */
    fun materializeDisplayMarkdown(
        markdown: String,
        tokenToUri: Map<String, String>,
    ): String {
        if (markdown.isBlank() || tokenToUri.isEmpty()) return markdown
        return mediaRefRegex.replace(markdown) { match ->
            val altText = match.groupValues[1]
            val token = match.groupValues[2].trim()
            val uri = tokenToUri[token]
            if (uri.isNullOrBlank()) {
                match.value
            } else {
                "![${altText}]($uri)"
            }
        }
    }

    /**
     * Converts editor-facing URI markdown back into persisted token references.
     */
    fun normalizeEditorMarkdownToTokens(
        markdown: String,
        uriToToken: Map<String, String>,
    ): String {
        if (markdown.isBlank() || uriToToken.isEmpty()) return markdown
        return genericImageRegex.replace(markdown) { match ->
            val altText = match.groupValues[1]
            val target = match.groupValues[2].trim()
            if (target.startsWith("minddump-media://")) {
                match.value
            } else {
                val token = uriToToken[target]
                if (token.isNullOrBlank()) {
                    match.value
                } else {
                    "![${altText}](minddump-media://$token)"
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

    private fun buildImageSnippet(token: String, altText: String): String {
        val normalizedAlt = altText.trim().ifBlank { "image" }.replace("]", "")
        return "![${normalizedAlt}](minddump-media://$token)"
    }
}
