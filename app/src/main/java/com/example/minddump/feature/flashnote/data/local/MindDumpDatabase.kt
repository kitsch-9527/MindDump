package com.example.minddump.feature.flashnote.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.minddump.settings.data.local.TriggerSettingsDao
import com.example.minddump.settings.data.local.TriggerSettingsEntity

@Database(
    entities = [FlashNoteEntity::class, TriggerSettingsEntity::class],
    version = 3,
    exportSchema = false
)
abstract class MindDumpDatabase : RoomDatabase() {
    abstract fun flashNoteDao(): FlashNoteDao
    abstract fun triggerSettingsDao(): TriggerSettingsDao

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

        fun create(context: Context): MindDumpDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MindDumpDatabase::class.java,
                "mind_dump.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
}
