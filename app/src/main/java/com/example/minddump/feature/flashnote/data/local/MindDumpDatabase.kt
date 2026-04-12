package com.example.minddump.feature.flashnote.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.minddump.feature.capsule.data.local.FlashCapsuleEntity
import com.example.minddump.feature.capsule.data.local.FlashCapsuleDao
import com.example.minddump.feature.capsule.data.local.ReminderDao
import com.example.minddump.feature.capsule.data.local.ReminderEntity
import com.example.minddump.settings.data.local.TriggerSettingsDao
import com.example.minddump.settings.data.local.TriggerSettingsEntity

@Database(
    entities = [
        FlashNoteEntity::class,
        TriggerSettingsEntity::class,
        FlashCapsuleEntity::class,
        ReminderEntity::class,
    ],
    version = 4,
    exportSchema = false
)
abstract class MindDumpDatabase : RoomDatabase() {
    abstract fun flashNoteDao(): FlashNoteDao
    abstract fun triggerSettingsDao(): TriggerSettingsDao
    abstract fun flashCapsuleDao(): FlashCapsuleDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS trigger_settings (
                        id INTEGER NOT NULL,
                        isVolumeTriggerEnabled INTEGER NOT NULL,
                        longPressThresholdMs INTEGER NOT NULL,
                        volumeTriggerKey TEXT NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO trigger_settings (
                        id,
                        isVolumeTriggerEnabled,
                        longPressThresholdMs,
                        volumeTriggerKey
                    ) VALUES (1, 0, 650, 'volume_down')
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    ALTER TABLE trigger_settings ADD COLUMN volumeIdleAutosaveMs INTEGER NOT NULL DEFAULT 180000
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `flash_capsules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `content` TEXT NOT NULL,
                        `capsuleType` TEXT NOT NULL,
                        `inputMethod` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        `noteId` TEXT,
                        `syncStatus` TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_flash_capsules_createdAt`
                    ON `flash_capsules` (`createdAt`)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_flash_capsules_deletedAt`
                    ON `flash_capsules` (`deletedAt`)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `capsule_reminders` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `capsuleId` INTEGER NOT NULL,
                        `remindAtMillis` INTEGER NOT NULL,
                        `timezoneId` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`capsuleId`) REFERENCES `flash_capsules`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_capsule_reminders_capsuleId`
                    ON `capsule_reminders` (`capsuleId`)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_capsule_reminders_remindAtMillis`
                    ON `capsule_reminders` (`remindAtMillis`)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_capsule_reminders_status`
                    ON `capsule_reminders` (`status`)
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): MindDumpDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MindDumpDatabase::class.java,
                "mind_dump.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
    }
}
