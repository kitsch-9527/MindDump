package com.example.minddump.feature.capsule.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TodoItemDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(items: List<TodoItemEntity>)

    @Query("SELECT * FROM capsule_todo_items WHERE capsuleId = :capsuleId ORDER BY sortOrder ASC")
    fun observeByCapsuleId(capsuleId: Long): Flow<List<TodoItemEntity>>

    @Query("SELECT * FROM capsule_todo_items WHERE capsuleId = :capsuleId ORDER BY sortOrder ASC")
    fun listByCapsuleIdSync(capsuleId: Long): List<TodoItemEntity>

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

    @Query(
        """
        UPDATE capsule_todo_items
        SET isDone = :isDone, doneAt = :doneAt, updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    fun updateDone(id: Long, isDone: Boolean, doneAt: Long?, updatedAt: Long): Int

    @Query("SELECT COUNT(*) FROM capsule_todo_items WHERE capsuleId = :capsuleId")
    fun countByCapsuleId(capsuleId: Long): Int

    @Query("SELECT COUNT(*) FROM capsule_todo_items WHERE capsuleId = :capsuleId AND isDone = 1")
    fun countDoneByCapsuleId(capsuleId: Long): Int

    @Query("DELETE FROM capsule_todo_items WHERE capsuleId = :capsuleId")
    fun deleteByCapsuleId(capsuleId: Long): Int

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
}
