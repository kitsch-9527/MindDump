package com.minddump.core.sync.core

import java.util.Locale

private val BLOCK_HEADER_REGEX = Regex("""^###\s+(\d{4}-\d{2}-\d{2})\s+(\d{2}:\d{2}:\d{2})\s*$""")
private val METADATA_LINE_REGEX = Regex("""^\s*####\s*([a-zA-Z]+)\s*:\s*(.*)\s*$""")

/** Tag-only line per Jot SPEC (word chars + CJK ideographs). */
private val TAG_LINE_REGEX =
    Regex("""^#([\w一-鿿/\-_]+)(\s+#[\w一-鿿/\-_]+)*$""")

private val ATTACHMENT_LINE_REGEX = Regex("""^(!?)\[\[([^\]]+)\]\]$""")

object JotBlockCodec {

    fun parseJotBlocks(content: String, filePath: String): List<JotBlock> {
        val starts = findBlockStartIndices(content)
        if (starts.isEmpty()) return emptyList()
        val blocks = ArrayList<JotBlock>(starts.size)
        for (i in starts.indices) {
            val from = starts[i]
            val to = if (i + 1 < starts.size) starts[i + 1] else content.length
            blocks.add(parseOneBlock(content.substring(from, to), filePath))
        }
        return blocks
    }

    fun formatJotBlock(block: JotBlock): String {
        val sb = StringBuilder(256)
        sb.append("### ").append(block.createdAt).append('\n')
        sb.append("#### id: ").append(block.id).append('\n')
        sb.append("#### updatedAt: ").append(block.updatedAt).append('\n')
        if (block.deleted) {
            sb.append("#### deleted: true").append('\n')
        }
        sb.append('\n')
        sb.append(
            composeBody(
                content = block.content,
                tags = block.tags,
                source = block.source,
                attachments = block.attachments,
                attachmentTypes = block.attachmentTypes,
                lang = "zh",
            ),
        )
        sb.append("\n\n---\n")
        return sb.toString()
    }

    fun replaceJotBlockById(
        content: String,
        targetId: String,
        newBlock: JotBlock,
        filePath: String = newBlock.filePath,
    ): String {
        val starts = findBlockStartIndices(content)
        for (i in starts.indices) {
            val from = starts[i]
            val to = if (i + 1 < starts.size) starts[i + 1] else content.length
            val slice = content.substring(from, to)
            val id = extractIdFromBlock(slice, filePath) ?: continue
            if (id == targetId) {
                return content.substring(0, from) + formatJotBlock(newBlock) + content.substring(to)
            }
        }
        return content
    }

    fun removeJotBlockById(content: String, targetId: String, filePath: String = ""): String {
        val starts = findBlockStartIndices(content)
        for (i in starts.indices) {
            val from = starts[i]
            val to = if (i + 1 < starts.size) starts[i + 1] else content.length
            val slice = content.substring(from, to)
            val id = extractIdFromBlock(slice, filePath) ?: continue
            if (id == targetId) {
                return content.substring(0, from) + content.substring(to)
            }
        }
        return content
    }

    fun normalizeTags(tags: Iterable<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val order = ArrayList<String>()
        for (raw in tags) {
            val t = raw.trim().removePrefix("#").trim()
            if (t.isEmpty()) continue
            if (seen.add(t)) {
                order.add(t)
            }
        }
        return order
    }

    @Suppress("UNUSED_PARAMETER")
    fun composeBody(
        content: String,
        tags: List<String>,
        source: String,
        attachments: List<String>,
        attachmentTypes: List<String> = emptyList(),
        lang: String,
    ): String {
        val normTags = normalizeTags(tags)
        val chunks = ArrayList<String>(4)
        val body = content.trimEnd()
        if (body.isNotEmpty()) {
            chunks.add(body)
        }
        if (normTags.isNotEmpty()) {
            chunks.add(normTags.joinToString(" ") { "#$it" })
        }
        val trimmedSource = source.trim()
        if (trimmedSource.isNotEmpty()) {
            val sourcePrefix = if (lang.equals("en", ignoreCase = true)) "Source:" else "来源:"
            chunks.add("$sourcePrefix $trimmedSource")
        }
        for ((index, path) in attachments.withIndex()) {
            val p = path.trim()
            if (p.isNotEmpty()) {
                val type = attachmentTypes.getOrNull(index)?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val isFile = type == "file"
                chunks.add(if (isFile) "[[$p]]" else "![[$p]]")
            }
        }
        return chunks.joinToString("\n\n")
    }

