package com.example.minddump.feature.flashnote.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.minddump.feature.capsule.data.local.FlashCapsuleEntity
import com.example.minddump.feature.capsule.data.local.FlashCapsuleDao
import com.example.minddump.feature.capsule.data.local.CapsuleMediaItemDao
import com.example.minddump.feature.capsule.data.local.CapsuleMediaItemEntity
import com.example.minddump.feature.capsule.data.local.ReminderDao
import com.example.minddump.feature.capsule.data.local.ReminderEntity
import com.example.minddump.feature.capsule.data.local.TodoItemDao
import com.example.minddump.feature.capsule.data.local.TodoItemEntity
import com.example.minddump.settings.data.local.TriggerSettingsDao
import com.example.minddump.settings.data.local.TriggerSettingsEntity

@Database(
    entities = [
        FlashNoteEntity::class,
        TriggerSettingsEntity::class,
        FlashCapsuleEntity::class,
        ReminderEntity::class,
        TodoItemEntity::class,
        CapsuleMediaItemEntity::class,
    ],
    version = 11,
    exportSchema = false
)
abstract class MindDumpDatabase : RoomDatabase() {
    abstract fun flashNoteDao(): FlashNoteDao
    abstract fun triggerSettingsDao(): TriggerSettingsDao
    abstract fun flashCapsuleDao(): FlashCapsuleDao
    abstract fun reminderDao(): ReminderDao
    abstract fun todoItemDao(): TodoItemDao
    abstract fun capsuleMediaItemDao(): CapsuleMediaItemDao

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

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    ALTER TABLE flash_capsules
                    ADD COLUMN contentMode TEXT NOT NULL DEFAULT 'NOTE'
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `capsule_todo_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `capsuleId` INTEGER NOT NULL,
                        `content` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isDone` INTEGER NOT NULL,
                        `doneAt` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`capsuleId`) REFERENCES `flash_capsules`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_capsule_todo_items_capsuleId`
                    ON `capsule_todo_items` (`capsuleId`)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_capsule_todo_items_capsuleId_sortOrder`
                    ON `capsule_todo_items` (`capsuleId`, `sortOrder`)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_capsule_todo_items_capsuleId_isDone`
                    ON `capsule_todo_items` (`capsuleId`, `isDone`)
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    ALTER TABLE flash_capsules
                    ADD COLUMN voiceRecordingPath TEXT
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    ALTER TABLE trigger_settings
                    ADD COLUMN volumeHoldAutorecordArmMs INTEGER NOT NULL DEFAULT 0
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `capsule_media_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `capsuleId` INTEGER NOT NULL,
                        `uri` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `width` INTEGER,
                        `height` INTEGER,
                        `sizeBytes` INTEGER,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`capsuleId`) REFERENCES `flash_capsules`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_capsule_media_items_capsuleId`
                    ON `capsule_media_items` (`capsuleId`)
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS `index_capsule_media_items_capsuleId_sortOrder`
                    ON `capsule_media_items` (`capsuleId`, `sortOrder`)
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    ALTER TABLE trigger_settings
                    ADD COLUMN autoCleanupImages INTEGER NOT NULL DEFAULT 1
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    ALTER TABLE flash_capsules
                    ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    ALTER TABLE flash_capsules
                    ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0
                    """.trimIndent(),
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Remove deprecated trigger_settings.volumeIdleAutosaveMs column by table rebuild.
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trigger_settings_new` (
                        `id` INTEGER NOT NULL,
                        `isVolumeTriggerEnabled` INTEGER NOT NULL,
                        `longPressThresholdMs` INTEGER NOT NULL,
                        `volumeTriggerKey` TEXT NOT NULL,
                        `volumeHoldAutorecordArmMs` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `trigger_settings_new` (
                        `id`,
                        `isVolumeTriggerEnabled`,
                        `longPressThresholdMs`,
                        `volumeTriggerKey`,
                        `volumeHoldAutorecordArmMs`
                    )
                    SELECT
                        `id`,
                        `isVolumeTriggerEnabled`,
                        `longPressThresholdMs`,
                        `volumeTriggerKey`,
                        0
                    FROM `trigger_settings`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `trigger_settings`")
                db.execSQL("ALTER TABLE `trigger_settings_new` RENAME TO `trigger_settings`")
            }
        }

        fun create(context: Context): MindDumpDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MindDumpDatabase::class.java,
                "mind_dump.db"
            ).addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
            ).build()
    }
}
