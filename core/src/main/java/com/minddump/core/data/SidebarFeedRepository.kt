package com.minddump.core.data

import com.minddump.core.data.local.CapsuleTypeValues
import com.minddump.core.data.local.InputMethodValues
import com.minddump.core.data.local.RecentFeedRow
import com.minddump.core.data.local.TodoFeedRow
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TodoProgressRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** 合成后的侧边栏待办 feed（23 号 §3.2）：feed 行 + 按胶囊聚合的进度。 */
data class SidebarTodoFeed(
    val rows: List<TodoFeedRow>,
    val progressByCapsule: Map<String, TodoProgressRow>,
)

/** 合成后的最近胶囊药丸 UI 模型（24 号 §3.3 派生表）。data class 等价性 = DIFF 去重。 */
data class RecentCapsuleUi(
    val capsuleId: String,
    val type: String,        // BLUE/RED/YELLOW/GREEN/ORANGE → SidebarPalette
    val preview: String,     // content 首行去空白，截 32 字符 + 省略号
    val voice: Boolean,      // voiceRecordingPath != null（P0-3 判定字段）
    val timeLabel: String,   // RelativeTime.relativeTime(updatedAt, now)
    val updatedAt: Long,
    val mediaCount: Int = 0, // 图片附件数（27 号 Q21 胶囊图片标，右缘 glyph）
)

/**
 * 智能侧边栏数据通道（23 号 §3.2/§4.1，α 主权）：
 * service 进程直读 Room Flow（feed + progress 合成）。**只读**——勾选写入走
 * [CapsuleRepository.setTodoDone]（25 号：正文变换 + 投影同步，不再直接写行）。
 * 纯 Kotlin 构造，无 Android 依赖，便于 JVM 单测（CapsuleRepository 同款做法）。
 */
class SidebarFeedRepository(
    private val todoItemDao: TodoItemDao,
    /** staging 角标直查（23 号 §3.3 可降级）：v24 表缺失时实现返回 null。 */
    private val stagingCountProvider: () -> Int?,
    /** 胶囊写入接缝（24 号 §3.4）：生产 = CapsuleRepository::insertNew，测试 = fake。 */
    private val insertCapsule: suspend (
        rawContent: String,
        capsuleType: String,
        inputMethod: String,
        source: String,
    ) -> Result<String> = { _, _, _, _ ->
        Result.failure(IllegalStateException("insert writer not wired"))
    },
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    fun observeFeed(): Flow<SidebarTodoFeed> =
        combine(
            todoItemDao.observeTodoFeedForSidebar(),
            todoItemDao.observeTodoProgressAll(),
        ) { rows, progress ->
            SidebarTodoFeed(
                rows = rows,
                progressByCapsule = progress.associateBy { it.capsuleId },
            )
        }

    /**
     * 最近胶囊 feed（24 号 §3.3，读路径 B）：LIMIT 5 截断在 SQL 层；
     * preview/时间片/▶/配色在内存派生。DIFF 由 data class 等价性 + StateFlow 去重承担。
     */
    fun observeRecentFeed(): Flow<List<RecentCapsuleUi>> =
        todoItemDao.observeRecentFeedForSidebar().map { rows ->
            val now = nowMs()
            rows.map { row ->
                RecentCapsuleUi(
                    capsuleId = row.capsuleId,
                    type = row.capsuleType,
                    preview = previewOf(row.content),
                    voice = row.voiceRecordingPath != null,
                    timeLabel = RelativeTime.relativeTime(row.updatedAt, now),
                    updatedAt = row.updatedAt,
                    mediaCount = row.mediaCount,
                )
            }
        }

    fun stagingCount(): Int? = stagingCountProvider()

    /**
     * 剪贴板一键落笔记（24 号 §3.4 招牌链路）：组装 [insertCapsule]（BLUE/MANUAL/sidebar_clipboard，
     * 内容原样透传——trim 与空白拒绝由 insertNew 承担，W9；inputMethod 用 MANUAL，
     * 值域核对：InputMethodValues 无 TEXT，剪贴板粘贴归手工录入）→ 成功即发布
     * [OverlayDataEvents.capsuleCreated]（W8 落库即真 + save 增量回流）。
     * 失败原样返回（W7 幂等可重试，不发布事件）。
     */
    suspend fun createQuickNote(text: String): Result<String> {
        val result = insertCapsule(
            text,
            CapsuleTypeValues.BLUE,
            InputMethodValues.MANUAL,
            SOURCE_SIDEBAR_CLIPBOARD,
        )
        result.onSuccess { capsuleId ->
            OverlayDataEvents.capsuleCreated.tryEmit(listOf(capsuleId))
        }
        return result
    }

    companion object {
        /** 预览截断宽度（24 号 §3.3 派生表）：32 字符 + 省略号。 */
        const val PREVIEW_MAX_CHARS = 32

        /** 剪贴板落笔归因 source（24 号 §3.4）。 */
        const val SOURCE_SIDEBAR_CLIPBOARD = "sidebar_clipboard"

        /** preview 派生（§3.3，纯函数单测锁定）：首行去空白，超长截 32 字符 + 「…」。 */
        fun previewOf(content: String): String {
            val firstLine = content.lineSequence().firstOrNull()?.trim() ?: ""
            if (firstLine.length <= PREVIEW_MAX_CHARS) return firstLine
            return firstLine.take(PREVIEW_MAX_CHARS) + "…"
        }
    }
}
