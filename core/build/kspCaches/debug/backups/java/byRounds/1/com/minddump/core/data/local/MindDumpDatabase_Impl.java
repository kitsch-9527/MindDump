package com.minddump.core.data.local;

import androidx.annotation.NonNull;
import androidx.room.DatabaseConfiguration;
import androidx.room.InvalidationTracker;
import androidx.room.RoomDatabase;
import androidx.room.RoomOpenHelper;
import androidx.room.migration.AutoMigrationSpec;
import androidx.room.migration.Migration;
import androidx.room.util.DBUtil;
import androidx.room.util.TableInfo;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import java.lang.Class;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.Generated;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class MindDumpDatabase_Impl extends MindDumpDatabase {
  private volatile FlashCapsuleDao _flashCapsuleDao;

  private volatile TodoItemDao _todoItemDao;

  private volatile CapsuleMediaItemDao _capsuleMediaItemDao;

  private volatile PendingRemoteDeletionDao _pendingRemoteDeletionDao;

  private volatile ReminderDao _reminderDao;

  private volatile TriggerSettingsDao _triggerSettingsDao;

  @Override
  @NonNull
  protected SupportSQLiteOpenHelper createOpenHelper(@NonNull final DatabaseConfiguration config) {
    final SupportSQLiteOpenHelper.Callback _openCallback = new RoomOpenHelper(config, new RoomOpenHelper.Delegate(4) {
      @Override
      public void createAllTables(@NonNull final SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `flash_capsules` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, `capsuleType` TEXT NOT NULL, `inputMethod` TEXT NOT NULL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, `syncStatus` TEXT NOT NULL, `contentMode` TEXT NOT NULL, `voiceRecordingPath` TEXT, `isPinned` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `tags` TEXT, `attributionSource` TEXT, PRIMARY KEY(`id`))");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_flash_capsules_createdAt` ON `flash_capsules` (`createdAt`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_flash_capsules_deletedAt` ON `flash_capsules` (`deletedAt`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `capsule_todo_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `capsuleId` TEXT NOT NULL, `content` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isDone` INTEGER NOT NULL, `doneAt` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`capsuleId`) REFERENCES `flash_capsules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsule_todo_items_capsuleId` ON `capsule_todo_items` (`capsuleId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsule_todo_items_capsuleId_sortOrder` ON `capsule_todo_items` (`capsuleId`, `sortOrder`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsule_todo_items_capsuleId_isDone` ON `capsule_todo_items` (`capsuleId`, `isDone`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `capsule_media_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `capsuleId` TEXT NOT NULL, `uri` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `width` INTEGER, `height` INTEGER, `sizeBytes` INTEGER, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `remotePath` TEXT, `type` TEXT NOT NULL, `deletedAt` INTEGER, FOREIGN KEY(`capsuleId`) REFERENCES `flash_capsules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsule_media_items_capsuleId` ON `capsule_media_items` (`capsuleId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsule_media_items_capsuleId_sortOrder` ON `capsule_media_items` (`capsuleId`, `sortOrder`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `pending_remote_deletions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `remotePath` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `capsule_reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `capsuleId` TEXT NOT NULL, `remindAtMillis` INTEGER NOT NULL, `timezoneId` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`capsuleId`) REFERENCES `flash_capsules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsule_reminders_capsuleId` ON `capsule_reminders` (`capsuleId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsule_reminders_remindAtMillis` ON `capsule_reminders` (`remindAtMillis`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsule_reminders_status` ON `capsule_reminders` (`status`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `trigger_settings` (`id` INTEGER NOT NULL, `isVolumeTriggerEnabled` INTEGER NOT NULL, `longPressThresholdMs` INTEGER NOT NULL, `volumeTriggerKey` TEXT NOT NULL, `volumeHoldAutorecordArmMs` INTEGER NOT NULL, `autoCleanupImages` INTEGER NOT NULL, `showSmartSidebarHandle` INTEGER NOT NULL, `enableFnsSync` INTEGER NOT NULL, `fnsServerUrl` TEXT NOT NULL, `fnsVault` TEXT NOT NULL, `fnsToken` TEXT NOT NULL, `syncMode` TEXT NOT NULL, `notePathPrefix` TEXT NOT NULL, `fnsClientDeviceName` TEXT NOT NULL, `fnsAutoSyncOnHomeOpen` INTEGER NOT NULL, `fnsAutoSyncOnEditorOpen` INTEGER NOT NULL, `fnsPeriodicPullIntervalMinutes` INTEGER NOT NULL, `multiFileFormat` TEXT NOT NULL, `enableTagsInFrontmatter` INTEGER NOT NULL, `useFixedTag` INTEGER NOT NULL, `fixedTag` TEXT NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)");
        db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '5dbaebb8101f0072b56c93ccd36b661c')");
      }

      @Override
      public void dropAllTables(@NonNull final SupportSQLiteDatabase db) {
        db.execSQL("DROP TABLE IF EXISTS `flash_capsules`");
        db.execSQL("DROP TABLE IF EXISTS `capsule_todo_items`");
        db.execSQL("DROP TABLE IF EXISTS `capsule_media_items`");
        db.execSQL("DROP TABLE IF EXISTS `pending_remote_deletions`");
        db.execSQL("DROP TABLE IF EXISTS `capsule_reminders`");
        db.execSQL("DROP TABLE IF EXISTS `trigger_settings`");
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onDestructiveMigration(db);
          }
        }
      }

      @Override
      public void onCreate(@NonNull final SupportSQLiteDatabase db) {
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onCreate(db);
          }
        }
      }

      @Override
      public void onOpen(@NonNull final SupportSQLiteDatabase db) {
        mDatabase = db;
        db.execSQL("PRAGMA foreign_keys = ON");
        internalInitInvalidationTracker(db);
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onOpen(db);
          }
        }
      }

      @Override
      public void onPreMigrate(@NonNull final SupportSQLiteDatabase db) {
        DBUtil.dropFtsSyncTriggers(db);
      }

      @Override
      public void onPostMigrate(@NonNull final SupportSQLiteDatabase db) {
      }

      @Override
      @NonNull
      public RoomOpenHelper.ValidationResult onValidateSchema(
          @NonNull final SupportSQLiteDatabase db) {
        final HashMap<String, TableInfo.Column> _columnsFlashCapsules = new HashMap<String, TableInfo.Column>(15);
        _columnsFlashCapsules.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("content", new TableInfo.Column("content", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("capsuleType", new TableInfo.Column("capsuleType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("inputMethod", new TableInfo.Column("inputMethod", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("source", new TableInfo.Column("source", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("updatedAt", new TableInfo.Column("updatedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("deletedAt", new TableInfo.Column("deletedAt", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("syncStatus", new TableInfo.Column("syncStatus", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("contentMode", new TableInfo.Column("contentMode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("voiceRecordingPath", new TableInfo.Column("voiceRecordingPath", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("isPinned", new TableInfo.Column("isPinned", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("isFavorite", new TableInfo.Column("isFavorite", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("tags", new TableInfo.Column("tags", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsFlashCapsules.put("attributionSource", new TableInfo.Column("attributionSource", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysFlashCapsules = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesFlashCapsules = new HashSet<TableInfo.Index>(2);
        _indicesFlashCapsules.add(new TableInfo.Index("index_flash_capsules_createdAt", false, Arrays.asList("createdAt"), Arrays.asList("ASC")));
        _indicesFlashCapsules.add(new TableInfo.Index("index_flash_capsules_deletedAt", false, Arrays.asList("deletedAt"), Arrays.asList("ASC")));
        final TableInfo _infoFlashCapsules = new TableInfo("flash_capsules", _columnsFlashCapsules, _foreignKeysFlashCapsules, _indicesFlashCapsules);
        final TableInfo _existingFlashCapsules = TableInfo.read(db, "flash_capsules");
        if (!_infoFlashCapsules.equals(_existingFlashCapsules)) {
          return new RoomOpenHelper.ValidationResult(false, "flash_capsules(com.minddump.core.data.local.FlashCapsuleEntity).\n"
                  + " Expected:\n" + _infoFlashCapsules + "\n"
                  + " Found:\n" + _existingFlashCapsules);
        }
        final HashMap<String, TableInfo.Column> _columnsCapsuleTodoItems = new HashMap<String, TableInfo.Column>(8);
        _columnsCapsuleTodoItems.put("id", new TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleTodoItems.put("capsuleId", new TableInfo.Column("capsuleId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleTodoItems.put("content", new TableInfo.Column("content", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleTodoItems.put("sortOrder", new TableInfo.Column("sortOrder", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleTodoItems.put("isDone", new TableInfo.Column("isDone", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleTodoItems.put("doneAt", new TableInfo.Column("doneAt", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleTodoItems.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleTodoItems.put("updatedAt", new TableInfo.Column("updatedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysCapsuleTodoItems = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysCapsuleTodoItems.add(new TableInfo.ForeignKey("flash_capsules", "CASCADE", "NO ACTION", Arrays.asList("capsuleId"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesCapsuleTodoItems = new HashSet<TableInfo.Index>(3);
        _indicesCapsuleTodoItems.add(new TableInfo.Index("index_capsule_todo_items_capsuleId", false, Arrays.asList("capsuleId"), Arrays.asList("ASC")));
        _indicesCapsuleTodoItems.add(new TableInfo.Index("index_capsule_todo_items_capsuleId_sortOrder", false, Arrays.asList("capsuleId", "sortOrder"), Arrays.asList("ASC", "ASC")));
        _indicesCapsuleTodoItems.add(new TableInfo.Index("index_capsule_todo_items_capsuleId_isDone", false, Arrays.asList("capsuleId", "isDone"), Arrays.asList("ASC", "ASC")));
        final TableInfo _infoCapsuleTodoItems = new TableInfo("capsule_todo_items", _columnsCapsuleTodoItems, _foreignKeysCapsuleTodoItems, _indicesCapsuleTodoItems);
        final TableInfo _existingCapsuleTodoItems = TableInfo.read(db, "capsule_todo_items");
        if (!_infoCapsuleTodoItems.equals(_existingCapsuleTodoItems)) {
          return new RoomOpenHelper.ValidationResult(false, "capsule_todo_items(com.minddump.core.data.local.TodoItemEntity).\n"
                  + " Expected:\n" + _infoCapsuleTodoItems + "\n"
                  + " Found:\n" + _existingCapsuleTodoItems);
        }
        final HashMap<String, TableInfo.Column> _columnsCapsuleMediaItems = new HashMap<String, TableInfo.Column>(13);
        _columnsCapsuleMediaItems.put("id", new TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("capsuleId", new TableInfo.Column("capsuleId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("uri", new TableInfo.Column("uri", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("mimeType", new TableInfo.Column("mimeType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("width", new TableInfo.Column("width", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("height", new TableInfo.Column("height", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("sizeBytes", new TableInfo.Column("sizeBytes", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("sortOrder", new TableInfo.Column("sortOrder", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("updatedAt", new TableInfo.Column("updatedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("remotePath", new TableInfo.Column("remotePath", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("type", new TableInfo.Column("type", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleMediaItems.put("deletedAt", new TableInfo.Column("deletedAt", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysCapsuleMediaItems = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysCapsuleMediaItems.add(new TableInfo.ForeignKey("flash_capsules", "CASCADE", "NO ACTION", Arrays.asList("capsuleId"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesCapsuleMediaItems = new HashSet<TableInfo.Index>(2);
        _indicesCapsuleMediaItems.add(new TableInfo.Index("index_capsule_media_items_capsuleId", false, Arrays.asList("capsuleId"), Arrays.asList("ASC")));
        _indicesCapsuleMediaItems.add(new TableInfo.Index("index_capsule_media_items_capsuleId_sortOrder", false, Arrays.asList("capsuleId", "sortOrder"), Arrays.asList("ASC", "ASC")));
        final TableInfo _infoCapsuleMediaItems = new TableInfo("capsule_media_items", _columnsCapsuleMediaItems, _foreignKeysCapsuleMediaItems, _indicesCapsuleMediaItems);
        final TableInfo _existingCapsuleMediaItems = TableInfo.read(db, "capsule_media_items");
        if (!_infoCapsuleMediaItems.equals(_existingCapsuleMediaItems)) {
          return new RoomOpenHelper.ValidationResult(false, "capsule_media_items(com.minddump.core.data.local.CapsuleMediaItemEntity).\n"
                  + " Expected:\n" + _infoCapsuleMediaItems + "\n"
                  + " Found:\n" + _existingCapsuleMediaItems);
        }
        final HashMap<String, TableInfo.Column> _columnsPendingRemoteDeletions = new HashMap<String, TableInfo.Column>(3);
        _columnsPendingRemoteDeletions.put("id", new TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPendingRemoteDeletions.put("remotePath", new TableInfo.Column("remotePath", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsPendingRemoteDeletions.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysPendingRemoteDeletions = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesPendingRemoteDeletions = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoPendingRemoteDeletions = new TableInfo("pending_remote_deletions", _columnsPendingRemoteDeletions, _foreignKeysPendingRemoteDeletions, _indicesPendingRemoteDeletions);
        final TableInfo _existingPendingRemoteDeletions = TableInfo.read(db, "pending_remote_deletions");
        if (!_infoPendingRemoteDeletions.equals(_existingPendingRemoteDeletions)) {
          return new RoomOpenHelper.ValidationResult(false, "pending_remote_deletions(com.minddump.core.data.local.PendingRemoteDeletionEntity).\n"
                  + " Expected:\n" + _infoPendingRemoteDeletions + "\n"
                  + " Found:\n" + _existingPendingRemoteDeletions);
        }
        final HashMap<String, TableInfo.Column> _columnsCapsuleReminders = new HashMap<String, TableInfo.Column>(7);
        _columnsCapsuleReminders.put("id", new TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleReminders.put("capsuleId", new TableInfo.Column("capsuleId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleReminders.put("remindAtMillis", new TableInfo.Column("remindAtMillis", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleReminders.put("timezoneId", new TableInfo.Column("timezoneId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleReminders.put("status", new TableInfo.Column("status", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleReminders.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsCapsuleReminders.put("updatedAt", new TableInfo.Column("updatedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysCapsuleReminders = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysCapsuleReminders.add(new TableInfo.ForeignKey("flash_capsules", "CASCADE", "NO ACTION", Arrays.asList("capsuleId"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesCapsuleReminders = new HashSet<TableInfo.Index>(3);
        _indicesCapsuleReminders.add(new TableInfo.Index("index_capsule_reminders_capsuleId", false, Arrays.asList("capsuleId"), Arrays.asList("ASC")));
        _indicesCapsuleReminders.add(new TableInfo.Index("index_capsule_reminders_remindAtMillis", false, Arrays.asList("remindAtMillis"), Arrays.asList("ASC")));
        _indicesCapsuleReminders.add(new TableInfo.Index("index_capsule_reminders_status", false, Arrays.asList("status"), Arrays.asList("ASC")));
        final TableInfo _infoCapsuleReminders = new TableInfo("capsule_reminders", _columnsCapsuleReminders, _foreignKeysCapsuleReminders, _indicesCapsuleReminders);
        final TableInfo _existingCapsuleReminders = TableInfo.read(db, "capsule_reminders");
        if (!_infoCapsuleReminders.equals(_existingCapsuleReminders)) {
          return new RoomOpenHelper.ValidationResult(false, "capsule_reminders(com.minddump.core.data.local.ReminderEntity).\n"
                  + " Expected:\n" + _infoCapsuleReminders + "\n"
                  + " Found:\n" + _existingCapsuleReminders);
        }
        final HashMap<String, TableInfo.Column> _columnsTriggerSettings = new HashMap<String, TableInfo.Column>(21);
        _columnsTriggerSettings.put("id", new TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("isVolumeTriggerEnabled", new TableInfo.Column("isVolumeTriggerEnabled", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("longPressThresholdMs", new TableInfo.Column("longPressThresholdMs", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("volumeTriggerKey", new TableInfo.Column("volumeTriggerKey", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("volumeHoldAutorecordArmMs", new TableInfo.Column("volumeHoldAutorecordArmMs", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("autoCleanupImages", new TableInfo.Column("autoCleanupImages", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("showSmartSidebarHandle", new TableInfo.Column("showSmartSidebarHandle", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("enableFnsSync", new TableInfo.Column("enableFnsSync", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("fnsServerUrl", new TableInfo.Column("fnsServerUrl", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("fnsVault", new TableInfo.Column("fnsVault", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("fnsToken", new TableInfo.Column("fnsToken", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("syncMode", new TableInfo.Column("syncMode", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("notePathPrefix", new TableInfo.Column("notePathPrefix", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("fnsClientDeviceName", new TableInfo.Column("fnsClientDeviceName", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("fnsAutoSyncOnHomeOpen", new TableInfo.Column("fnsAutoSyncOnHomeOpen", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("fnsAutoSyncOnEditorOpen", new TableInfo.Column("fnsAutoSyncOnEditorOpen", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("fnsPeriodicPullIntervalMinutes", new TableInfo.Column("fnsPeriodicPullIntervalMinutes", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("multiFileFormat", new TableInfo.Column("multiFileFormat", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("enableTagsInFrontmatter", new TableInfo.Column("enableTagsInFrontmatter", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("useFixedTag", new TableInfo.Column("useFixedTag", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsTriggerSettings.put("fixedTag", new TableInfo.Column("fixedTag", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysTriggerSettings = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesTriggerSettings = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoTriggerSettings = new TableInfo("trigger_settings", _columnsTriggerSettings, _foreignKeysTriggerSettings, _indicesTriggerSettings);
        final TableInfo _existingTriggerSettings = TableInfo.read(db, "trigger_settings");
        if (!_infoTriggerSettings.equals(_existingTriggerSettings)) {
          return new RoomOpenHelper.ValidationResult(false, "trigger_settings(com.minddump.core.data.local.TriggerSettingsEntity).\n"
                  + " Expected:\n" + _infoTriggerSettings + "\n"
                  + " Found:\n" + _existingTriggerSettings);
        }
        return new RoomOpenHelper.ValidationResult(true, null);
      }
    }, "5dbaebb8101f0072b56c93ccd36b661c", "5293151530aba8f619e65f4352c1e2d4");
    final SupportSQLiteOpenHelper.Configuration _sqliteConfig = SupportSQLiteOpenHelper.Configuration.builder(config.context).name(config.name).callback(_openCallback).build();
    final SupportSQLiteOpenHelper _helper = config.sqliteOpenHelperFactory.create(_sqliteConfig);
    return _helper;
  }

  @Override
  @NonNull
  protected InvalidationTracker createInvalidationTracker() {
    final HashMap<String, String> _shadowTablesMap = new HashMap<String, String>(0);
    final HashMap<String, Set<String>> _viewTables = new HashMap<String, Set<String>>(0);
    return new InvalidationTracker(this, _shadowTablesMap, _viewTables, "flash_capsules","capsule_todo_items","capsule_media_items","pending_remote_deletions","capsule_reminders","trigger_settings");
  }

  @Override
  public void clearAllTables() {
    super.assertNotMainThread();
    final SupportSQLiteDatabase _db = super.getOpenHelper().getWritableDatabase();
    final boolean _supportsDeferForeignKeys = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP;
    try {
      if (!_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA foreign_keys = FALSE");
      }
      super.beginTransaction();
      if (_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA defer_foreign_keys = TRUE");
      }
      _db.execSQL("DELETE FROM `flash_capsules`");
      _db.execSQL("DELETE FROM `capsule_todo_items`");
      _db.execSQL("DELETE FROM `capsule_media_items`");
      _db.execSQL("DELETE FROM `pending_remote_deletions`");
      _db.execSQL("DELETE FROM `capsule_reminders`");
      _db.execSQL("DELETE FROM `trigger_settings`");
      super.setTransactionSuccessful();
    } finally {
      super.endTransaction();
      if (!_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA foreign_keys = TRUE");
      }
      _db.query("PRAGMA wal_checkpoint(FULL)").close();
      if (!_db.inTransaction()) {
        _db.execSQL("VACUUM");
      }
    }
  }

  @Override
  @NonNull
  protected Map<Class<?>, List<Class<?>>> getRequiredTypeConverters() {
    final HashMap<Class<?>, List<Class<?>>> _typeConvertersMap = new HashMap<Class<?>, List<Class<?>>>();
    _typeConvertersMap.put(FlashCapsuleDao.class, FlashCapsuleDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(TodoItemDao.class, TodoItemDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(CapsuleMediaItemDao.class, CapsuleMediaItemDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(PendingRemoteDeletionDao.class, PendingRemoteDeletionDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(ReminderDao.class, ReminderDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(TriggerSettingsDao.class, TriggerSettingsDao_Impl.getRequiredConverters());
    return _typeConvertersMap;
  }

  @Override
  @NonNull
  public Set<Class<? extends AutoMigrationSpec>> getRequiredAutoMigrationSpecs() {
    final HashSet<Class<? extends AutoMigrationSpec>> _autoMigrationSpecsSet = new HashSet<Class<? extends AutoMigrationSpec>>();
    return _autoMigrationSpecsSet;
  }

  @Override
  @NonNull
  public List<Migration> getAutoMigrations(
      @NonNull final Map<Class<? extends AutoMigrationSpec>, AutoMigrationSpec> autoMigrationSpecs) {
    final List<Migration> _autoMigrations = new ArrayList<Migration>();
    return _autoMigrations;
  }

  @Override
  public FlashCapsuleDao flashCapsuleDao() {
    if (_flashCapsuleDao != null) {
      return _flashCapsuleDao;
    } else {
      synchronized(this) {
        if(_flashCapsuleDao == null) {
          _flashCapsuleDao = new FlashCapsuleDao_Impl(this);
        }
        return _flashCapsuleDao;
      }
    }
  }

  @Override
  public TodoItemDao todoItemDao() {
    if (_todoItemDao != null) {
      return _todoItemDao;
    } else {
      synchronized(this) {
        if(_todoItemDao == null) {
          _todoItemDao = new TodoItemDao_Impl(this);
        }
        return _todoItemDao;
      }
    }
  }

  @Override
  public CapsuleMediaItemDao capsuleMediaItemDao() {
    if (_capsuleMediaItemDao != null) {
      return _capsuleMediaItemDao;
    } else {
      synchronized(this) {
        if(_capsuleMediaItemDao == null) {
          _capsuleMediaItemDao = new CapsuleMediaItemDao_Impl(this);
        }
        return _capsuleMediaItemDao;
      }
    }
  }

  @Override
  public PendingRemoteDeletionDao pendingRemoteDeletionDao() {
    if (_pendingRemoteDeletionDao != null) {
      return _pendingRemoteDeletionDao;
    } else {
      synchronized(this) {
        if(_pendingRemoteDeletionDao == null) {
          _pendingRemoteDeletionDao = new PendingRemoteDeletionDao_Impl(this);
        }
        return _pendingRemoteDeletionDao;
      }
    }
  }

  @Override
  public ReminderDao reminderDao() {
    if (_reminderDao != null) {
      return _reminderDao;
    } else {
      synchronized(this) {
        if(_reminderDao == null) {
          _reminderDao = new ReminderDao_Impl(this);
        }
        return _reminderDao;
      }
    }
  }

  @Override
  public TriggerSettingsDao triggerSettingsDao() {
    if (_triggerSettingsDao != null) {
      return _triggerSettingsDao;
    } else {
      synchronized(this) {
        if(_triggerSettingsDao == null) {
          _triggerSettingsDao = new TriggerSettingsDao_Impl(this);
        }
        return _triggerSettingsDao;
      }
    }
  }
}