    private fun findBlockStartIndices(content: String): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        while (i < content.length) {
            val atLineStart = i == 0 || content[i - 1] == '\n'
            if (atLineStart && content.startsWith("### ", i)) {
                out.add(i)
            }
            val nl = content.indexOf('\n', i)
            i = if (nl < 0) content.length else nl + 1
        }
        return out
    }

    private fun parseOneBlock(blockText: String, filePath: String): JotBlock {
        val lines = blockText.lines()
        require(lines.isNotEmpty()) { "empty block" }

        val headerMatch =
            BLOCK_HEADER_REGEX.matchEntire(lines.first().trim())
                ?: error("invalid Jot block header: ${lines.first()}")
        val date = headerMatch.groupValues[1]
        val time = headerMatch.groupValues[2]
        val createdAt = "$date $time"

        var id: String? = null
        var updatedAt = createdAt
        var deleted = false
        var bodyStartIndex = 1

        for (idx in 1 until lines.size) {
            val raw = lines[idx]
            val t = raw.trim()
            if (t.isEmpty()) {
                bodyStartIndex = idx + 1
                break
            }
            val meta = METADATA_LINE_REGEX.matchEntire(raw)
            if (meta != null) {
                val key = meta.groupValues[1]
                val value = meta.groupValues[2].trim()
                when (key) {
                    "id" -> id = value.takeIf { it.isNotEmpty() }
                    "updatedAt" -> updatedAt = value
                    "deleted" -> deleted = parseDeleted(value)
                }
                bodyStartIndex = idx + 1
            } else {
                bodyStartIndex = idx
                break
            }
        }

        val bodyLines =
            if (bodyStartIndex < lines.size) lines.subList(bodyStartIndex, lines.size) else emptyList()
        val parsedBody = parseBodyLines(bodyLines)

        val finalId = id ?: stableLegacyJotId(filePath = filePath, date = date, time = time)

        return JotBlock(
            id = finalId,
            createdAt = createdAt,
            updatedAt = updatedAt,
            date = date,
            time = time,
            content = parsedBody.content,
            tags = parsedBody.tags,
            source = parsedBody.source,
            attachments = parsedBody.attachments,
            attachmentTypes = parsedBody.attachmentTypes,
            deleted = deleted,
            filePath = filePath,
        )
    }

    private fun parseDeleted(value: String): Boolean {
        val v = value.lowercase(Locale.ROOT)
        return v == "true" || v == "yes" || v == "1"
    }

    private data class ParsedBody(
        val content: String,
        val tags: List<String>,
        val source: String,
        val attachments: List<String>,
        val attachmentTypes: List<String>,
    )

    private fun parseBodyLines(lines: List<String>): ParsedBody {
        var tags: List<String> = emptyList()
        val contentLines = ArrayList<String>()
        var source = ""
        val attachments = ArrayList<String>()
        val attachmentTypes = ArrayList<String>()

        for (raw in lines) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed == "---") {
                continue
            }
            if (TAG_LINE_REGEX.matches(trimmed)) {
                tags = tagsFromTagLine(trimmed)
                continue
            }
            val src = parseSourceLine(trimmed)
            if (src != null) {
                source = src
                continue
            }
            val attach = parseAttachmentLine(trimmed)
            if (attach != null) {
                attachments.add(attach.first)
                attachmentTypes.add(attach.second)
                continue
            }
            contentLines.add(raw)
        }

        val content = contentLines.joinToString("\n").trimEnd()
        return ParsedBody(
            content = content,
            tags = tags,
            source = source,
            attachments = attachments,
            attachmentTypes = attachmentTypes,
        )
    }

    private fun tagsFromTagLine(line: String): List<String> {
        val parts =
            line.split(Regex("\\s+")).map { it.trim() }.filter { it.startsWith("#") && it.length > 1 }
        return normalizeTags(parts.map { it.removePrefix("#") })
    }

    private fun extractIdFromBlock(blockText: String, filePath: String): String? {
        val lines = blockText.lines()
        if (lines.isEmpty()) return null
        val header = BLOCK_HEADER_REGEX.matchEntire(lines.first().trim()) ?: return null
        val date = header.groupValues[1]
        val time = header.groupValues[2]
        for (idx in 1 until lines.size) {
            val t = lines[idx].trim()
            if (t.isEmpty()) continue
            val meta = METADATA_LINE_REGEX.matchEntire(lines[idx])
            if (meta == null) {
                break
            }
            if (meta.groupValues[1] == "id") {
                val value = meta.groupValues[2].trim()
                if (value.isNotEmpty()) return value
                break
            }
        }
        return stableLegacyJotId(filePath = filePath, date = date, time = time)
    }
}

private fun parseSourceLine(line: String): String? {
    if (line.startsWith("来源:")) {
        return line.substringAfter("来源:").trim()
    }
    if (line.startsWith("Source:")) {
        return line.substringAfter("Source:").trim()
    }
    return null
}

private fun parseAttachmentLine(line: String): Pair<String, String>? {
    val match = ATTACHMENT_LINE_REGEX.matchEntire(line) ?: return null
    val marker = match.groupValues[1]
    val path = match.groupValues[2].trim()
    val type = if (marker == "!") "image" else "file"
    return path to type
}

internal fun stableLegacyJotId(filePath: String, date: String, time: String): String {
    val input = "$filePath $date $time"
    var hash = 0x811c9dc5.toInt()
    for (ch in input) {
        hash = (hash xor ch.code) * 0x01000193
    }
    val unsignedHex = Integer.toUnsignedString(hash, 16)
    return "jot-legacy-$unsignedHex"
}
