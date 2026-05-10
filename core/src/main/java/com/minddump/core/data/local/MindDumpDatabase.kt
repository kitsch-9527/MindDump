package com.minddump.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FlashCapsuleEntity::class,
        TodoItemEntity::class,
        CapsuleMediaItemEntity::class,
        PendingRemoteDeletionEntity::class,
        ReminderEntity::class,
        TriggerSettingsEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class MindDumpDatabase : RoomDatabase() {
    abstract fun flashCapsuleDao(): FlashCapsuleDao
    abstract fun todoItemDao(): TodoItemDao
    abstract fun capsuleMediaItemDao(): CapsuleMediaItemDao
    abstract fun pendingRemoteDeletionDao(): PendingRemoteDeletionDao
    abstract fun reminderDao(): ReminderDao
    abstract fun triggerSettingsDao(): TriggerSettingsDao

    companion object {
        fun create(context: Context): MindDumpDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MindDumpDatabase::class.java,
                "mind_dump.db",
            ).fallbackToDestructiveMigration()
            .build()
    }
}
