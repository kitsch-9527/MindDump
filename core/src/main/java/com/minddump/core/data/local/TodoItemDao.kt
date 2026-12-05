package com.minddump.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoItemDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(items: List<TodoItemEntity>)

    /**
     * 智能侧边栏待办 feed 只读视图（23 号 §3.2，§12.7 实测修正）：
     * 非删除胶囊的**全部**待办行——不限 contentMode：实测用户待办主要形态是
     * NOTE 笔记内的 checklist（TODO 模式胶囊反而为 0），沿用 21 号旧查询
     * "for overlay feed checklist UI" 的语义。按胶囊 updatedAt 降序 → capsuleId → sortOrder。
     * 保留已完成行（isDone=true）：撤销窗期间需要渲染划线态。
     *
     * 2026-11-28 用户定案「最先显示置顶的待办」：置顶胶囊（c.isPinned）的行排在最前，
     * 与列表页的 `ORDER BY isPinned DESC, updatedAt DESC` 同口径。
     */
    @Query(
        """
        SELECT t.id AS id, t.capsuleId AS capsuleId, t.content AS content,
               t.isDone AS isDone, t.sortOrder AS sortOrder,
               c.capsuleType AS capsuleType, c.isPinned AS isPinned
        FROM capsule_todo_items t
        INNER JOIN flash_capsules c ON c.id = t.capsuleId AND c.deletedAt IS NULL
        ORDER BY c.isPinned DESC, c.updatedAt DESC, t.capsuleId ASC, t.sortOrder ASC
        """,
    )
    fun observeTodoFeedForSidebar(): Flow<List<TodoFeedRow>>

    @Query("SELECT * FROM capsule_todo_items WHERE capsuleId = :capsuleId ORDER BY sortOrder ASC")
    fun observeByCapsuleId(capsuleId: String): Flow<List<TodoItemEntity>>

    @Query("SELECT * FROM capsule_todo_items WHERE capsuleId = :capsuleId ORDER BY sortOrder ASC")
    fun listByCapsuleIdSync(capsuleId: String): List<TodoItemEntity>

    /**
     * All todo rows for non-deleted capsules in TODO mode (for overlay feed checklist UI).
     */
    @Query(
        """
        SELECT t.* FROM capsule_todo_items t
        INNER JOIN flash_capsules c ON c.id = t.capsuleId AND c.deletedAt IS NULL
        WHERE c.contentMode = 'TODO'
        ORDER BY t.capsuleId ASC, t.sortOrder ASC
        """,
    )
    fun observeTodoItemsForActiveTodoCapsules(): Flow<List<TodoItemEntity>>

    /**
     * 投影同步原位更新（25 号 §6.3）：保留行 id。只有 `CapsuleRepository` 的投影同步可以调用（I2）。
     */
    @Update
    fun updateRow(item: TodoItemEntity): Int

    /** 投影同步删行（25 号 §6.3）。只有 `CapsuleRepository` 的投影同步可以调用（I2）。 */
    @Query("DELETE FROM capsule_todo_items WHERE id = :id")
    fun deleteById(id: Long): Int

    @Query("SELECT COUNT(*) FROM capsule_todo_items WHERE capsuleId = :capsuleId")
    fun countByCapsuleId(capsuleId: String): Int

    @Query("SELECT COUNT(*) FROM capsule_todo_items WHERE capsuleId = :capsuleId AND isDone = 1")
    fun countDoneByCapsuleId(capsuleId: String): Int

    @Query("DELETE FROM capsule_todo_items WHERE capsuleId = :capsuleId")
    fun deleteByCapsuleId(capsuleId: String): Int

    @Query(
        """
        SELECT
            capsuleId AS capsuleId,
            COUNT(*) AS totalCount,
            SUM(CASE WHEN isDone = 1 THEN 1 ELSE 0 END) AS completedCount
        FROM capsule_todo_items
        GROUP BY capsuleId
        """,
    )
    fun observeTodoProgressAll(): Flow<List<TodoProgressRow>>

    /**
     * 智能侧边栏最近胶囊 feed 只读视图（24 号 §3.3）：
     * 非删除胶囊（deletedAt IS NULL）且**没有未完成待办行**（NOT EXISTS … isDone = 0），
     * 按 updatedAt 降序 LIMIT 5。全部勾完的胶囊可回归最近区（勾掉闭环联动收益，D2）。
     */
    @Query(
        """
        SELECT c.rowid AS id, c.id AS capsuleId, c.capsuleType AS capsuleType,
               c.content AS content, c.voiceRecordingPath AS voiceRecordingPath,
               c.updatedAt AS updatedAt,
               (SELECT COUNT(*) FROM capsule_media_items m WHERE m.capsuleId = c.id) AS mediaCount
        FROM flash_capsules c
        WHERE c.deletedAt IS NULL
          AND NOT EXISTS (
              SELECT 1 FROM capsule_todo_items ti
              WHERE ti.capsuleId = c.id AND ti.isDone = 0
          )
        ORDER BY c.updatedAt DESC
        LIMIT 5
        """,
    )
    fun observeRecentFeedForSidebar(): Flow<List<RecentFeedRow>>
}
