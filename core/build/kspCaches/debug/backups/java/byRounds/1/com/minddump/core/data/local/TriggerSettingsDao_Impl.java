package com.minddump.core.data.local;

import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlinx.coroutines.flow.Flow;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class TriggerSettingsDao_Impl implements TriggerSettingsDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<TriggerSettingsEntity> __insertionAdapterOfTriggerSettingsEntity;

  public TriggerSettingsDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfTriggerSettingsEntity = new EntityInsertionAdapter<TriggerSettingsEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `trigger_settings` (`id`,`isVolumeTriggerEnabled`,`longPressThresholdMs`,`volumeTriggerKey`,`volumeHoldAutorecordArmMs`,`autoCleanupImages`,`showSmartSidebarHandle`,`enableFnsSync`,`fnsServerUrl`,`fnsVault`,`fnsToken`,`syncMode`,`notePathPrefix`,`fnsClientDeviceName`,`fnsAutoSyncOnHomeOpen`,`fnsAutoSyncOnEditorOpen`,`fnsPeriodicPullIntervalMinutes`,`multiFileFormat`,`enableTagsInFrontmatter`,`useFixedTag`,`fixedTag`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final TriggerSettingsEntity entity) {
        statement.bindLong(1, entity.getId());
        final int _tmp = entity.isVolumeTriggerEnabled() ? 1 : 0;
        statement.bindLong(2, _tmp);
        statement.bindLong(3, entity.getLongPressThresholdMs());
        statement.bindString(4, entity.getVolumeTriggerKey());
        statement.bindLong(5, entity.getVolumeHoldAutorecordArmMs());
        final int _tmp_1 = entity.getAutoCleanupImages() ? 1 : 0;
        statement.bindLong(6, _tmp_1);
        final int _tmp_2 = entity.getShowSmartSidebarHandle() ? 1 : 0;
        statement.bindLong(7, _tmp_2);
        final int _tmp_3 = entity.getEnableFnsSync() ? 1 : 0;
        statement.bindLong(8, _tmp_3);
        statement.bindString(9, entity.getFnsServerUrl());
        statement.bindString(10, entity.getFnsVault());
        statement.bindString(11, entity.getFnsToken());
        statement.bindString(12, entity.getSyncMode());
        statement.bindString(13, entity.getNotePathPrefix());
        statement.bindString(14, entity.getFnsClientDeviceName());
        final int _tmp_4 = entity.getFnsAutoSyncOnHomeOpen() ? 1 : 0;
        statement.bindLong(15, _tmp_4);
        final int _tmp_5 = entity.getFnsAutoSyncOnEditorOpen() ? 1 : 0;
        statement.bindLong(16, _tmp_5);
        statement.bindLong(17, entity.getFnsPeriodicSyncIntervalSeconds());
        statement.bindString(18, entity.getMultiFileFormat());
        final int _tmp_6 = entity.getEnableTagsInFrontmatter() ? 1 : 0;
        statement.bindLong(19, _tmp_6);
        final int _tmp_7 = entity.getUseFixedTag() ? 1 : 0;
        statement.bindLong(20, _tmp_7);
        statement.bindString(21, entity.getFixedTag());
      }
    };
  }

  @Override
  public long upsert(final TriggerSettingsEntity entity) {
    __db.assertNotSuspendingTransaction();
    __db.beginTransaction();
    try {
      final long _result = __insertionAdapterOfTriggerSettingsEntity.insertAndReturnId(entity);
      __db.setTransactionSuccessful();
      return _result;
    } finally {
      __db.endTransaction();
    }
  }

  @Override
  public Flow<TriggerSettingsEntity> observeById(final int id) {
    final String _sql = "SELECT * FROM trigger_settings WHERE id = ? LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, id);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"trigger_settings"}, new Callable<TriggerSettingsEntity>() {
      @Override
      @Nullable
      public TriggerSettingsEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfIsVolumeTriggerEnabled = CursorUtil.getColumnIndexOrThrow(_cursor, "isVolumeTriggerEnabled");
          final int _cursorIndexOfLongPressThresholdMs = CursorUtil.getColumnIndexOrThrow(_cursor, "longPressThresholdMs");
          final int _cursorIndexOfVolumeTriggerKey = CursorUtil.getColumnIndexOrThrow(_cursor, "volumeTriggerKey");
          final int _cursorIndexOfVolumeHoldAutorecordArmMs = CursorUtil.getColumnIndexOrThrow(_cursor, "volumeHoldAutorecordArmMs");
          final int _cursorIndexOfAutoCleanupImages = CursorUtil.getColumnIndexOrThrow(_cursor, "autoCleanupImages");
          final int _cursorIndexOfShowSmartSidebarHandle = CursorUtil.getColumnIndexOrThrow(_cursor, "showSmartSidebarHandle");
          final int _cursorIndexOfEnableFnsSync = CursorUtil.getColumnIndexOrThrow(_cursor, "enableFnsSync");
          final int _cursorIndexOfFnsServerUrl = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsServerUrl");
          final int _cursorIndexOfFnsVault = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsVault");
          final int _cursorIndexOfFnsToken = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsToken");
          final int _cursorIndexOfSyncMode = CursorUtil.getColumnIndexOrThrow(_cursor, "syncMode");
          final int _cursorIndexOfNotePathPrefix = CursorUtil.getColumnIndexOrThrow(_cursor, "notePathPrefix");
          final int _cursorIndexOfFnsClientDeviceName = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsClientDeviceName");
          final int _cursorIndexOfFnsAutoSyncOnHomeOpen = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsAutoSyncOnHomeOpen");
          final int _cursorIndexOfFnsAutoSyncOnEditorOpen = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsAutoSyncOnEditorOpen");
          final int _cursorIndexOfFnsPeriodicSyncIntervalSeconds = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsPeriodicPullIntervalMinutes");
          final int _cursorIndexOfMultiFileFormat = CursorUtil.getColumnIndexOrThrow(_cursor, "multiFileFormat");
          final int _cursorIndexOfEnableTagsInFrontmatter = CursorUtil.getColumnIndexOrThrow(_cursor, "enableTagsInFrontmatter");
          final int _cursorIndexOfUseFixedTag = CursorUtil.getColumnIndexOrThrow(_cursor, "useFixedTag");
          final int _cursorIndexOfFixedTag = CursorUtil.getColumnIndexOrThrow(_cursor, "fixedTag");
          final TriggerSettingsEntity _result;
          if (_cursor.moveToFirst()) {
            final int _tmpId;
            _tmpId = _cursor.getInt(_cursorIndexOfId);
            final boolean _tmpIsVolumeTriggerEnabled;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsVolumeTriggerEnabled);
            _tmpIsVolumeTriggerEnabled = _tmp != 0;
            final long _tmpLongPressThresholdMs;
            _tmpLongPressThresholdMs = _cursor.getLong(_cursorIndexOfLongPressThresholdMs);
            final String _tmpVolumeTriggerKey;
            _tmpVolumeTriggerKey = _cursor.getString(_cursorIndexOfVolumeTriggerKey);
            final long _tmpVolumeHoldAutorecordArmMs;
            _tmpVolumeHoldAutorecordArmMs = _cursor.getLong(_cursorIndexOfVolumeHoldAutorecordArmMs);
            final boolean _tmpAutoCleanupImages;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfAutoCleanupImages);
            _tmpAutoCleanupImages = _tmp_1 != 0;
            final boolean _tmpShowSmartSidebarHandle;
            final int _tmp_2;
            _tmp_2 = _cursor.getInt(_cursorIndexOfShowSmartSidebarHandle);
            _tmpShowSmartSidebarHandle = _tmp_2 != 0;
            final boolean _tmpEnableFnsSync;
            final int _tmp_3;
            _tmp_3 = _cursor.getInt(_cursorIndexOfEnableFnsSync);
            _tmpEnableFnsSync = _tmp_3 != 0;
            final String _tmpFnsServerUrl;
            _tmpFnsServerUrl = _cursor.getString(_cursorIndexOfFnsServerUrl);
            final String _tmpFnsVault;
            _tmpFnsVault = _cursor.getString(_cursorIndexOfFnsVault);
            final String _tmpFnsToken;
            _tmpFnsToken = _cursor.getString(_cursorIndexOfFnsToken);
            final String _tmpSyncMode;
            _tmpSyncMode = _cursor.getString(_cursorIndexOfSyncMode);
            final String _tmpNotePathPrefix;
            _tmpNotePathPrefix = _cursor.getString(_cursorIndexOfNotePathPrefix);
            final String _tmpFnsClientDeviceName;
            _tmpFnsClientDeviceName = _cursor.getString(_cursorIndexOfFnsClientDeviceName);
            final boolean _tmpFnsAutoSyncOnHomeOpen;
            final int _tmp_4;
            _tmp_4 = _cursor.getInt(_cursorIndexOfFnsAutoSyncOnHomeOpen);
            _tmpFnsAutoSyncOnHomeOpen = _tmp_4 != 0;
            final boolean _tmpFnsAutoSyncOnEditorOpen;
            final int _tmp_5;
            _tmp_5 = _cursor.getInt(_cursorIndexOfFnsAutoSyncOnEditorOpen);
            _tmpFnsAutoSyncOnEditorOpen = _tmp_5 != 0;
            final int _tmpFnsPeriodicSyncIntervalSeconds;
            _tmpFnsPeriodicSyncIntervalSeconds = _cursor.getInt(_cursorIndexOfFnsPeriodicSyncIntervalSeconds);
            final String _tmpMultiFileFormat;
            _tmpMultiFileFormat = _cursor.getString(_cursorIndexOfMultiFileFormat);
            final boolean _tmpEnableTagsInFrontmatter;
            final int _tmp_6;
            _tmp_6 = _cursor.getInt(_cursorIndexOfEnableTagsInFrontmatter);
            _tmpEnableTagsInFrontmatter = _tmp_6 != 0;
            final boolean _tmpUseFixedTag;
            final int _tmp_7;
            _tmp_7 = _cursor.getInt(_cursorIndexOfUseFixedTag);
            _tmpUseFixedTag = _tmp_7 != 0;
            final String _tmpFixedTag;
            _tmpFixedTag = _cursor.getString(_cursorIndexOfFixedTag);
            _result = new TriggerSettingsEntity(_tmpId,_tmpIsVolumeTriggerEnabled,_tmpLongPressThresholdMs,_tmpVolumeTriggerKey,_tmpVolumeHoldAutorecordArmMs,_tmpAutoCleanupImages,_tmpShowSmartSidebarHandle,_tmpEnableFnsSync,_tmpFnsServerUrl,_tmpFnsVault,_tmpFnsToken,_tmpSyncMode,_tmpNotePathPrefix,_tmpFnsClientDeviceName,_tmpFnsAutoSyncOnHomeOpen,_tmpFnsAutoSyncOnEditorOpen,_tmpFnsPeriodicSyncIntervalSeconds,_tmpMultiFileFormat,_tmpEnableTagsInFrontmatter,_tmpUseFixedTag,_tmpFixedTag);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
        }
      }

      @Override
      protected void finalize() {
        _statement.release();
      }
    });
  }

  @Override
  public TriggerSettingsEntity getById(final int id) {
    final String _sql = "SELECT * FROM trigger_settings WHERE id = ? LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, id);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
      final int _cursorIndexOfIsVolumeTriggerEnabled = CursorUtil.getColumnIndexOrThrow(_cursor, "isVolumeTriggerEnabled");
      final int _cursorIndexOfLongPressThresholdMs = CursorUtil.getColumnIndexOrThrow(_cursor, "longPressThresholdMs");
      final int _cursorIndexOfVolumeTriggerKey = CursorUtil.getColumnIndexOrThrow(_cursor, "volumeTriggerKey");
      final int _cursorIndexOfVolumeHoldAutorecordArmMs = CursorUtil.getColumnIndexOrThrow(_cursor, "volumeHoldAutorecordArmMs");
      final int _cursorIndexOfAutoCleanupImages = CursorUtil.getColumnIndexOrThrow(_cursor, "autoCleanupImages");
      final int _cursorIndexOfShowSmartSidebarHandle = CursorUtil.getColumnIndexOrThrow(_cursor, "showSmartSidebarHandle");
      final int _cursorIndexOfEnableFnsSync = CursorUtil.getColumnIndexOrThrow(_cursor, "enableFnsSync");
      final int _cursorIndexOfFnsServerUrl = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsServerUrl");
      final int _cursorIndexOfFnsVault = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsVault");
      final int _cursorIndexOfFnsToken = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsToken");
      final int _cursorIndexOfSyncMode = CursorUtil.getColumnIndexOrThrow(_cursor, "syncMode");
      final int _cursorIndexOfNotePathPrefix = CursorUtil.getColumnIndexOrThrow(_cursor, "notePathPrefix");
      final int _cursorIndexOfFnsClientDeviceName = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsClientDeviceName");
      final int _cursorIndexOfFnsAutoSyncOnHomeOpen = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsAutoSyncOnHomeOpen");
      final int _cursorIndexOfFnsAutoSyncOnEditorOpen = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsAutoSyncOnEditorOpen");
      final int _cursorIndexOfFnsPeriodicSyncIntervalSeconds = CursorUtil.getColumnIndexOrThrow(_cursor, "fnsPeriodicPullIntervalMinutes");
      final int _cursorIndexOfMultiFileFormat = CursorUtil.getColumnIndexOrThrow(_cursor, "multiFileFormat");
      final int _cursorIndexOfEnableTagsInFrontmatter = CursorUtil.getColumnIndexOrThrow(_cursor, "enableTagsInFrontmatter");
      final int _cursorIndexOfUseFixedTag = CursorUtil.getColumnIndexOrThrow(_cursor, "useFixedTag");
      final int _cursorIndexOfFixedTag = CursorUtil.getColumnIndexOrThrow(_cursor, "fixedTag");
      final TriggerSettingsEntity _result;
      if (_cursor.moveToFirst()) {
        final int _tmpId;
        _tmpId = _cursor.getInt(_cursorIndexOfId);
        final boolean _tmpIsVolumeTriggerEnabled;
        final int _tmp;
        _tmp = _cursor.getInt(_cursorIndexOfIsVolumeTriggerEnabled);
        _tmpIsVolumeTriggerEnabled = _tmp != 0;
        final long _tmpLongPressThresholdMs;
        _tmpLongPressThresholdMs = _cursor.getLong(_cursorIndexOfLongPressThresholdMs);
        final String _tmpVolumeTriggerKey;
        _tmpVolumeTriggerKey = _cursor.getString(_cursorIndexOfVolumeTriggerKey);
        final long _tmpVolumeHoldAutorecordArmMs;
        _tmpVolumeHoldAutorecordArmMs = _cursor.getLong(_cursorIndexOfVolumeHoldAutorecordArmMs);
        final boolean _tmpAutoCleanupImages;
        final int _tmp_1;
        _tmp_1 = _cursor.getInt(_cursorIndexOfAutoCleanupImages);
        _tmpAutoCleanupImages = _tmp_1 != 0;
        final boolean _tmpShowSmartSidebarHandle;
        final int _tmp_2;
        _tmp_2 = _cursor.getInt(_cursorIndexOfShowSmartSidebarHandle);
        _tmpShowSmartSidebarHandle = _tmp_2 != 0;
        final boolean _tmpEnableFnsSync;
        final int _tmp_3;
        _tmp_3 = _cursor.getInt(_cursorIndexOfEnableFnsSync);
        _tmpEnableFnsSync = _tmp_3 != 0;
        final String _tmpFnsServerUrl;
        _tmpFnsServerUrl = _cursor.getString(_cursorIndexOfFnsServerUrl);
        final String _tmpFnsVault;
        _tmpFnsVault = _cursor.getString(_cursorIndexOfFnsVault);
        final String _tmpFnsToken;
        _tmpFnsToken = _cursor.getString(_cursorIndexOfFnsToken);
        final String _tmpSyncMode;
        _tmpSyncMode = _cursor.getString(_cursorIndexOfSyncMode);
        final String _tmpNotePathPrefix;
        _tmpNotePathPrefix = _cursor.getString(_cursorIndexOfNotePathPrefix);
        final String _tmpFnsClientDeviceName;
        _tmpFnsClientDeviceName = _cursor.getString(_cursorIndexOfFnsClientDeviceName);
        final boolean _tmpFnsAutoSyncOnHomeOpen;
        final int _tmp_4;
        _tmp_4 = _cursor.getInt(_cursorIndexOfFnsAutoSyncOnHomeOpen);
        _tmpFnsAutoSyncOnHomeOpen = _tmp_4 != 0;
        final boolean _tmpFnsAutoSyncOnEditorOpen;
        final int _tmp_5;
        _tmp_5 = _cursor.getInt(_cursorIndexOfFnsAutoSyncOnEditorOpen);
        _tmpFnsAutoSyncOnEditorOpen = _tmp_5 != 0;
        final int _tmpFnsPeriodicSyncIntervalSeconds;
        _tmpFnsPeriodicSyncIntervalSeconds = _cursor.getInt(_cursorIndexOfFnsPeriodicSyncIntervalSeconds);
        final String _tmpMultiFileFormat;
        _tmpMultiFileFormat = _cursor.getString(_cursorIndexOfMultiFileFormat);
        final boolean _tmpEnableTagsInFrontmatter;
        final int _tmp_6;
        _tmp_6 = _cursor.getInt(_cursorIndexOfEnableTagsInFrontmatter);
        _tmpEnableTagsInFrontmatter = _tmp_6 != 0;
        final boolean _tmpUseFixedTag;
        final int _tmp_7;
        _tmp_7 = _cursor.getInt(_cursorIndexOfUseFixedTag);
        _tmpUseFixedTag = _tmp_7 != 0;
        final String _tmpFixedTag;
        _tmpFixedTag = _cursor.getString(_cursorIndexOfFixedTag);
        _result = new TriggerSettingsEntity(_tmpId,_tmpIsVolumeTriggerEnabled,_tmpLongPressThresholdMs,_tmpVolumeTriggerKey,_tmpVolumeHoldAutorecordArmMs,_tmpAutoCleanupImages,_tmpShowSmartSidebarHandle,_tmpEnableFnsSync,_tmpFnsServerUrl,_tmpFnsVault,_tmpFnsToken,_tmpSyncMode,_tmpNotePathPrefix,_tmpFnsClientDeviceName,_tmpFnsAutoSyncOnHomeOpen,_tmpFnsAutoSyncOnEditorOpen,_tmpFnsPeriodicSyncIntervalSeconds,_tmpMultiFileFormat,_tmpEnableTagsInFrontmatter,_tmpUseFixedTag,_tmpFixedTag);
      } else {
        _result = null;
      }
      return _result;
    } finally {
      _cursor.close();
      _statement.release();
    }
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
