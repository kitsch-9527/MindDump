package com.minddump.core.data.local;

import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.SharedSQLiteStatement;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Integer;
import java.lang.Long;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlinx.coroutines.flow.Flow;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class CapsuleMediaItemDao_Impl implements CapsuleMediaItemDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<CapsuleMediaItemEntity> __insertionAdapterOfCapsuleMediaItemEntity;

  private final SharedSQLiteStatement __preparedStmtOfDeleteByCapsuleId;

  private final SharedSQLiteStatement __preparedStmtOfDeleteById;

  private final SharedSQLiteStatement __preparedStmtOfSoftDeleteById;

  private final SharedSQLiteStatement __preparedStmtOfUpdateRemotePathWithTimestamp;

  private final SharedSQLiteStatement __preparedStmtOfUpdateRemotePath;

  private final SharedSQLiteStatement __preparedStmtOfUpdateDownloadedMedia;

  public CapsuleMediaItemDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfCapsuleMediaItemEntity = new EntityInsertionAdapter<CapsuleMediaItemEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `capsule_media_items` (`id`,`capsuleId`,`uri`,`mimeType`,`width`,`height`,`sizeBytes`,`sortOrder`,`createdAt`,`updatedAt`,`remotePath`,`type`,`deletedAt`) VALUES (nullif(?, 0),?,?,?,?,?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final CapsuleMediaItemEntity entity) {
        statement.bindLong(1, entity.getId());
        statement.bindString(2, entity.getCapsuleId());
        statement.bindString(3, entity.getUri());
        statement.bindString(4, entity.getMimeType());
        if (entity.getWidth() == null) {
          statement.bindNull(5);
        } else {
          statement.bindLong(5, entity.getWidth());
        }
        if (entity.getHeight() == null) {
          statement.bindNull(6);
        } else {
          statement.bindLong(6, entity.getHeight());
        }
        if (entity.getSizeBytes() == null) {
          statement.bindNull(7);
        } else {
          statement.bindLong(7, entity.getSizeBytes());
        }
        statement.bindLong(8, entity.getSortOrder());
        statement.bindLong(9, entity.getCreatedAt());
        statement.bindLong(10, entity.getUpdatedAt());
        if (entity.getRemotePath() == null) {
          statement.bindNull(11);
        } else {
          statement.bindString(11, entity.getRemotePath());
        }
        statement.bindString(12, entity.getType());
        if (entity.getDeletedAt() == null) {
          statement.bindNull(13);
        } else {
          statement.bindLong(13, entity.getDeletedAt());
        }
      }
    };
    this.__preparedStmtOfDeleteByCapsuleId = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM capsule_media_items WHERE capsuleId = ?";
        return _query;
      }
    };
    this.__preparedStmtOfDeleteById = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM capsule_media_items WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfSoftDeleteById = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE capsule_media_items SET deletedAt = ? WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfUpdateRemotePathWithTimestamp = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE capsule_media_items SET remotePath = ?, updatedAt = ? WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfUpdateRemotePath = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "UPDATE capsule_media_items SET remotePath = ? WHERE id = ?";
        return _query;
      }
    };
    this.__preparedStmtOfUpdateDownloadedMedia = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "\n"
                + "        UPDATE capsule_media_items\n"
                + "        SET uri = ?, mimeType = ?, width = ?,\n"
                + "            height = ?, sizeBytes = ?, updatedAt = ?\n"
                + "        WHERE id = ?\n"
                + "        ";
        return _query;
      }
    };
  }

  @Override
  public List<Long> insertAll(final List<CapsuleMediaItemEntity> items) {
    __db.assertNotSuspendingTransaction();
    __db.beginTransaction();
    try {
      final List<Long> _result = __insertionAdapterOfCapsuleMediaItemEntity.insertAndReturnIdsList(items);
      __db.setTransactionSuccessful();
      return _result;
    } finally {
      __db.endTransaction();
    }
  }

  @Override
  public int deleteByCapsuleId(final String capsuleId) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfDeleteByCapsuleId.acquire();
    int _argIndex = 1;
    _stmt.bindString(_argIndex, capsuleId);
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
      __preparedStmtOfDeleteByCapsuleId.release(_stmt);
    }
  }

  @Override
  public int deleteById(final long id) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfDeleteById.acquire();
    int _argIndex = 1;
    _stmt.bindLong(_argIndex, id);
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
  public int softDeleteById(final long id, final long deletedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfSoftDeleteById.acquire();
    int _argIndex = 1;
    _stmt.bindLong(_argIndex, deletedAt);
    _argIndex = 2;
    _stmt.bindLong(_argIndex, id);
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
      __preparedStmtOfSoftDeleteById.release(_stmt);
    }
  }

  @Override
  public int updateRemotePathWithTimestamp(final long id, final String remotePath,
      final long updatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateRemotePathWithTimestamp.acquire();
    int _argIndex = 1;
    _stmt.bindString(_argIndex, remotePath);
    _argIndex = 2;
    _stmt.bindLong(_argIndex, updatedAt);
    _argIndex = 3;
    _stmt.bindLong(_argIndex, id);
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
      __preparedStmtOfUpdateRemotePathWithTimestamp.release(_stmt);
    }
  }

  @Override
  public int updateRemotePath(final long id, final String remotePath) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateRemotePath.acquire();
    int _argIndex = 1;
    _stmt.bindString(_argIndex, remotePath);
    _argIndex = 2;
    _stmt.bindLong(_argIndex, id);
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
      __preparedStmtOfUpdateRemotePath.release(_stmt);
    }
  }

  @Override
  public int updateDownloadedMedia(final long id, final String uri, final String mimeType,
      final Integer width, final Integer height, final Long sizeBytes, final long updatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateDownloadedMedia.acquire();
    int _argIndex = 1;
    _stmt.bindString(_argIndex, uri);
    _argIndex = 2;
    _stmt.bindString(_argIndex, mimeType);
    _argIndex = 3;
    if (width == null) {
      _stmt.bindNull(_argIndex);
    } else {
      _stmt.bindLong(_argIndex, width);
    }
    _argIndex = 4;
    if (height == null) {
      _stmt.bindNull(_argIndex);
    } else {
      _stmt.bindLong(_argIndex, height);
    }
    _argIndex = 5;
    if (sizeBytes == null) {
      _stmt.bindNull(_argIndex);
    } else {
      _stmt.bindLong(_argIndex, sizeBytes);
    }
    _argIndex = 6;
    _stmt.bindLong(_argIndex, updatedAt);
    _argIndex = 7;
    _stmt.bindLong(_argIndex, id);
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
      __preparedStmtOfUpdateDownloadedMedia.release(_stmt);
    }
  }

  @Override
  public Flow<List<CapsuleMediaItemEntity>> observeByCapsuleId(final String capsuleId) {
    final String _sql = "SELECT * FROM capsule_media_items WHERE capsuleId = ? ORDER BY sortOrder ASC, id ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, capsuleId);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"capsule_media_items"}, new Callable<List<CapsuleMediaItemEntity>>() {
      @Override
      @NonNull
      public List<CapsuleMediaItemEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfCapsuleId = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleId");
          final int _cursorIndexOfUri = CursorUtil.getColumnIndexOrThrow(_cursor, "uri");
          final int _cursorIndexOfMimeType = CursorUtil.getColumnIndexOrThrow(_cursor, "mimeType");
          final int _cursorIndexOfWidth = CursorUtil.getColumnIndexOrThrow(_cursor, "width");
          final int _cursorIndexOfHeight = CursorUtil.getColumnIndexOrThrow(_cursor, "height");
          final int _cursorIndexOfSizeBytes = CursorUtil.getColumnIndexOrThrow(_cursor, "sizeBytes");
          final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final int _cursorIndexOfRemotePath = CursorUtil.getColumnIndexOrThrow(_cursor, "remotePath");
          final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
          final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
          final List<CapsuleMediaItemEntity> _result = new ArrayList<CapsuleMediaItemEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final CapsuleMediaItemEntity _item;
            final long _tmpId;
            _tmpId = _cursor.getLong(_cursorIndexOfId);
            final String _tmpCapsuleId;
            _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
            final String _tmpUri;
            _tmpUri = _cursor.getString(_cursorIndexOfUri);
            final String _tmpMimeType;
            _tmpMimeType = _cursor.getString(_cursorIndexOfMimeType);
            final Integer _tmpWidth;
            if (_cursor.isNull(_cursorIndexOfWidth)) {
              _tmpWidth = null;
            } else {
              _tmpWidth = _cursor.getInt(_cursorIndexOfWidth);
            }
            final Integer _tmpHeight;
            if (_cursor.isNull(_cursorIndexOfHeight)) {
              _tmpHeight = null;
            } else {
              _tmpHeight = _cursor.getInt(_cursorIndexOfHeight);
            }
            final Long _tmpSizeBytes;
            if (_cursor.isNull(_cursorIndexOfSizeBytes)) {
              _tmpSizeBytes = null;
            } else {
              _tmpSizeBytes = _cursor.getLong(_cursorIndexOfSizeBytes);
            }
            final int _tmpSortOrder;
            _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            final String _tmpRemotePath;
            if (_cursor.isNull(_cursorIndexOfRemotePath)) {
              _tmpRemotePath = null;
            } else {
              _tmpRemotePath = _cursor.getString(_cursorIndexOfRemotePath);
            }
            final String _tmpType;
            _tmpType = _cursor.getString(_cursorIndexOfType);
            final Long _tmpDeletedAt;
            if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
              _tmpDeletedAt = null;
            } else {
              _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
            }
            _item = new CapsuleMediaItemEntity(_tmpId,_tmpCapsuleId,_tmpUri,_tmpMimeType,_tmpWidth,_tmpHeight,_tmpSizeBytes,_tmpSortOrder,_tmpCreatedAt,_tmpUpdatedAt,_tmpRemotePath,_tmpType,_tmpDeletedAt);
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
  public List<CapsuleMediaItemEntity> listByCapsuleIdSync(final String capsuleId) {
    final String _sql = "SELECT * FROM capsule_media_items WHERE capsuleId = ? ORDER BY sortOrder ASC, id ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, capsuleId);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
      final int _cursorIndexOfCapsuleId = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleId");
      final int _cursorIndexOfUri = CursorUtil.getColumnIndexOrThrow(_cursor, "uri");
      final int _cursorIndexOfMimeType = CursorUtil.getColumnIndexOrThrow(_cursor, "mimeType");
      final int _cursorIndexOfWidth = CursorUtil.getColumnIndexOrThrow(_cursor, "width");
      final int _cursorIndexOfHeight = CursorUtil.getColumnIndexOrThrow(_cursor, "height");
      final int _cursorIndexOfSizeBytes = CursorUtil.getColumnIndexOrThrow(_cursor, "sizeBytes");
      final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
      final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
      final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
      final int _cursorIndexOfRemotePath = CursorUtil.getColumnIndexOrThrow(_cursor, "remotePath");
      final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
      final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
      final List<CapsuleMediaItemEntity> _result = new ArrayList<CapsuleMediaItemEntity>(_cursor.getCount());
      while (_cursor.moveToNext()) {
        final CapsuleMediaItemEntity _item;
        final long _tmpId;
        _tmpId = _cursor.getLong(_cursorIndexOfId);
        final String _tmpCapsuleId;
        _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
        final String _tmpUri;
        _tmpUri = _cursor.getString(_cursorIndexOfUri);
        final String _tmpMimeType;
        _tmpMimeType = _cursor.getString(_cursorIndexOfMimeType);
        final Integer _tmpWidth;
        if (_cursor.isNull(_cursorIndexOfWidth)) {
          _tmpWidth = null;
        } else {
          _tmpWidth = _cursor.getInt(_cursorIndexOfWidth);
        }
        final Integer _tmpHeight;
        if (_cursor.isNull(_cursorIndexOfHeight)) {
          _tmpHeight = null;
        } else {
          _tmpHeight = _cursor.getInt(_cursorIndexOfHeight);
        }
        final Long _tmpSizeBytes;
        if (_cursor.isNull(_cursorIndexOfSizeBytes)) {
          _tmpSizeBytes = null;
        } else {
          _tmpSizeBytes = _cursor.getLong(_cursorIndexOfSizeBytes);
        }
        final int _tmpSortOrder;
        _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
        final long _tmpCreatedAt;
        _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
        final long _tmpUpdatedAt;
        _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
        final String _tmpRemotePath;
        if (_cursor.isNull(_cursorIndexOfRemotePath)) {
          _tmpRemotePath = null;
        } else {
          _tmpRemotePath = _cursor.getString(_cursorIndexOfRemotePath);
        }
        final String _tmpType;
        _tmpType = _cursor.getString(_cursorIndexOfType);
        final Long _tmpDeletedAt;
        if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
          _tmpDeletedAt = null;
        } else {
          _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
        }
        _item = new CapsuleMediaItemEntity(_tmpId,_tmpCapsuleId,_tmpUri,_tmpMimeType,_tmpWidth,_tmpHeight,_tmpSizeBytes,_tmpSortOrder,_tmpCreatedAt,_tmpUpdatedAt,_tmpRemotePath,_tmpType,_tmpDeletedAt);
        _result.add(_item);
      }
      return _result;
    } finally {
      _cursor.close();
      _statement.release();
    }
  }

  @Override
  public CapsuleMediaItemEntity getById(final long id) {
    final String _sql = "SELECT * FROM capsule_media_items WHERE id = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, id);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
      final int _cursorIndexOfCapsuleId = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleId");
      final int _cursorIndexOfUri = CursorUtil.getColumnIndexOrThrow(_cursor, "uri");
      final int _cursorIndexOfMimeType = CursorUtil.getColumnIndexOrThrow(_cursor, "mimeType");
      final int _cursorIndexOfWidth = CursorUtil.getColumnIndexOrThrow(_cursor, "width");
      final int _cursorIndexOfHeight = CursorUtil.getColumnIndexOrThrow(_cursor, "height");
      final int _cursorIndexOfSizeBytes = CursorUtil.getColumnIndexOrThrow(_cursor, "sizeBytes");
      final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
      final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
      final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
      final int _cursorIndexOfRemotePath = CursorUtil.getColumnIndexOrThrow(_cursor, "remotePath");
      final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
      final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
      final CapsuleMediaItemEntity _result;
      if (_cursor.moveToFirst()) {
        final long _tmpId;
        _tmpId = _cursor.getLong(_cursorIndexOfId);
        final String _tmpCapsuleId;
        _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
        final String _tmpUri;
        _tmpUri = _cursor.getString(_cursorIndexOfUri);
        final String _tmpMimeType;
        _tmpMimeType = _cursor.getString(_cursorIndexOfMimeType);
        final Integer _tmpWidth;
        if (_cursor.isNull(_cursorIndexOfWidth)) {
          _tmpWidth = null;
        } else {
          _tmpWidth = _cursor.getInt(_cursorIndexOfWidth);
        }
        final Integer _tmpHeight;
        if (_cursor.isNull(_cursorIndexOfHeight)) {
          _tmpHeight = null;
        } else {
          _tmpHeight = _cursor.getInt(_cursorIndexOfHeight);
        }
        final Long _tmpSizeBytes;
        if (_cursor.isNull(_cursorIndexOfSizeBytes)) {
          _tmpSizeBytes = null;
        } else {
          _tmpSizeBytes = _cursor.getLong(_cursorIndexOfSizeBytes);
        }
        final int _tmpSortOrder;
        _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
        final long _tmpCreatedAt;
        _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
        final long _tmpUpdatedAt;
        _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
        final String _tmpRemotePath;
        if (_cursor.isNull(_cursorIndexOfRemotePath)) {
          _tmpRemotePath = null;
        } else {
          _tmpRemotePath = _cursor.getString(_cursorIndexOfRemotePath);
        }
        final String _tmpType;
        _tmpType = _cursor.getString(_cursorIndexOfType);
        final Long _tmpDeletedAt;
        if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
          _tmpDeletedAt = null;
        } else {
          _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
        }
        _result = new CapsuleMediaItemEntity(_tmpId,_tmpCapsuleId,_tmpUri,_tmpMimeType,_tmpWidth,_tmpHeight,_tmpSizeBytes,_tmpSortOrder,_tmpCreatedAt,_tmpUpdatedAt,_tmpRemotePath,_tmpType,_tmpDeletedAt);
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
  public int countByUri(final String uri) {
    final String _sql = "SELECT COUNT(*) FROM capsule_media_items WHERE uri = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, uri);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _result;
      if (_cursor.moveToFirst()) {
        _result = _cursor.getInt(0);
      } else {
        _result = 0;
      }
      return _result;
    } finally {
      _cursor.close();
      _statement.release();
    }
  }

  @Override
  public List<CapsuleMediaItemEntity> listAllWithRemotePath() {
    final String _sql = "SELECT * FROM capsule_media_items WHERE remotePath IS NOT NULL";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
      final int _cursorIndexOfCapsuleId = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleId");
      final int _cursorIndexOfUri = CursorUtil.getColumnIndexOrThrow(_cursor, "uri");
      final int _cursorIndexOfMimeType = CursorUtil.getColumnIndexOrThrow(_cursor, "mimeType");
      final int _cursorIndexOfWidth = CursorUtil.getColumnIndexOrThrow(_cursor, "width");
      final int _cursorIndexOfHeight = CursorUtil.getColumnIndexOrThrow(_cursor, "height");
      final int _cursorIndexOfSizeBytes = CursorUtil.getColumnIndexOrThrow(_cursor, "sizeBytes");
      final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
      final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
      final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
      final int _cursorIndexOfRemotePath = CursorUtil.getColumnIndexOrThrow(_cursor, "remotePath");
      final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
      final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
      final List<CapsuleMediaItemEntity> _result = new ArrayList<CapsuleMediaItemEntity>(_cursor.getCount());
      while (_cursor.moveToNext()) {
        final CapsuleMediaItemEntity _item;
        final long _tmpId;
        _tmpId = _cursor.getLong(_cursorIndexOfId);
        final String _tmpCapsuleId;
        _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
        final String _tmpUri;
        _tmpUri = _cursor.getString(_cursorIndexOfUri);
        final String _tmpMimeType;
        _tmpMimeType = _cursor.getString(_cursorIndexOfMimeType);
        final Integer _tmpWidth;
        if (_cursor.isNull(_cursorIndexOfWidth)) {
          _tmpWidth = null;
        } else {
          _tmpWidth = _cursor.getInt(_cursorIndexOfWidth);
        }
        final Integer _tmpHeight;
        if (_cursor.isNull(_cursorIndexOfHeight)) {
          _tmpHeight = null;
        } else {
          _tmpHeight = _cursor.getInt(_cursorIndexOfHeight);
        }
        final Long _tmpSizeBytes;
        if (_cursor.isNull(_cursorIndexOfSizeBytes)) {
          _tmpSizeBytes = null;
        } else {
          _tmpSizeBytes = _cursor.getLong(_cursorIndexOfSizeBytes);
        }
        final int _tmpSortOrder;
        _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
        final long _tmpCreatedAt;
        _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
        final long _tmpUpdatedAt;
        _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
        final String _tmpRemotePath;
        if (_cursor.isNull(_cursorIndexOfRemotePath)) {
          _tmpRemotePath = null;
        } else {
          _tmpRemotePath = _cursor.getString(_cursorIndexOfRemotePath);
        }
        final String _tmpType;
        _tmpType = _cursor.getString(_cursorIndexOfType);
        final Long _tmpDeletedAt;
        if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
          _tmpDeletedAt = null;
        } else {
          _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
        }
        _item = new CapsuleMediaItemEntity(_tmpId,_tmpCapsuleId,_tmpUri,_tmpMimeType,_tmpWidth,_tmpHeight,_tmpSizeBytes,_tmpSortOrder,_tmpCreatedAt,_tmpUpdatedAt,_tmpRemotePath,_tmpType,_tmpDeletedAt);
        _result.add(_item);
      }
      return _result;
    } finally {
      _cursor.close();
      _statement.release();
    }
  }

  @Override
  public CapsuleMediaItemEntity getByRemotePath(final String capsuleId, final String remotePath) {
    final String _sql = "SELECT * FROM capsule_media_items WHERE remotePath = ? AND capsuleId = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 2);
    int _argIndex = 1;
    _statement.bindString(_argIndex, remotePath);
    _argIndex = 2;
    _statement.bindString(_argIndex, capsuleId);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
      final int _cursorIndexOfCapsuleId = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleId");
      final int _cursorIndexOfUri = CursorUtil.getColumnIndexOrThrow(_cursor, "uri");
      final int _cursorIndexOfMimeType = CursorUtil.getColumnIndexOrThrow(_cursor, "mimeType");
      final int _cursorIndexOfWidth = CursorUtil.getColumnIndexOrThrow(_cursor, "width");
      final int _cursorIndexOfHeight = CursorUtil.getColumnIndexOrThrow(_cursor, "height");
      final int _cursorIndexOfSizeBytes = CursorUtil.getColumnIndexOrThrow(_cursor, "sizeBytes");
      final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
      final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
      final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
      final int _cursorIndexOfRemotePath = CursorUtil.getColumnIndexOrThrow(_cursor, "remotePath");
      final int _cursorIndexOfType = CursorUtil.getColumnIndexOrThrow(_cursor, "type");
      final int _cursorIndexOfDeletedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "deletedAt");
      final CapsuleMediaItemEntity _result;
      if (_cursor.moveToFirst()) {
        final long _tmpId;
        _tmpId = _cursor.getLong(_cursorIndexOfId);
        final String _tmpCapsuleId;
        _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
        final String _tmpUri;
        _tmpUri = _cursor.getString(_cursorIndexOfUri);
        final String _tmpMimeType;
        _tmpMimeType = _cursor.getString(_cursorIndexOfMimeType);
        final Integer _tmpWidth;
        if (_cursor.isNull(_cursorIndexOfWidth)) {
          _tmpWidth = null;
        } else {
          _tmpWidth = _cursor.getInt(_cursorIndexOfWidth);
        }
        final Integer _tmpHeight;
        if (_cursor.isNull(_cursorIndexOfHeight)) {
          _tmpHeight = null;
        } else {
          _tmpHeight = _cursor.getInt(_cursorIndexOfHeight);
        }
        final Long _tmpSizeBytes;
        if (_cursor.isNull(_cursorIndexOfSizeBytes)) {
          _tmpSizeBytes = null;
        } else {
          _tmpSizeBytes = _cursor.getLong(_cursorIndexOfSizeBytes);
        }
        final int _tmpSortOrder;
        _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
        final long _tmpCreatedAt;
        _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
        final long _tmpUpdatedAt;
        _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
        final String _tmpRemotePath;
        if (_cursor.isNull(_cursorIndexOfRemotePath)) {
          _tmpRemotePath = null;
        } else {
          _tmpRemotePath = _cursor.getString(_cursorIndexOfRemotePath);
        }
        final String _tmpType;
        _tmpType = _cursor.getString(_cursorIndexOfType);
        final Long _tmpDeletedAt;
        if (_cursor.isNull(_cursorIndexOfDeletedAt)) {
          _tmpDeletedAt = null;
        } else {
          _tmpDeletedAt = _cursor.getLong(_cursorIndexOfDeletedAt);
        }
        _result = new CapsuleMediaItemEntity(_tmpId,_tmpCapsuleId,_tmpUri,_tmpMimeType,_tmpWidth,_tmpHeight,_tmpSizeBytes,_tmpSortOrder,_tmpCreatedAt,_tmpUpdatedAt,_tmpRemotePath,_tmpType,_tmpDeletedAt);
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
  public Flow<List<CapsuleFirstMediaRow>> observeFirstMediaForActiveCapsules() {
    final String _sql = "\n"
            + "        SELECT m.capsuleId AS capsuleId, m.uri AS uri, m.remotePath AS remotePath\n"
            + "        FROM capsule_media_items m\n"
            + "        INNER JOIN flash_capsules c ON c.id = m.capsuleId\n"
            + "        WHERE c.deletedAt IS NULL\n"
            + "          AND m.sortOrder = (\n"
            + "            SELECT MIN(m2.sortOrder)\n"
            + "            FROM capsule_media_items m2\n"
            + "            WHERE m2.capsuleId = m.capsuleId\n"
            + "          )\n"
            + "        ";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"capsule_media_items",
        "flash_capsules"}, new Callable<List<CapsuleFirstMediaRow>>() {
      @Override
      @NonNull
      public List<CapsuleFirstMediaRow> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfCapsuleId = 0;
          final int _cursorIndexOfUri = 1;
          final int _cursorIndexOfRemotePath = 2;
          final List<CapsuleFirstMediaRow> _result = new ArrayList<CapsuleFirstMediaRow>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final CapsuleFirstMediaRow _item;
            final String _tmpCapsuleId;
            _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
            final String _tmpUri;
            _tmpUri = _cursor.getString(_cursorIndexOfUri);
            final String _tmpRemotePath;
            if (_cursor.isNull(_cursorIndexOfRemotePath)) {
              _tmpRemotePath = null;
            } else {
              _tmpRemotePath = _cursor.getString(_cursorIndexOfRemotePath);
            }
            _item = new CapsuleFirstMediaRow(_tmpCapsuleId,_tmpUri,_tmpRemotePath);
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
  public Flow<List<CapsuleActiveMediaRow>> observeMediaForActiveCapsules() {
    final String _sql = "\n"
            + "        SELECT m.capsuleId AS capsuleId, m.id AS mediaId, m.uri AS uri, m.mimeType AS mimeType,\n"
            + "               m.remotePath AS remotePath\n"
            + "        FROM capsule_media_items m\n"
            + "        INNER JOIN flash_capsules c ON c.id = m.capsuleId\n"
            + "        WHERE c.deletedAt IS NULL\n"
            + "        ORDER BY m.capsuleId ASC, m.sortOrder ASC, m.id ASC\n"
            + "        ";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"capsule_media_items",
        "flash_capsules"}, new Callable<List<CapsuleActiveMediaRow>>() {
      @Override
      @NonNull
      public List<CapsuleActiveMediaRow> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfCapsuleId = 0;
          final int _cursorIndexOfMediaId = 1;
          final int _cursorIndexOfUri = 2;
          final int _cursorIndexOfMimeType = 3;
          final int _cursorIndexOfRemotePath = 4;
          final List<CapsuleActiveMediaRow> _result = new ArrayList<CapsuleActiveMediaRow>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final CapsuleActiveMediaRow _item;
            final String _tmpCapsuleId;
            _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
            final long _tmpMediaId;
            _tmpMediaId = _cursor.getLong(_cursorIndexOfMediaId);
            final String _tmpUri;
            _tmpUri = _cursor.getString(_cursorIndexOfUri);
            final String _tmpMimeType;
            _tmpMimeType = _cursor.getString(_cursorIndexOfMimeType);
            final String _tmpRemotePath;
            if (_cursor.isNull(_cursorIndexOfRemotePath)) {
              _tmpRemotePath = null;
            } else {
              _tmpRemotePath = _cursor.getString(_cursorIndexOfRemotePath);
            }
            _item = new CapsuleActiveMediaRow(_tmpCapsuleId,_tmpMediaId,_tmpUri,_tmpMimeType,_tmpRemotePath);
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

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
