package com.example.minddump.feature.flashnote.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FlashNoteDao {
    @Insert
    fun insert(note: FlashNoteEntity): Long

    @Update
    fun update(note: FlashNoteEntity): Int

    @Query("SELECT * FROM flash_notes WHERE id = :id")
    fun getById(id: Long): FlashNoteEntity?

    @Query("SELECT * FROM flash_notes ORDER BY createdAt DESC")
    fun observeAllDesc(): Flow<List<FlashNoteEntity>>

    @Query("DELETE FROM flash_notes WHERE id = :id")
    fun deleteById(id: Long): Int
}
