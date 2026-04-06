package com.example.minddump.settings.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TriggerSettingsDao {
    @Query("SELECT * FROM trigger_settings WHERE id = :id LIMIT 1")
    fun observeById(id: Int): Flow<TriggerSettingsEntity?>

    @Query("SELECT * FROM trigger_settings WHERE id = :id LIMIT 1")
    fun getById(id: Int): TriggerSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(entity: TriggerSettingsEntity): Long
}
