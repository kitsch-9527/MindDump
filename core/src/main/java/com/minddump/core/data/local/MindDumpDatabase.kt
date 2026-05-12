package com.minddump.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FlashCapsuleEntity::class,
        TodoItemEntity::class,
        CapsuleMediaItemEntity::class,
        PendingRemoteDeletionEntity::class,
        ReminderEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class MindDumpDatabase : RoomDatabase() {
    abstract fun flashCapsuleDao(): FlashCapsuleDao
    abstract fun todoItemDao(): TodoItemDao
    abstract fun capsuleMediaItemDao(): CapsuleMediaItemDao
    abstract fun pendingRemoteDeletionDao(): PendingRemoteDeletionDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        private val MIGRATION_4_TO_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS trigger_settings")
            }
        }

        fun create(context: Context): MindDumpDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MindDumpDatabase::class.java,
                "mind_dump.db",
            ).addMigrations(MIGRATION_4_TO_5)
            .fallbackToDestructiveMigration()
            .build()
    }
}
