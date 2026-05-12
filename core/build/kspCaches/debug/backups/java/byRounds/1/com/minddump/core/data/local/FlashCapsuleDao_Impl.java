package com.minddump.core.data.local;

import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityDeletionOrUpdateAdapter;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.SharedSQLiteStatement;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.room.util.StringUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Long;
import java.lang.Override;
import java.lang.String;
import java.lang.StringBuilder;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlinx.coroutines.flow.Flow;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class FlashCapsuleDao_Impl implements FlashCapsuleDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<FlashCapsuleEntity> __insertionAdapterOfFlashCapsuleEntity;

  private final EntityDeletionOrUpdateAdapter<FlashCapsuleEntity> __updateAdapterOfFlashCapsuleEntity;

  private final SharedSQLiteStatement __preparedStmtOfUpdateSyncStatusById;

  private final SharedSQLiteStatement __preparedStmtOfUpdateSyncStatusByIdIfUpdatedAt;

  private final SharedSQLiteStatement __preparedStmtOfRestore;

  private final SharedSQLiteStatement __preparedStmtOfPurgeSoftDeletedBefore;

  private final SharedSQLiteStatement __preparedStmtOfSoftDelete;

  private final SharedSQLiteStatement __preparedStmtOfDeleteById;

  private final SharedSQLiteStatement __preparedStmtOfUpdateVoiceRecordingPath;

  private final SharedSQLiteStatement __preparedStmtOfSetPinned;

  private final SharedSQLiteStatement __preparedStmtOfSetFavorite;

  private final SharedSQLiteStatement __preparedStmtOfUpdateAttributionSource;

  public FlashCapsuleDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfFlashCapsuleEntity = new EntityInsertionAdapter<FlashCapsuleEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR ABORT INTO `flash_capsules` (`id`,`content`,`capsuleType`,`inputMethod`,`source`,`createdAt`,`updatedAt`,`deletedAt`,`syncStatus`,`contentMode`,`voiceRecordingPath`,`isPinned`,`isFavorite`,`tags`,`attributionSource`) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final FlashCapsuleEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getContent());
        statement.bindString(3, entity.getCapsuleType());
        statement.bindString(4, entity.getInputMethod());
        statement.bindString(5, entity.getTriggerSource());
        statement.bindLong(6, entity.getCreatedAt());
        statement.bindLong(7, entity.getUpdatedAt());
        if (entity.getDeletedAt() == null) {
          statement.bindNull(8);
        } else {
          statement.bindLong(8, entity.getDeletedAt());
        }
        statement.bindString(9, entity.getSyncStatus());
        statement.bindString(10, entity.getContentMode());
        if (entity.getVoiceRecordingPath() == null) {
          statement.bindNull(11);
        } else {
          statement.bindString(11, entity.getVoiceRecordingPath());
        }
        final int _tmp = entity.isPinned() ? 1 : 0;
        statement.bindLong(12, _tmp);
        final int _tmp_1 = entity.isFavorite() ? 1 : 0;
        statement.bindLong(13, _tmp_1);
        if (entity.getTags() == null) {
          statement.bindNull(14);
        } else {
          statement.bindString(14, entity.getTags());
        }
        if (entity.getAttributionSource() == null) {
          statement.bindNull(15);
        } else {
          statement.bindString(15, entity.getAttributionSource());
        }
      }
    };
    this.__updateAdapterOfFlashCapsuleEntity = new EntityDeletionOrUpdateAdapter<FlashCapsuleEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "UPDATE OR ABORT `flash_capsules` SET `id` = ?,`content` = ?,`capsuleType` = ?,`inputMethod` = ?,`source` = ?,`createdAt` = ?,`updatedAt` = ?,`deletedAt` = ?,`syncStatus` = ?,`contentMode` = ?,`voiceRecordingPath` = ?,`isPinned` = ?,`isFavorite` = ?,`tags` = ?,`attributionSource` = ? WHERE `id` = ?";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final FlashCapsuleEntity entity) {
        statement.bindString(1, entity.getId());
        statement.bindString(2, entity.getContent());
        statement.bindString(3, entity.getCapsuleType());
        statement.bindString(4, entity.getInputMethod());
        statement.bindString(5, entity.getTriggerSource());
        statement.bindLong(6, entity.getCreatedAt());
        statement.bindLong(7, entity.getUpdatedAt());
        if (entity.getDeletedAt() == null) {
          statement.bindNull(8);
        } else {
          statement.bindLong(8, entity.getDeletedAt());
        }
        statement.bindString(9, entity.getSyncStatus());
        statement.bindString(10, entity.getContentMode());
        if (entity.getVoiceRecordingPath() == null) {
          statement.bindNull(11);
        } else {
          statement.bindString(11, entity.getVoiceRecordingPath());
        }
        final int _tmp = entity.isPinned() ? 1 : 0;
        statement.bindLong(12, _tmp);
        final int _tmp_1 = entity.isFavorite() ? 1 : 0;
        statement.bindLong(13, _tmp_1);
        if (entity.getTags() == null) {
          statement.bindNull(14);
        } else {
          statement.bindString(14, entity.getTags());
        }
        if (entity.getAttributionSource() == null) {
          statement.bindNull(15);
        } else {
          statement.bindString(15, entity.getAttributionSource());
        }
        statement.bindString(16, entity.getId());
      }
    };
    this.__preparedStmtOfUpdateSyncStatusById = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE flash_capsules SET syncStatus = ? WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfUpdateSyncStatusByIdIfUpdatedAt = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "\n"
                + "        UPDATE flash_capsules\n"
                + "        SET syncStatus = ?\n"
                + "        WHERE id = ? AND updatedAt = ?\n"
                + "        ";
        return _query;
      }
    };
    this.__preparedStmtOfRestore = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "\n"
                + "        UPDATE flash_capsules\n"
                + "        SET deletedAt = NULL, updatedAt = ?\n"
                + "        WHERE id = ? AND deletedAt IS NOT NULL\n"
                + "        ";
        return _query;
      }
    };
    this.__preparedStmtOfPurgeSoftDeletedBefore = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM flash_capsules WHERE deletedAt IS NOT NULL AND deletedAt < ?";
        return _query;
      }
    };
    this.__preparedStmtOfSoftDelete = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "\n"
                + "        UPDATE flash_capsules\n"
                + "        SET deletedAt = ?, updatedAt = ?\n"
                + "        WHERE id = ? AND deletedAt IS NULL\n"
                + "        ";
        return _query;
      }
    };
    this.__preparedStmtOfDeleteById = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM flash_capsules WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfUpdateVoiceRecordingPath = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "\n"
                + "        UPDATE flash_capsules\n"
                + "        SET voiceRecordingPath = ?, updatedAt = ?\n"
                + "        WHERE id = ?\n"
                + "        ";
        return _query;
      }
    };
    this.__preparedStmtOfSetPinned = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "\n"
                + "        UPDATE flash_capsules\n"
                + "        SET isPinned = ?, updatedAt = ?\n"
                + "        WHERE id = ?\n"
                + "        ";
        return _query;
      }
    };
    this.__preparedStmtOfSetFavorite = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "\n"
                + "        UPDATE flash_capsules\n"
                + "        SET isFavorite = ?, updatedAt = ?\n"
                + "        WHERE id = ?\n"
                + "        ";
        return _query;
      }
    };
    this.__preparedStmtOfUpdateAttributionSource = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE flash_capsules SET attributionSource = ? WHERE id = ?";
        return _query;
      }
    };
  }

  @Override
  public long insert(final FlashCapsuleEntity entity) {
    __db.assertNotSuspendingTransaction();
    __db.beginTransaction();
    try {
      final long _result = __insertionAdapterOfFlashCapsuleEntity.insertAndReturnId(entity);
      __db.setTransactionSuccessful();
      return _result;
    } finally {
      __db.endTransaction();
    }
  }

  @Override
  public int update(final FlashCapsuleEntity entity) {
    __db.assertNotSuspendingTransaction();
    int _total = 0;
    __db.beginTransaction();
    try {
      _total += __updateAdapterOfFlashCapsuleEntity.handle(entity);
      __db.setTransactionSuccessful();
      return _total;
    } finally {
      __db.endTransaction();
    }
  }

  @Override
  public int updateSyncStatusById(final String id, final String syncStatus) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateSyncStatusById.acquire();
    int _argIndex = 1;
    _stmt.bindString(_argIndex, syncStatus);
    _argIndex = 2;
    _stmt.bindString(_argIndex, id);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfUpdateSyncStatusById.release(_stmt);
    }
  }

  @Override
  public int updateSyncStatusByIdIfUpdatedAt(final String id, final String syncStatus,
      final long expectedUpdatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateSyncStatusByIdIfUpdatedAt.acquire();
    int _argIndex = 1;
    _stmt.bindString(_argIndex, syncStatus);
    _argIndex = 2;
    _stmt.bindString(_argIndex, id);
    _argIndex = 3;
    _stmt.bindLong(_argIndex, expectedUpdatedAt);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfUpdateSyncStatusByIdIfUpdatedAt.release(_stmt);
    }
  }

  @Override
  public int restore(final String id, final long updatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfRestore.acquire();
    int _argIndex = 1;
    _stmt.bindLong(_argIndex, updatedAt);
    _argIndex = 2;
    _stmt.bindString(_argIndex, id);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfRestore.release(_stmt);
    }
  }

  @Override
  public int purgeSoftDeletedBefore(final long cutoffMillis) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfPurgeSoftDeletedBefore.acquire();
    int _argIndex = 1;
    _stmt.bindLong(_argIndex, cutoffMillis);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfPurgeSoftDeletedBefore.release(_stmt);
    }
  }

  @Override
  public int softDelete(final String id, final long deletedAt, final long updatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfSoftDelete.acquire();
    int _argIndex = 1;
    _stmt.bindLong(_argIndex, deletedAt);
    _argIndex = 2;
    _stmt.bindLong(_argIndex, updatedAt);
    _argIndex = 3;
    _stmt.bindString(_argIndex, id);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfSoftDelete.release(_stmt);
    }
  }

  @Override
  public int deleteById(final String id) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfDeleteById.acquire();
    int _argIndex = 1;
    _stmt.bindString(_argIndex, id);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfDeleteById.release(_stmt);
    }
  }

  @Override
  public int updateVoiceRecordingPath(final String id, final String path, final long updatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateVoiceRecordingPath.acquire();
    int _argIndex = 1;
    if (path == null) {
      _stmt.bindNull(_argIndex);
    } else {
      _stmt.bindString(_argIndex, path);
    }
    _argIndex = 2;
    _stmt.bindLong(_argIndex, updatedAt);
    _argIndex = 3;
    _stmt.bindString(_argIndex, id);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfUpdateVoiceRecordingPath.release(_stmt);
    }
  }

  @Override
  public int setPinned(final String id, final boolean pinned, final long updatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfSetPinned.acquire();
    int _argIndex = 1;
    final int _tmp = pinned ? 1 : 0;
    _stmt.bindLong(_argIndex, _tmp);
    _argIndex = 2;
    _stmt.bindLong(_argIndex, updatedAt);
    _argIndex = 3;
    _stmt.bindString(_argIndex, id);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfSetPinned.release(_stmt);
    }
  }

  @Override
  public int setFavorite(final String id, final boolean favorite, final long updatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfSetFavorite.acquire();
    int _argIndex = 1;
    final int _tmp = favorite ? 1 : 0;
    _stmt.bindLong(_argIndex, _tmp);
    _argIndex = 2;
    _stmt.bindLong(_argIndex, updatedAt);
    _argIndex = 3;
    _stmt.bindString(_argIndex, id);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfSetFavorite.release(_stmt);
    }
  }

  @Override
  public int updateAttributionSource(final String id, final String source) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateAttributionSource.acquire();
    int _argIndex = 1;
    if (source == null) {
      _stmt.bindNull(_argIndex);
    } else {
      _stmt.bindString(_argIndex, source);
    }
    _argIndex = 2;
    _stmt.bindString(_argIndex, id);
    try {
      __db.beginTransaction();
      try {
        final int _result = _stmt.executeUpdateDelete();
        __db.setTransactionSuccessful();
        return _result;
      } finally {
        __db.endTransaction();
      }
    } finally {
      __preparedStmtOfUpdateAttributionSource.release(_stmt);
    }
  }

  @Override
  public FlashCapsuleEntity getById(final String id) {
    final String _sql = "SELECT * FROM flash_capsules WHERE id = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, id);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
      final int _cursorIndexOfContent = CursorUtil.getColumnIndexOrThrow(_cursor, "content");
      final int _cursorIndexOfCapsuleType = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleType");
      final int _cursorIndexOfInputMethod = CursorUtil.getColumnIndexOrThrow(_cursor, "inputMethod");
      final int _cursorIndexOfTriggerSource = CursorUtil.getColumnIndexOrThrow(_cursor, "source");
      final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
      final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
      final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
      final int _cursorIndexOfSyncStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "syncStatus");
      final int _cursorIndexOfContentMode = CursorUtil.getColumnIndexOrThrow(_cursor, "contentMode");
      final int _cursorIndexOfVoiceRecordingPath = CursorUtil.getColumnIndexOrThrow(_cursor, "voiceRecordingPath");
      final int _cursorIndexOfIsPinned = CursorUtil.getColumnIndexOrThrow(_cursor, "isPinned");
      final int _cursorIndexOfIsFavorite = CursorUtil.getColumnIndexOrThrow(_cursor, "isFavorite");
      final int _cursorIndexOfTags = CursorUtil.getColumnIndexOrThrow(_cursor, "tags");
      final int _cursorIndexOfAttributionSource = CursorUtil.getColumnIndexOrThrow(_cursor, "attributionSource");
      final FlashCapsuleEntity _result;
      if (_cursor.moveToFirst()) {
        final String _tmpId;
        _tmpId = _cursor.getString(_cursorIndexOfId);
        final String _tmpContent;
        _tmpContent = _cursor.getString(_cursorIndexOfContent);
        final String _tmpCapsuleType;
        _tmpCapsuleType = _cursor.getString(_cursorIndexOfCapsuleType);
        final String _tmpInputMethod;
        _tmpInputMethod = _cursor.getString(_cursorIndexOfInputMethod);
        final String _tmpTriggerSource;
        _tmpTriggerSource = _cursor.getString(_cursorIndexOfTriggerSource);
        final long _tmpCreatedAt;
        _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
        final long _tmpUpdatedAt;
        _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
        final Long _tmpDeletedAt;
        if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
          _tmpDeletedAt = null;
        } else {
          _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
        }
        final String _tmpSyncStatus;
        _tmpSyncStatus = _cursor.getString(_cursorIndexOfSyncStatus);
        final String _tmpContentMode;
        _tmpContentMode = _cursor.getString(_cursorIndexOfContentMode);
        final String _tmpVoiceRecordingPath;
        if (_cursor.isNull(_cursorIndexOfVoiceRecordingPath)) {
          _tmpVoiceRecordingPath = null;
        } else {
          _tmpVoiceRecordingPath = _cursor.getString(_cursorIndexOfVoiceRecordingPath);
        }
        final boolean _tmpIsPinned;
        final int _tmp;
        _tmp = _cursor.getInt(_cursorIndexOfIsPinned);
        _tmpIsPinned = _tmp != 0;
        final boolean _tmpIsFavorite;
        final int _tmp_1;
        _tmp_1 = _cursor.getInt(_cursorIndexOfIsFavorite);
        _tmpIsFavorite = _tmp_1 != 0;
        final String _tmpTags;
        if (_cursor.isNull(_cursorIndexOfTags)) {
          _tmpTags = null;
        } else {
          _tmpTags = _cursor.getString(_cursorIndexOfTags);
        }
        final String _tmpAttributionSource;
        if (_cursor.isNull(_cursorIndexOfAttributionSource)) {
          _tmpAttributionSource = null;
        } else {
          _tmpAttributionSource = _cursor.getString(_cursorIndexOfAttributionSource);
        }
        _result = new FlashCapsuleEntity(_tmpId,_tmpContent,_tmpCapsuleType,_tmpInputMethod,_tmpTriggerSource,_tmpCreatedAt,_tmpUpdatedAt,_tmpDeletedAt,_tmpSyncStatus,_tmpContentMode,_tmpVoiceRecordingPath,_tmpIsPinned,_tmpIsFavorite,_tmpTags,_tmpAttributionSource);
      } else {
        _result = null;
      }
      return _result;
    } finally {
      _cursor.close();
      _statement.release();
    }
  }

  @Override
  public Flow<List<FlashCapsuleEntity>> observeActiveDesc() {
    final String _sql = "\n"
            + "        SELECT * FROM flash_capsules\n"
            + "        WHERE deletedAt IS NULL\n"
            + "        ORDER BY isPinned DESC, createdAt DESC\n"
            + "        ";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"flash_capsules"}, new Callable<List<FlashCapsuleEntity>>() {
      @Override
      @NonNull
      public List<FlashCapsuleEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfContent = CursorUtil.getColumnIndexOrThrow(_cursor, "content");
          final int _cursorIndexOfCapsuleType = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleType");
          final int _cursorIndexOfInputMethod = CursorUtil.getColumnIndexOrThrow(_cursor, "inputMethod");
          final int _cursorIndexOfTriggerSource = CursorUtil.getColumnIndexOrThrow(_cursor, "source");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
          final int _cursorIndexOfSyncStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "syncStatus");
          final int _cursorIndexOfContentMode = CursorUtil.getColumnIndexOrThrow(_cursor, "contentMode");
          final int _cursorIndexOfVoiceRecordingPath = CursorUtil.getColumnIndexOrThrow(_cursor, "voiceRecordingPath");
          final int _cursorIndexOfIsPinned = CursorUtil.getColumnIndexOrThrow(_cursor, "isPinned");
          final int _cursorIndexOfIsFavorite = CursorUtil.getColumnIndexOrThrow(_cursor, "isFavorite");
          final int _cursorIndexOfTags = CursorUtil.getColumnIndexOrThrow(_cursor, "tags");
          final int _cursorIndexOfAttributionSource = CursorUtil.getColumnIndexOrThrow(_cursor, "attributionSource");
          final List<FlashCapsuleEntity> _result = new ArrayList<FlashCapsuleEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final FlashCapsuleEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpContent;
            _tmpContent = _cursor.getString(_cursorIndexOfContent);
            final String _tmpCapsuleType;
            _tmpCapsuleType = _cursor.getString(_cursorIndexOfCapsuleType);
            final String _tmpInputMethod;
            _tmpInputMethod = _cursor.getString(_cursorIndexOfInputMethod);
            final String _tmpTriggerSource;
            _tmpTriggerSource = _cursor.getString(_cursorIndexOfTriggerSource);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            final Long _tmpDeletedAt;
            if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
              _tmpDeletedAt = null;
            } else {
              _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
            }
            final String _tmpSyncStatus;
            _tmpSyncStatus = _cursor.getString(_cursorIndexOfSyncStatus);
            final String _tmpContentMode;
            _tmpContentMode = _cursor.getString(_cursorIndexOfContentMode);
            final String _tmpVoiceRecordingPath;
            if (_cursor.isNull(_cursorIndexOfVoiceRecordingPath)) {
              _tmpVoiceRecordingPath = null;
            } else {
              _tmpVoiceRecordingPath = _cursor.getString(_cursorIndexOfVoiceRecordingPath);
            }
            final boolean _tmpIsPinned;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsPinned);
            _tmpIsPinned = _tmp != 0;
            final boolean _tmpIsFavorite;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfIsFavorite);
            _tmpIsFavorite = _tmp_1 != 0;
            final String _tmpTags;
            if (_cursor.isNull(_cursorIndexOfTags)) {
              _tmpTags = null;
            } else {
              _tmpTags = _cursor.getString(_cursorIndexOfTags);
            }
            final String _tmpAttributionSource;
            if (_cursor.isNull(_cursorIndexOfAttributionSource)) {
              _tmpAttributionSource = null;
            } else {
              _tmpAttributionSource = _cursor.getString(_cursorIndexOfAttributionSource);
            }
            _item = new FlashCapsuleEntity(_tmpId,_tmpContent,_tmpCapsuleType,_tmpInputMethod,_tmpTriggerSource,_tmpCreatedAt,_tmpUpdatedAt,_tmpDeletedAt,_tmpSyncStatus,_tmpContentMode,_tmpVoiceRecordingPath,_tmpIsPinned,_tmpIsFavorite,_tmpTags,_tmpAttributionSource);
            _result.add(_item);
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
  public Flow<List<FlashCapsuleEntity>> observeActiveFavoritesDesc() {
    final String _sql = "\n"
            + "        SELECT * FROM flash_capsules\n"
            + "        WHERE deletedAt IS NULL AND isFavorite = 1\n"
            + "        ORDER BY isPinned DESC, updatedAt DESC\n"
            + "        ";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"flash_capsules"}, new Callable<List<FlashCapsuleEntity>>() {
      @Override
      @NonNull
      public List<FlashCapsuleEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfContent = CursorUtil.getColumnIndexOrThrow(_cursor, "content");
          final int _cursorIndexOfCapsuleType = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleType");
          final int _cursorIndexOfInputMethod = CursorUtil.getColumnIndexOrThrow(_cursor, "inputMethod");
          final int _cursorIndexOfTriggerSource = CursorUtil.getColumnIndexOrThrow(_cursor, "source");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
          final int _cursorIndexOfSyncStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "syncStatus");
          final int _cursorIndexOfContentMode = CursorUtil.getColumnIndexOrThrow(_cursor, "contentMode");
          final int _cursorIndexOfVoiceRecordingPath = CursorUtil.getColumnIndexOrThrow(_cursor, "voiceRecordingPath");
          final int _cursorIndexOfIsPinned = CursorUtil.getColumnIndexOrThrow(_cursor, "isPinned");
          final int _cursorIndexOfIsFavorite = CursorUtil.getColumnIndexOrThrow(_cursor, "isFavorite");
          final int _cursorIndexOfTags = CursorUtil.getColumnIndexOrThrow(_cursor, "tags");
          final int _cursorIndexOfAttributionSource = CursorUtil.getColumnIndexOrThrow(_cursor, "attributionSource");
          final List<FlashCapsuleEntity> _result = new ArrayList<FlashCapsuleEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final FlashCapsuleEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpContent;
            _tmpContent = _cursor.getString(_cursorIndexOfContent);
            final String _tmpCapsuleType;
            _tmpCapsuleType = _cursor.getString(_cursorIndexOfCapsuleType);
            final String _tmpInputMethod;
            _tmpInputMethod = _cursor.getString(_cursorIndexOfInputMethod);
            final String _tmpTriggerSource;
            _tmpTriggerSource = _cursor.getString(_cursorIndexOfTriggerSource);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            final Long _tmpDeletedAt;
            if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
              _tmpDeletedAt = null;
            } else {
              _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
            }
            final String _tmpSyncStatus;
            _tmpSyncStatus = _cursor.getString(_cursorIndexOfSyncStatus);
            final String _tmpContentMode;
            _tmpContentMode = _cursor.getString(_cursorIndexOfContentMode);
            final String _tmpVoiceRecordingPath;
            if (_cursor.isNull(_cursorIndexOfVoiceRecordingPath)) {
              _tmpVoiceRecordingPath = null;
            } else {
              _tmpVoiceRecordingPath = _cursor.getString(_cursorIndexOfVoiceRecordingPath);
            }
            final boolean _tmpIsPinned;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsPinned);
            _tmpIsPinned = _tmp != 0;
            final boolean _tmpIsFavorite;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfIsFavorite);
            _tmpIsFavorite = _tmp_1 != 0;
            final String _tmpTags;
            if (_cursor.isNull(_cursorIndexOfTags)) {
              _tmpTags = null;
            } else {
              _tmpTags = _cursor.getString(_cursorIndexOfTags);
            }
            final String _tmpAttributionSource;
            if (_cursor.isNull(_cursorIndexOfAttributionSource)) {
              _tmpAttributionSource = null;
            } else {
              _tmpAttributionSource = _cursor.getString(_cursorIndexOfAttributionSource);
            }
            _item = new FlashCapsuleEntity(_tmpId,_tmpContent,_tmpCapsuleType,_tmpInputMethod,_tmpTriggerSource,_tmpCreatedAt,_tmpUpdatedAt,_tmpDeletedAt,_tmpSyncStatus,_tmpContentMode,_tmpVoiceRecordingPath,_tmpIsPinned,_tmpIsFavorite,_tmpTags,_tmpAttributionSource);
            _result.add(_item);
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
  public Flow<List<FlashCapsuleEntity>> observeDeletedDesc() {
    final String _sql = "SELECT * FROM flash_capsules WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"flash_capsules"}, new Callable<List<FlashCapsuleEntity>>() {
      @Override
      @NonNull
      public List<FlashCapsuleEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfContent = CursorUtil.getColumnIndexOrThrow(_cursor, "content");
          final int _cursorIndexOfCapsuleType = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleType");
          final int _cursorIndexOfInputMethod = CursorUtil.getColumnIndexOrThrow(_cursor, "inputMethod");
          final int _cursorIndexOfTriggerSource = CursorUtil.getColumnIndexOrThrow(_cursor, "source");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
          final int _cursorIndexOfSyncStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "syncStatus");
          final int _cursorIndexOfContentMode = CursorUtil.getColumnIndexOrThrow(_cursor, "contentMode");
          final int _cursorIndexOfVoiceRecordingPath = CursorUtil.getColumnIndexOrThrow(_cursor, "voiceRecordingPath");
          final int _cursorIndexOfIsPinned = CursorUtil.getColumnIndexOrThrow(_cursor, "isPinned");
          final int _cursorIndexOfIsFavorite = CursorUtil.getColumnIndexOrThrow(_cursor, "isFavorite");
          final int _cursorIndexOfTags = CursorUtil.getColumnIndexOrThrow(_cursor, "tags");
          final int _cursorIndexOfAttributionSource = CursorUtil.getColumnIndexOrThrow(_cursor, "attributionSource");
          final List<FlashCapsuleEntity> _result = new ArrayList<FlashCapsuleEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final FlashCapsuleEntity _item;
            final String _tmpId;
            _tmpId = _cursor.getString(_cursorIndexOfId);
            final String _tmpContent;
            _tmpContent = _cursor.getString(_cursorIndexOfContent);
            final String _tmpCapsuleType;
            _tmpCapsuleType = _cursor.getString(_cursorIndexOfCapsuleType);
            final String _tmpInputMethod;
            _tmpInputMethod = _cursor.getString(_cursorIndexOfInputMethod);
            final String _tmpTriggerSource;
            _tmpTriggerSource = _cursor.getString(_cursorIndexOfTriggerSource);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            final Long _tmpDeletedAt;
            if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
              _tmpDeletedAt = null;
            } else {
              _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
            }
            final String _tmpSyncStatus;
            _tmpSyncStatus = _cursor.getString(_cursorIndexOfSyncStatus);
            final String _tmpContentMode;
            _tmpContentMode = _cursor.getString(_cursorIndexOfContentMode);
            final String _tmpVoiceRecordingPath;
            if (_cursor.isNull(_cursorIndexOfVoiceRecordingPath)) {
              _tmpVoiceRecordingPath = null;
            } else {
              _tmpVoiceRecordingPath = _cursor.getString(_cursorIndexOfVoiceRecordingPath);
            }
            final boolean _tmpIsPinned;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsPinned);
            _tmpIsPinned = _tmp != 0;
            final boolean _tmpIsFavorite;
            final int _tmp_1;
            _tmp_1 = _cursor.getInt(_cursorIndexOfIsFavorite);
            _tmpIsFavorite = _tmp_1 != 0;
            final String _tmpTags;
            if (_cursor.isNull(_cursorIndexOfTags)) {
              _tmpTags = null;
            } else {
              _tmpTags = _cursor.getString(_cursorIndexOfTags);
            }
            final String _tmpAttributionSource;
            if (_cursor.isNull(_cursorIndexOfAttributionSource)) {
              _tmpAttributionSource = null;
            } else {
              _tmpAttributionSource = _cursor.getString(_cursorIndexOfAttributionSource);
            }
            _item = new FlashCapsuleEntity(_tmpId,_tmpContent,_tmpCapsuleType,_tmpInputMethod,_tmpTriggerSource,_tmpCreatedAt,_tmpUpdatedAt,_tmpDeletedAt,_tmpSyncStatus,_tmpContentMode,_tmpVoiceRecordingPath,_tmpIsPinned,_tmpIsFavorite,_tmpTags,_tmpAttributionSource);
            _result.add(_item);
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
  public List<String> listIdsSoftDeletedBefore(final long cutoffMillis) {
    final String _sql = "SELECT id FROM flash_capsules WHERE deletedAt IS NOT NULL AND deletedAt < ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, cutoffMillis);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final List<String> _result = new ArrayList<String>(_cursor.getCount());
      while (_cursor.moveToNext()) {
        final String _item;
        _item = _cursor.getString(0);
        _result.add(_item);
      }
      return _result;
    } finally {
      _cursor.close();
      _statement.release();
    }
  }

  @Override
  public List<FlashCapsuleEntity> listPendingPushNotes(final String noteMode,
      final List<String> pendingStatuses) {
    final StringBuilder _stringBuilder = StringUtil.newStringBuilder();
    _stringBuilder.append("\n");
    _stringBuilder.append("        SELECT * FROM flash_capsules");
    _stringBuilder.append("\n");
    _stringBuilder.append("        WHERE contentMode = ");
    _stringBuilder.append("?");
    _stringBuilder.append("\n");
    _stringBuilder.append("          AND syncStatus IN (");
    final int _inputSize = pendingStatuses.size();
    StringUtil.appendPlaceholders(_stringBuilder, _inputSize);
    _stringBuilder.append(")");
    _stringBuilder.append("\n");
    _stringBuilder.append("        ORDER BY updatedAt ASC");
    _stringBuilder.append("\n");
    _stringBuilder.append("        ");
    final String _sql = _stringBuilder.toString();
    final int _argCount = 1 + _inputSize;
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, _argCount);
    int _argIndex = 1;
    _statement.bindString(_argIndex, noteMode);
    _argIndex = 2;
    for (String _item : pendingStatuses) {
      _statement.bindString(_argIndex, _item);
      _argIndex++;
    }
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
      final int _cursorIndexOfContent = CursorUtil.getColumnIndexOrThrow(_cursor, "content");
      final int _cursorIndexOfCapsuleType = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleType");
      final int _cursorIndexOfInputMethod = CursorUtil.getColumnIndexOrThrow(_cursor, "inputMethod");
      final int _cursorIndexOfTriggerSource = CursorUtil.getColumnIndexOrThrow(_cursor, "source");
      final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
      final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
      final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
      final int _cursorIndexOfSyncStatus = CursorUtil.getColumnIndexOrThrow(_cursor, "syncStatus");
      final int _cursorIndexOfContentMode = CursorUtil.getColumnIndexOrThrow(_cursor, "contentMode");
      final int _cursorIndexOfVoiceRecordingPath = CursorUtil.getColumnIndexOrThrow(_cursor, "voiceRecordingPath");
      final int _cursorIndexOfIsPinned = CursorUtil.getColumnIndexOrThrow(_cursor, "isPinned");
      final int _cursorIndexOfIsFavorite = CursorUtil.getColumnIndexOrThrow(_cursor, "isFavorite");
      final int _cursorIndexOfTags = CursorUtil.getColumnIndexOrThrow(_cursor, "tags");
      final int _cursorIndexOfAttributionSource = CursorUtil.getColumnIndexOrThrow(_cursor, "attributionSource");
      final List<FlashCapsuleEntity> _result = new ArrayList<FlashCapsuleEntity>(_cursor.getCount());
      while (_cursor.moveToNext()) {
        final FlashCapsuleEntity _item_1;
        final String _tmpId;
        _tmpId = _cursor.getString(_cursorIndexOfId);
        final String _tmpContent;
        _tmpContent = _cursor.getString(_cursorIndexOfContent);
        final String _tmpCapsuleType;
        _tmpCapsuleType = _cursor.getString(_cursorIndexOfCapsuleType);
        final String _tmpInputMethod;
        _tmpInputMethod = _cursor.getString(_cursorIndexOfInputMethod);
        final String _tmpTriggerSource;
        _tmpTriggerSource = _cursor.getString(_cursorIndexOfTriggerSource);
        final long _tmpCreatedAt;
        _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
        final long _tmpUpdatedAt;
        _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
        final Long _tmpDeletedAt;
        if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
          _tmpDeletedAt = null;
        } else {
          _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
        }
        final String _tmpSyncStatus;
        _tmpSyncStatus = _cursor.getString(_cursorIndexOfSyncStatus);
        final String _tmpContentMode;
        _tmpContentMode = _cursor.getString(_cursorIndexOfContentMode);
        final String _tmpVoiceRecordingPath;
        if (_cursor.isNull(_cursorIndexOfVoiceRecordingPath)) {
          _tmpVoiceRecordingPath = null;
        } else {
          _tmpVoiceRecordingPath = _cursor.getString(_cursorIndexOfVoiceRecordingPath);
        }
        final boolean _tmpIsPinned;
        final int _tmp;
        _tmp = _cursor.getInt(_cursorIndexOfIsPinned);
        _tmpIsPinned = _tmp != 0;
        final boolean _tmpIsFavorite;
        final int _tmp_1;
        _tmp_1 = _cursor.getInt(_cursorIndexOfIsFavorite);
        _tmpIsFavorite = _tmp_1 != 0;
        final String _tmpTags;
        if (_cursor.isNull(_cursorIndexOfTags)) {
          _tmpTags = null;
        } else {
          _tmpTags = _cursor.getString(_cursorIndexOfTags);
        }
        final String _tmpAttributionSource;
        if (_cursor.isNull(_cursorIndexOfAttributionSource)) {
          _tmpAttributionSource = null;
        } else {
          _tmpAttributionSource = _cursor.getString(_cursorIndexOfAttributionSource);
        }
        _item_1 = new FlashCapsuleEntity(_tmpId,_tmpContent,_tmpCapsuleType,_tmpInputMethod,_tmpTriggerSource,_tmpCreatedAt,_tmpUpdatedAt,_tmpDeletedAt,_tmpSyncStatus,_tmpContentMode,_tmpVoiceRecordingPath,_tmpIsPinned,_tmpIsFavorite,_tmpTags,_tmpAttributionSource);
        _result.add(_item_1);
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
