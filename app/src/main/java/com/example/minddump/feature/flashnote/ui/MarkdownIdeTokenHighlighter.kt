package com.example.minddump.feature.flashnote.ui

import android.text.Editable
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.EditText
import androidx.annotation.ColorInt
import java.util.concurrent.Executor
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser

/**
 * IDE-like token color layer for markdown source editing.
 *
 * Markwon keeps structural rich-text spans in place; this class adds a dedicated syntax-token
 * foreground layer (headings, markers, links, code, quote/list markers).
 */
class MarkdownIdeTokenHighlighter(
    @param:ColorInt private val headingColor: Int,
    @param:ColorInt private val markerColor: Int,
    @param:ColorInt private val emphasisColor: Int,
    @param:ColorInt private val quoteColor: Int,
    @param:ColorInt private val linkColor: Int,
    @param:ColorInt private val codeColor: Int,
) {

    private val parser = MarkdownParser(GFMFlavourDescriptor())

    fun scheduleHighlight(
        editText: EditText,
        editable: Editable,
        executor: Executor,
    ) {
        val source = editable.toString()
        executor.execute {
            val tokens = collectTokens(source)
            editText.post {
                val target = editText.text ?: return@post
                if (target.toString() != source) return@post
                applyTokens(target, tokens)
            }
        }
    }

    private fun collectTokens(source: String): List<TokenSpanSpec> {
        if (source.isEmpty()) return emptyList()
        val root = parser.buildMarkdownTreeFromString(source)
        val out = ArrayList<TokenSpanSpec>(64)
        walk(root, out)
        return out.sortedBy { it.priority }
    }

    private fun walk(node: ASTNode, out: MutableList<TokenSpanSpec>) {
        val start = node.startOffset
        val end = node.endOffset
        if (start < end) {
            val typeName = node.type.toString()
            val style = styleFor(typeName)
            if (style != null) {
                out += TokenSpanSpec(
                    start = start,
                    end = end,
                    color = style.color,
                    priority = style.priority,
                )
            }
        }
        node.children.forEach { child -> walk(child, out) }
    }

    private fun applyTokens(
        editable: Editable,
        tokens: List<TokenSpanSpec>,
    ) {
        editable.getSpans(0, editable.length, IdeTokenColorSpan::class.java)
            .forEach(editable::removeSpan)
        for (token in tokens) {
            val start = token.start.coerceIn(0, editable.length)
            val end = token.end.coerceIn(0, editable.length)
            if (start >= end) continue
            editable.setSpan(
                IdeTokenColorSpan(token.color),
                start,
                end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }

    private fun styleFor(typeName: String): TokenStyle? {
        val upper = typeName.uppercase()
        return when {
            upper.contains("CODE") || upper.contains("BACKTICK") ->
                TokenStyle(color = codeColor, priority = 10)
            upper.contains("ATX") ||
                upper.contains("SETEXT") ||
                upper.contains("HEADING") ||
                upper.contains("HEADER") ->
                TokenStyle(color = headingColor, priority = 20)
            upper.contains("STRONG") || upper.contains("EMPH") || upper.contains("ITALIC") ->
                TokenStyle(color = emphasisColor, priority = 30)
            upper.contains("LINK") || upper.contains("IMAGE") ->
                TokenStyle(color = linkColor, priority = 40)
            upper.contains("BLOCK_QUOTE") || upper.contains("QUOTE") ->
                TokenStyle(color = quoteColor, priority = 50)
            upper.contains("LIST") ||
                upper.contains("MARKER") ||
                upper.contains("ASTERISK") ||
                upper.contains("TILDE") ||
                upper.contains("BRACKET") ||
                upper.contains("PAREN") ->
                TokenStyle(color = markerColor, priority = 60)
            else -> null
        }
    }

    private class IdeTokenColorSpan(
        @ColorInt color: Int,
    ) : ForegroundColorSpan(color)

    private data class TokenSpanSpec(
        val start: Int,
        val end: Int,
        @param:ColorInt val color: Int,
        val priority: Int,
    )

    private data class TokenStyle(
        @param:ColorInt val color: Int,
        val priority: Int,
    )
}
