package com.minddump.service.overlay.sidebar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap

/**
 * 待办区本地 UI 状态（23 号 §3.2/§3.4 W1–W5 勾掉闭环 + Q7 展开态 + Q13/Q14 胶囊收起）。
 *
 * 从 TodoSection 组合体里抽出，纯逻辑（Compose 快照状态，无 Android 依赖），便于 JVM 单测：
 * - [localPills] 是 pending 行的本地镜像（W4）：撤销窗内的行不因 Flow 回流（done 行移出 pending）而消失；
 * - [capsuleMeta] 保留每个胶囊最后一次 feed 快照（completed/progress），胶囊全完成被 feed 移出
 *   5 组后，撤销窗内仍能渲染完成行与计数；
 * - 顺序跟随 feed（置顶胶囊的待办优先），整胶囊勾完的留在原位直到离场；
 * - 勾掉 / 撤销 / 展开都走这里，组合体只负责定时器与渲染。
 *
 * @param initial 首帧直接可渲染的待办胶囊（服务常驻 feed，开门即有数据，不必等 LaunchedEffect 回填）。
 */
class TodoSectionState(
    initial: List<TodoCapsuleUi> = emptyList(),
) {
    val localPills: SnapshotStateList<TodoPillUi> = mutableStateListOf<TodoPillUi>().apply {
        addAll(initial.flatMap { it.pending })
    }
    val doneIds: SnapshotStateMap<Long, Unit> = mutableStateMapOf()
    val leavingIds: SnapshotStateMap<Long, Unit> = mutableStateMapOf()

    /** 胶囊级元数据（completed/progress/type），撤销窗内保留最后一次快照。 */
    private val capsuleMeta: SnapshotStateMap<String, TodoCapsuleUi> =
        mutableStateMapOf<String, TodoCapsuleUi>().apply {
            initial.forEach { put(it.capsuleId, it) }
        }

    var expandedCapsuleId: String? by mutableStateOf(null)
        private set

    /** OPEN.UNDO 撤销条（§5.1）：显示最后勾掉的行，离场即消失。 */
    var snackPill: TodoPillUi? by mutableStateOf(null)
        private set

    fun isDone(id: Long): Boolean = id in doneIds

    fun isLeaving(id: Long): Boolean = id in leavingIds

    /**
     * 原位展开卡是否展开（Q7）。勾掉行不再自动收起（Q14：行 ○ 只勾选，不触发展开/收起）。
     */
    fun isExpanded(capsuleId: String): Boolean = expandedCapsuleId == capsuleId

    /** 按胶囊分组的本地 pending 行（含撤销窗内勾掉/离场的行；保持 [localPills] 顺序）。 */
    fun groups(): Map<String, List<TodoPillUi>> = localPills.groupBy { it.capsuleId }

    /** 该胶囊最后一次 feed 快照（type/progress/completed）；本地 pending 仍有行时保证存在。 */
    fun capsuleFor(capsuleId: String): TodoCapsuleUi? = capsuleMeta[capsuleId]

    /** 该胶囊的胶囊级已完成/总数（来自 feed 的 TodoProgressRow）。 */
    fun progressFor(capsuleId: String): Pair<Int, Int>? = capsuleMeta[capsuleId]?.progress

    /**
     * 展开态置底展示的已完成行。本地 pending 里仍有同 id（撤销窗内刚勾掉、feed 已转 completed）
     * 时过滤掉，避免同一行在 pending 与 completed 各出现一次。
     */
    fun completedFor(capsuleId: String): List<TodoPillUi> {
        val localIds = localPills
            .asSequence()
            .filter { it.capsuleId == capsuleId }
            .map { it.id }
            .toSet()
        return capsuleMeta[capsuleId]?.completed.orEmpty().filter { it.id !in localIds }
    }

    /**
     * 点一行的 ○：未勾 → 勾掉（返回 true，调用方落库 done=true）；撤销窗内再点 → 撤销
     * （返回 false，落库 done=false，W2 幂等）。**不改变展开/收起**（Q14）。
     */
    fun toggleLine(pill: TodoPillUi): Boolean {
        if (isDone(pill.id)) {
            undo(pill)
            return false
        }
        // 落库即真（W1）：调用方先写库，UI 立即进 done 态。
        doneIds[pill.id] = Unit
        snackPill = pill
        return true
    }

    /** 撤销（撤销条或再点 ○）：回写 false，复位视觉。 */
    fun undo(pill: TodoPillUi) {
        doneIds.remove(pill.id)
        leavingIds.remove(pill.id)
        if (snackPill?.id == pill.id) snackPill = null
    }

    /**
     * 写入失败时回退乐观态（25 号 S22）。仓库按「胶囊 + 序号 + 点击时的文本」寻址，目标行被别处改动、
     * 胶囊被删等情况会拒绝写入——界面不能停在库里并不存在的状态，回到 feed 的实际状态。
     *
     * @param applied [toggleLine] 当时给出的目标态：true = 刚才把它勾掉（回退为未勾）；false = 刚才撤销（回退为已勾）。
     */
    fun writeFailed(pill: TodoPillUi, applied: Boolean) {
        if (applied) {
            undo(pill)
        } else {
            doneIds[pill.id] = Unit
            snackPill = pill
        }
    }

    /** 撤销窗到期（§10.1）：该行开始离场淡出。到期前已撤销的行不再离场。 */
    fun markLeaving(id: Long) {
        if (isDone(id)) leavingIds[id] = Unit
    }

    /** 离场淡出完成：行彻底移除。 */
    fun lineLeft(id: Long) {
        leavingIds.remove(id)
        doneIds.remove(id)
        localPills.removeAll { it.id == id }
        if (snackPill?.id == id) snackPill = null
    }

    /** 点胶囊标题行：展开 / 收起该胶囊全部待办（Q14）。 */
    fun toggleExpand(capsuleId: String) {
        expandedCapsuleId = if (expandedCapsuleId == capsuleId) null else capsuleId
    }

    /**
     * 与 feed 对齐：移除 feed 不再有的 pending 行（撤销窗内的除外），刷新 / 追加新行，并让顺序跟随 feed
     * （置顶胶囊的待办优先——屏上已有的行不能停在最早的插入顺序）。
     *
     * completed 行不进入 [localPills]（只读、不可勾），只更新 [capsuleMeta]；胶囊被 feed 移出 5 组时，
     * 只要本地 pending 仍有它的行（撤销窗），就保留最后一次 completed/progress 快照。
     *
     * 排序键 = 该行在 feed 里的下标；feed 暂缺的行（已勾掉）锚到同胶囊首个 feed 行。
     * 整个胶囊都已勾完、feed 里一行不剩的，钉在它原来后一个「仍在 feed 的胶囊」前面——
     * 撤销窗内不跳位。稳定排序保证同键行维持原有相对顺序。
     */
    fun reconcile(incoming: List<TodoCapsuleUi>) {
        val incomingPills = incoming.flatMap { it.pending }
        val incomingIds = incomingPills.map { it.id }.toSet()
        localPills.removeAll {
            it.id !in incomingIds && it.id !in doneIds
        }
        incomingPills.forEach { pill ->
            val index = localPills.indexOfFirst { it.id == pill.id }
            if (index >= 0) localPills[index] = pill else localPills.add(pill)
        }

        val order = incomingPills.withIndex().associate { (index, pill) -> pill.id to index }
        val firstIndexByCapsule = incomingPills
            .groupBy { it.capsuleId }
            .mapValues { (_, lines) -> lines.minOf { order.getValue(it.id) } }
        val anchorOf = HashMap<String, Int>()
        val previousCapsules = localPills.map { it.capsuleId }.distinct()
        previousCapsules.forEachIndexed { index, capsule ->
            if (capsule !in firstIndexByCapsule) {
                anchorOf[capsule] = previousCapsules
                    .subList(index + 1, previousCapsules.size)
                    .firstOrNull { it in firstIndexByCapsule }
                    ?.let { firstIndexByCapsule.getValue(it) }
                    ?: incomingPills.size
            }
        }
        localPills.sortWith(
            compareBy { pill ->
                order[pill.id]
                    ?: firstIndexByCapsule[pill.capsuleId]
                    ?: anchorOf.getValue(pill.capsuleId)
            },
        )

        incoming.forEach { capsule -> capsuleMeta[capsule.capsuleId] = capsule }
        // 只保留屏幕上还有 pending 行的胶囊（撤销窗内的胶囊继续保留最后一次快照）。
        capsuleMeta.keys.retainAll(localPills.map { it.capsuleId }.toSet())
    }
}
