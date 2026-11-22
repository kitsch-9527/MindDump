package com.minddump.core.data.todo

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 任务行解析与命令集（25 号 §6.2）× 黄金用例集。
 * 用例文件与 web 的 `taskLines.test.ts` 共用：两端规则同源（G2）。
 */
class TaskLinesTest {

    private val golden: JSONObject by lazy {
        val stream = javaClass.getResourceAsStream("/todo/task-lines.golden.json")
            ?: error("task-lines.golden.json not on test classpath")
        JSONObject(stream.readBytes().decodeToString())
    }

    private fun cases(key: String): List<JSONObject> {
        val arr = golden.getJSONArray(key)
        return (0 until arr.length()).map(arr::getJSONObject)
    }

    @Test
    fun parse_matchesGoldenCases() {
        for (case in cases("parse")) {
            val actual = TaskLines.parse(case.getString("markdown")).map { line ->
                JSONArray().put(line.lineIndex).put(line.text).put(line.done)
            }
            val expected = case.getJSONArray("expect").let { arr ->
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    JSONArray().put(o.getInt("line")).put(o.getString("text")).put(o.getBoolean("done"))
                }
            }
            assertEquals("parse · ${case.getString("name")}", expected.toString(), actual.toString())
        }
    }

    @Test
    fun commands_matchGoldenCases() {
        for (case in cases("commands")) {
            val markdown = case.getString("markdown")
            val args = case.getJSONArray("args").let { arr -> (0 until arr.length()).map(arr::get) }
            val name = "${case.getString("cmd")} · ${case.getString("name")}"
            val outcome = runCatching {
                when (case.getString("cmd")) {
                    "setDone" -> TaskLines.setDone(markdown, args[0] as Int, args[1] as Boolean)
                    "setText" -> TaskLines.setText(markdown, args[0] as Int, args[1] as String)
                    "add" -> TaskLines.add(markdown, args[0] as String, args[1] as Boolean)
                    "remove" -> TaskLines.remove(markdown, args[0] as Int)
                    "move" -> TaskLines.move(markdown, args[0] as Int, args[1] as Int)
                    else -> error("unknown cmd in golden: ${case.getString("cmd")}")
                }
            }
            if (case.has("error")) {
                val message = outcome.exceptionOrNull()?.message
                assertEquals("$name (error)", case.getString("error"), message)
            } else {
                assertTrue("$name should not throw, got $outcome", outcome.isSuccess)
                assertEquals(name, case.getString("expect"), outcome.getOrThrow())
            }
        }
    }

    @Test
    fun errorTypes_carryStableCodes() {
        assertTrue(runCatching { TaskLines.setDone("- [ ] a", 7, true) }.exceptionOrNull() is TodoIndexException)
        assertTrue(runCatching { TaskLines.setText("- [ ] a", 0, " ") }.exceptionOrNull() is EmptyTodoTextException)
        assertTrue(runCatching { TaskLines.remove("", 0) }.exceptionOrNull() is TodoIndexException)
    }

    @Test
    fun blankTaskLines_doNotOccupyOrdinals() {
        // 刚敲出来的「- [ ]」还没文本：不算待办，也不占序号
        val md = "- [ ]\n- [x]   \n- [ ] 有字\n- [x] 第二条"
        val parsed = TaskLines.parse(md)
        assertEquals(listOf(2, 3), parsed.map { it.lineIndex })
        assertEquals("- [ ]\n- [x]   \n- [x] 有字\n- [x] 第二条", TaskLines.setDone(md, 0, true))
    }

    @Test
    fun toTaskLines_rendersMarkersFromDoneState() {
        assertEquals("- [ ] a\n- [x] b", TaskLines.toTaskLines(listOf("a" to false, " b " to true)))
        assertFalse(TaskLines.toTaskLines(emptyList()).contains("["))
    }
}
