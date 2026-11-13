package com.minddump.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * DB v24 基线（19 号文档）。
 *
 * anzhuo 与主仓的差异：
 * - 设置走 DataStore（anzhuo 已验证方案），**不建 `trigger_settings` 表**，
 *   因此实体注册为 8 个（主仓为 9 个，多一个 TriggerSettingsEntity）；
 * - 老数据不迁移（全是测试数据，用户已确认）：不注册任何 Migration，
 *   保留 `fallbackToDestructiveMigration()` 破坏式升级；
 * - `capsule_fts` 为独立 FTS4 表（String 主键不能用 contentEntity），
 *   触发器在 onCreate 建立（破坏式重建路径同样走 onCreate）。
 * Phase 2 期间 schema 冻结（新需求走 `extensions` JSON）。
 */
@Database(
    entities = [
        FlashCapsuleEntity::class,
        ReminderEntity::class,
        TodoItemEntity::class,
        CapsuleMediaItemEntity::class,
        CapsuleTranscriptSegmentEntity::class,
        CapsuleMarkerEntity::class,
        CapsuleAiSummaryEntity::class,
        CapsuleFtsEntity::class,
    ],
    version = 24,
    exportSchema = true,
)
abstract class MindDumpDatabase : RoomDatabase() {
    abstract fun flashCapsuleDao(): FlashCapsuleDao
    abstract fun reminderDao(): ReminderDao
    abstract fun todoItemDao(): TodoItemDao
    abstract fun capsuleMediaItemDao(): CapsuleMediaItemDao
    abstract fun capsuleTranscriptSegmentDao(): CapsuleTranscriptSegmentDao
    abstract fun capsuleMarkerDao(): CapsuleMarkerDao
    abstract fun capsuleAiSummaryDao(): CapsuleAiSummaryDao

    companion object {
        /**
         * FTS 同步触发器：全新安装（onCreate）与破坏式重建路径都必须建立，
         * 否则 capsule_fts 永远为空（主仓模拟器实机验证发现的缺陷）。
         * internal 供单测断言 SQL。
         */
        internal fun createFtsTriggers(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS flash_capsules_fts_insert AFTER INSERT ON `flash_capsules` BEGIN
                    INSERT INTO `capsule_fts` (`docid`, `capsuleId`, `content`)
                        VALUES (new.`rowid`, new.`id`, new.`content`);
                END
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS flash_capsules_fts_delete AFTER DELETE ON `flash_capsules` BEGIN
                    DELETE FROM `capsule_fts` WHERE `docid` = old.`rowid`;
                END
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS flash_capsules_fts_update AFTER UPDATE ON `flash_capsules` BEGIN
                    DELETE FROM `capsule_fts` WHERE `docid` = old.`rowid`;
                    INSERT INTO `capsule_fts` (`docid`, `capsuleId`, `content`)
                        VALUES (new.`rowid`, new.`id`, new.`content`);
                END
                """.trimIndent(),
            )
        }

        /** 全新安装/破坏式重建播种：只建 FTS 触发器（设置走 DataStore，无 trigger_settings 行）。 */
        private val SEED_ON_CREATE = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                createFtsTriggers(db)
            }
        }

        fun create(context: Context): MindDumpDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MindDumpDatabase::class.java,
                "mind_dump.db",
            )
                .addCallback(SEED_ON_CREATE)
                // 开发阶段破坏式升级：v24 之前的旧版本库直接重建（老数据全是测试数据，允许丢弃）。
                .fallbackToDestructiveMigration()
                .build()
    }
}
