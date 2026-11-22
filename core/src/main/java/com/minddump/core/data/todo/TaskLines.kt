package com.minddump.core.data.todo

/**
 * 正文里的一条任务行（25 号 §6.1）。正文任务行是待办的唯一真相（X1），
 * [lineIndex] 是它在正文里的行号（0 起）。
 */
data class TaskLine(
    val lineIndex: Int,
    /** 任务文本（已 trim）。空文本的任务行不计入序号，见 [TaskLines.parse]。 */
    val text: String,
    val done: Boolean,
)

class TodoIndexException(val index: Int) : IndexOutOfBoundsException("todo_index:$index")
class EmptyTodoTextException : IllegalArgumentException("empty_todo_text")
class TodoTextMismatchException : IllegalArgumentException("todo_text_mismatch")
class TodoCapsuleNotOrangeException(capsuleId: String) :
    IllegalStateException("todo_capsule_not_orange:$capsuleId")

/**
 * 任务行解析与命令集（25 号 §6.2）。
 *
 * 纯函数、无 Android 依赖。「第 k 条」= 正文按行序第 k 条**有文本**的任务行（从 0 起，含嵌套）；
 * 嵌套的子任务也占序号。改写只动目标行的标记或文本，缩进、列表符、间距原样保留。
 *
 * 与 SPA 的 `app/src/web/src/lib/taskLines.ts` 同源：两端实现同一份规则，
 * 共用 `core/src/test/resources/todo/task-lines.golden.json`（G2），改规则必须双端同一提交。
 */
object TaskLines {

    /** 与 web `todomd` 的 TASK_RE 逐字一致：列表符 `-`/`*`/`+`，标记 ` `/`x`/`X`。 */
    private val TASK_LINE = Regex("^(\\s*[-*+]\\s+)\\[( |x|X)](\\s*)(.*)$")

    private class Matched(val lineIndex: Int, val text: String, val done: Boolean, val prefix: String)

    /** 全部匹配任务行语法的行（含空文本），按行序。 */
    private fun matchAll(markdown: String): List<Matched> {
        val out = ArrayList<Matched>()
        markdown.split("\n").forEachIndexed { index, line ->
            val m = TASK_LINE.matchEntire(line) ?: return@forEachIndexed
            out += Matched(index, m.groupValues[4].trim(), !m.groupValues[2].equals(" ", ignoreCase = false), m.groupValues[1])
        }
        return out
    }

    /** 有文本的任务行，按行序；下标即序号。 */
    fun parse(markdown: String): List<TaskLine> =
        matchAll(markdown)
            .filter { it.text.isNotEmpty() }
            .map { TaskLine(it.lineIndex, it.text, it.done) }

    /** 改第 k 条任务行的完成态。已是目标态时原样返回（幂等，调用方据此跳过写入）。 */
    fun setDone(markdown: String, ordinal: Int, done: Boolean): String {
        val target = taskAt(markdown, ordinal)
        if (target.done == done) return markdown
        return editLine(markdown, target.lineIndex) { line -> rewriteMarker(line, done) }
    }

    /** 改第 k 条任务行的文本；标记与行格式不变。 */
    fun setText(markdown: String, ordinal: Int, text: String): String {
        val clean = singleLine(text)
        val target = taskAt(markdown, ordinal)
        if (target.text == clean) return markdown
        return editLine(markdown, target.lineIndex) { line ->
            val m = TASK_LINE.matchEntire(line) ?: return@editLine line
            val marker = if (target.done) m.groupValues[2] else " "
            "${m.groupValues[1]}[$marker]${m.groupValues[3].ifEmpty { " " }}$clean"
        }
    }

    /**
     * 在最后一条任务行的下一行追加一条；沿用最后一条顶层任务行的列表符与间距，
     * 正文没有任务行时用 `- ` 并空一行接在末尾。
     */
    fun add(markdown: String, text: String, done: Boolean = false): String {
        val clean = singleLine(text)
        val matches = matchAll(markdown)
        val line = "${prefixFor(matches)}[${if (done) "x" else " "}] $clean"
        if (matches.isEmpty()) {
            val base = markdown.trimEnd('\n')
            return if (base.isBlank()) line else "$base\n\n$line"
        }
        val lines = markdown.split("\n").toMutableList()
        lines.add(matches.last().lineIndex + 1, line)
        return lines.joinToString("\n")
    }

    /** 删除第 k 条任务行这一行；它的缩进子行不随删（与手动删一行一致）。 */
    fun remove(markdown: String, ordinal: Int): String {
        val target = taskAt(markdown, ordinal)
        val lines = markdown.split("\n").toMutableList()
        lines.removeAt(target.lineIndex)
        return lines.joinToString("\n")
    }

    /**
     * 在任务行序内移动：取出第 [from] 条，插到「目标位之前一条任务行」之后；
     * [to] == 0 时插在首条任务行之前。其他行的相对位置不动。
     */
    fun move(markdown: String, from: Int, to: Int): String {
        val tasks = parse(markdown)
        if (from !in tasks.indices) throw TodoIndexException(from)
        if (to !in tasks.indices) throw TodoIndexException(to)
        if (from == to) return markdown
        val lines = markdown.split("\n").toMutableList()
        val moving = lines.removeAt(tasks[from].lineIndex)
        val rest = parse(lines.joinToString("\n"))
        val insertAt = if (to == 0) rest.first().lineIndex else rest[to - 1].lineIndex + 1
        lines.add(insertAt, moving)
        return lines.joinToString("\n")
    }

    /** 把一批待办文本转成任务行正文（存量修复 M4、旧浮层待办行的落库形态）。 */
    fun toTaskLines(lines: List<Pair<String, Boolean>>): String =
        lines.joinToString("\n") { (text, done) -> "- [${if (done) "x" else " "}] ${text.trim()}" }

    private fun taskAt(markdown: String, ordinal: Int): TaskLine =
        parse(markdown).getOrNull(ordinal) ?: throw TodoIndexException(ordinal)

    private fun editLine(markdown: String, lineIndex: Int, edit: (String) -> String): String {
        val lines = markdown.split("\n").toMutableList()
        lines[lineIndex] = edit(lines[lineIndex])
        return lines.joinToString("\n")
    }

    /** 标记改写：置完成时保留原有 `X` 大小写，其余字符原样。 */
    private fun rewriteMarker(line: String, done: Boolean): String {
        val m = TASK_LINE.matchEntire(line) ?: return line
        val marker = when {
            !done -> " "
            m.groupValues[2] == "X" -> "X"
            else -> "x"
        }
        return "${m.groupValues[1]}[$marker]${m.groupValues[3]}${m.groupValues[4]}"
    }

    private fun prefixFor(matches: List<Matched>): String {
        val topLevel = matches.lastOrNull { !it.prefix.startsWith(" ") && !it.prefix.startsWith("\t") }
        return topLevel?.prefix ?: "- "
    }

    /** 任务文本必须单行且非空：换行折成空格。 */
    private fun singleLine(text: String): String {
        val clean = text.replace(Regex("[\\r\\n]+"), " ").trim()
        if (clean.isEmpty()) throw EmptyTodoTextException()
        return clean
    }
}
