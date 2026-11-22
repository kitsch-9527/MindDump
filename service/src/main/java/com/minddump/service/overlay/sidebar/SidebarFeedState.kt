package com.minddump.service.overlay.sidebar

import com.minddump.core.data.SidebarTodoFeed
import com.minddump.core.data.local.TodoFeedRow

/**
 * 待办药丸 UI 模型（23 号 §4.1）。
 *
 * @param progress 胶囊级进度「2/5」：completed to total（同胶囊所有行共享；无进度行时为 null）
 * @param voice 语音药丸 ▶ 判定（P3-4 注 2：判定字段定稿前恒 false，按文字药丸渲染）
 * @param sortOrder 胶囊内行序（SQL sortOrder）：同胶囊合并成一张胶囊时按它排。
 *   投影同步保证它恒等于该行在正文任务行里的序号（25 号 I1/M5），因此也是写入时的寻址序号 [ordinal]。
 */
data class TodoPillUi(
    val id: Long,
    val capsuleId: String,
    val text: String,
    val type: String,
    val voice: Boolean = false,
    val progress: Pair<Int, Int>? = null,
    val sortOrder: Int = 0,
) {
    /** 写入寻址用的序号 = 正文里第几条任务行（25 号 X4）。 */
    val ordinal: Int get() = sortOrder
}

/**
 * 一个待办胶囊的展示模型（Q13/Q14）：
 * - [pending] 未完成行，收起态只露第一条；展开态全部显示；
 * - [completed] 已完成行，展开态置底、划线只读。
 *
 * 两个列表都只由 feed 派生，不落库；同一胶囊的 progress 从任一行的 [TodoPillUi.progress] 取。
 */
data class TodoCapsuleUi(
    val capsuleId: String,
    val type: String,
    val pinned: Boolean,
    val pending: List<TodoPillUi>,
    val completed: List<TodoPillUi>,
) {
    val totalLines: Int get() = pending.size + completed.size

    /** 胶囊级已完成/总数；无 progress 行时为 null（无待办行不应出现在此模型）。 */
    val progress: Pair<Int, Int>?
        get() = pending.firstOrNull()?.progress ?: completed.firstOrNull()?.progress
}

/**
 * 面板待办区状态（23 号 §3.2 派生表 / §4.1；2026-11-28 Q13/Q14 改版）。
 *
 * DIFF 语义（R1 防重组抖动）：data class 结构相等即可让 StateFlow 去重，
 * 同内容重推不会产生新状态值（见 SidebarFeedStateTest）。
 */
data class SidebarFeedState(
    /** 最多 [MAX_CAPSULES] 个、至少有一条未完成行的待办胶囊（置顶胶囊组优先）。 */
    val capsules: List<TodoCapsuleUi>,
    /** 区头「已完成 N/M」的 N：全量已完成行数（不受 5 胶囊上限截断）。 */
    val completedCount: Int,
    /** 区头「已完成 N/M」的 M：全量待办行数。 */
    val totalCount: Int,
    /** 中转站角标（22 号落地前恒 null，不渲染）。 */
    val stagingBadge: Int?,
) {
    companion object {
        /**
         * 待办胶囊上限（Q13）：待办区默认最多 5 个**胶囊**；一个胶囊内多条待办仍算 1 个，
         * 在胶囊内收起/展开，不占额外上限。
         */
        const val MAX_CAPSULES = 5

        /**
         * 安全上限（Q13/D-11 延续）：选中 5 个胶囊的 pending + completed 总行数兜底，
         * 防止单个上千行胶囊拖垮浮层。预算先保 pending，再保 completed；
         * 正常数据远低于此值。
         */
        const val PILL_SAFETY_LIMIT = 200

        fun of(feed: SidebarTodoFeed, stagingBadge: Int?): SidebarFeedState {
            // 按胶囊分组并让置顶胶囊组整体靠前；组内顺序跟随 feed（updatedAt → sortOrder）。
            // 直接 groupBy 的 first-seen 顺序在 DAO 已排序时即正确；这里再做一次稳定排序，
            // 兼容测试/未来查询顺序变化。
            val selected = feed.rows
                .groupBy { it.capsuleId }
                .entries
                .sortedBy { (_, rows) -> if (rows.first().isPinned) 0 else 1 }
                .filter { (_, rows) -> rows.any { !it.isDone } }
                .take(MAX_CAPSULES)

            // 预算先保 pending。
            var remaining = PILL_SAFETY_LIMIT
            val pendingByCapsule = LinkedHashMap<String, List<TodoFeedRow>>()
            selected.forEach { (capsuleId, rows) ->
                val pending = rows
                    .filter { !it.isDone }
                    .sortedBy { it.sortOrder }
                    .take(remaining)
                pendingByCapsule[capsuleId] = pending
                remaining -= pending.size
            }
            // 剩余预算给 completed（置底展示；计数仍走 progress，不受截断影响）。
            val completedByCapsule = LinkedHashMap<String, List<TodoFeedRow>>()
            selected.forEach { (capsuleId, rows) ->
                val completed = rows
                    .filter { it.isDone }
                    .sortedBy { it.sortOrder }
                    .take(remaining)
                completedByCapsule[capsuleId] = completed
                remaining -= completed.size
            }

            val capsules = selected.mapNotNull { (capsuleId, rows) ->
                val pending = pendingByCapsule.getValue(capsuleId)
                // 安全预算耗尽时后续胶囊没有 pending，不渲染空卡。
                if (pending.isEmpty()) return@mapNotNull null
                val progress = feed.progressByCapsule[capsuleId]
                    ?.let { it.completedCount to it.totalCount }

                fun rowToPill(row: TodoFeedRow) = TodoPillUi(
                    id = row.id,
                    capsuleId = row.capsuleId,
                    text = row.content,
                    type = row.capsuleType,
                    voice = false,
                    progress = progress,
                    sortOrder = row.sortOrder,
                )

                TodoCapsuleUi(
                    capsuleId = capsuleId,
                    type = rows.first().capsuleType,
                    pinned = rows.first().isPinned,
                    pending = pending.map(::rowToPill),
                    completed = completedByCapsule.getValue(capsuleId).map(::rowToPill),
                )
            }

            return SidebarFeedState(
                capsules = capsules,
                completedCount = feed.rows.count { it.isDone },
                totalCount = feed.rows.size,
                stagingBadge = stagingBadge,
            )
        }
    }
}
