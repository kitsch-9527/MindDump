package com.minddump.core.data.todo

import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.TodoItemEntity

/**
 * 投影同步计划（25 号 §6.3）。按序号对位：已有的行原位更新并保留 id，
 * 目标多出的插入，现存多出的删除；两边一致时不出现在计划里。
 */
data class ProjectionPlan(
    val updates: List<TodoItemEntity>,
    val inserts: List<TodoItemEntity>,
    val deleteIds: List<Long>,
) {
    val isEmpty: Boolean get() = updates.isEmpty() && inserts.isEmpty() && deleteIds.isEmpty()
}

/**
 * 待办行 = 正文任务行的确定性投影（25 号 X2）。本对象只算计划，落库由
 * `CapsuleRepository` 在与正文写入同一事务内执行——除它之外任何代码不得写 `capsule_todo_items`（I2）。
 */
object TodoProjection {

    /**
     * 投影谓词（X9）：只有 ORANGE 胶囊有待办；其他类型的正文任务行只是普通 Markdown 清单。
     */
    fun target(capsuleType: String, content: String): List<TaskLine> =
        if (capsuleType == CapsuleTypeValues.ORANGE) TaskLines.parse(content) else emptyList()

    /**
     * @param existing 该胶囊现存的行（任意顺序）
     * @param target   [target] 的产物
     * @param now      本次写入时刻
     */
    fun plan(capsuleId: String, existing: List<TodoItemEntity>, target: List<TaskLine>, now: Long): ProjectionPlan {
        val ordered = existing.sortedWith(compareBy({ it.sortOrder }, { it.id }))
        val updates = ArrayList<TodoItemEntity>()
        val inserts = ArrayList<TodoItemEntity>()
        val deleteIds = ArrayList<Long>()
        for (k in 0 until maxOf(ordered.size, target.size)) {
            val row = ordered.getOrNull(k)
            val line = target.getOrNull(k)
            when {
                row != null && line != null -> {
                    // 只在内容或序号真的变了时才写：无变化的行每次保存都动一下会白触发所有观察者
                    val justDone = line.done && !row.isDone
                    val changed = justDone || line.done != row.isDone ||
                        row.content != line.text || row.sortOrder != k
                    if (changed) {
                        updates += row.copy(
                            content = line.text,
                            sortOrder = k,
                            isDone = line.done,
                            // G4：doneAt = 最近一次「未完成 → 完成」的时刻；取消勾选清空
                            doneAt = when {
                                justDone -> now
                                line.done -> row.doneAt
                                else -> null
                            },
                            updatedAt = now,
                        )
                    }
                }
                row != null -> deleteIds += row.id
                line != null -> inserts += TodoItemEntity(
                    capsuleId = capsuleId,
                    content = line.text,
                    sortOrder = k,
                    isDone = line.done,
                    doneAt = null,
                    createdAt = now,
                    updatedAt = now,
                )
            }
        }
        return ProjectionPlan(updates, inserts, deleteIds)
    }
}
