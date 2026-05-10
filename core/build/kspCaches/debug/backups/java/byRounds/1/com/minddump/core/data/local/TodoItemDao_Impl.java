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
public final class TodoItemDao_Impl implements TodoItemDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<TodoItemEntity> __insertionAdapterOfTodoItemEntity;

  private final SharedSQLiteStatement __preparedStmtOfUpdateDone;

  private final SharedSQLiteStatement __preparedStmtOfDeleteByCapsuleId;

  public TodoItemDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfTodoItemEntity = new EntityInsertionAdapter<TodoItemEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `capsule_todo_items` (`id`,`capsuleId`,`content`,`sortOrder`,`isDone`,`doneAt`,`createdAt`,`updatedAt`) VALUES (nullif(?, 0),?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final TodoItemEntity entity) {
        statement.bindLong(1, entity.getId());
        statement.bindString(2, entity.getCapsuleId());
        statement.bindString(3, entity.getContent());
        statement.bindLong(4, entity.getSortOrder());
        final int _tmp = entity.isDone() ? 1 : 0;
        statement.bindLong(5, _tmp);
        if (entity.getDoneAt() == null) {
          statement.bindNull(6);
        } else {
          statement.bindLong(6, entity.getDoneAt());
        }
        statement.bindLong(7, entity.getCreatedAt());
        statement.bindLong(8, entity.getUpdatedAt());
      }
    };
    this.__preparedStmtOfUpdateDone = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "\n"
                + "        UPDATE capsule_todo_items\n"
                + "        SET isDone = ?, doneAt = ?, updatedAt = ?\n"
                + "        WHERE id = ?\n"
                + "        ";
        return _query;
      }
    };
    this.__preparedStmtOfDeleteByCapsuleId = new SharedSQLiteStatement(__db) {
      @Override
      @NonNull
      public String createQuery() {
        final String _query = "DELETE FROM capsule_todo_items WHERE capsuleId = ?";
        return _query;
      }
    };
  }

  @Override
  public void insertAll(final List<TodoItemEntity> items) {
    __db.assertNotSuspendingTransaction();
    __db.beginTransaction();
    try {
      __insertionAdapterOfTodoItemEntity.insert(items);
      __db.setTransactionSuccessful();
    } finally {
      __db.endTransaction();
    }
  }

  @Override
  public int updateDone(final long id, final boolean isDone, final Long doneAt,
      final long updatedAt) {
    __db.assertNotSuspendingTransaction();
    final SupportSQLiteStatement _stmt = __preparedStmtOfUpdateDone.acquire();
    int _argIndex = 1;
    final int _tmp = isDone ? 1 : 0;
    _stmt.bindLong(_argIndex, _tmp);
    _argIndex = 2;
    if (doneAt == null) {
      _stmt.bindNull(_argIndex);
    } else {
      _stmt.bindLong(_argIndex, doneAt);
    }
    _argIndex = 3;
    _stmt.bindLong(_argIndex, updatedAt);
    _argIndex = 4;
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
      __preparedStmtOfUpdateDone.release(_stmt);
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
  public Flow<List<TodoItemEntity>> observeByCapsuleId(final String capsuleId) {
    final String _sql = "SELECT * FROM capsule_todo_items WHERE capsuleId = ? ORDER BY sortOrder ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, capsuleId);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"capsule_todo_items"}, new Callable<List<TodoItemEntity>>() {
      @Override
      @NonNull
      public List<TodoItemEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfCapsuleId = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleId");
          final int _cursorIndexOfContent = CursorUtil.getColumnIndexOrThrow(_cursor, "content");
          final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
          final int _cursorIndexOfIsDone = CursorUtil.getColumnIndexOrThrow(_cursor, "isDone");
          final int _cursorIndexOfDoneAt = CursorUtil.getColumnIndexOrThrow(_cursor, "doneAt");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final List<TodoItemEntity> _result = new ArrayList<TodoItemEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final TodoItemEntity _item;
            final long _tmpId;
            _tmpId = _cursor.getLong(_cursorIndexOfId);
            final String _tmpCapsuleId;
            _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
            final String _tmpContent;
            _tmpContent = _cursor.getString(_cursorIndexOfContent);
            final int _tmpSortOrder;
            _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
            final boolean _tmpIsDone;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsDone);
            _tmpIsDone = _tmp != 0;
            final Long _tmpDoneAt;
            if (_cursor.isNull(_cursorIndexOfDoneAt)) {
              _tmpDoneAt = null;
            } else {
              _tmpDoneAt = _cursor.getLong(_cursorIndexOfDoneAt);
            }
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            _item = new TodoItemEntity(_tmpId,_tmpCapsuleId,_tmpContent,_tmpSortOrder,_tmpIsDone,_tmpDoneAt,_tmpCreatedAt,_tmpUpdatedAt);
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
  public List<TodoItemEntity> listByCapsuleIdSync(final String capsuleId) {
    final String _sql = "SELECT * FROM capsule_todo_items WHERE capsuleId = ? ORDER BY sortOrder ASC";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, capsuleId);
    __db.assertNotSuspendingTransaction();
    final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
    try {
      final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
      final int _cursorIndexOfCapsuleId = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleId");
      final int _cursorIndexOfContent = CursorUtil.getColumnIndexOrThrow(_cursor, "content");
      final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
      final int _cursorIndexOfIsDone = CursorUtil.getColumnIndexOrThrow(_cursor, "isDone");
      final int _cursorIndexOfDoneAt = CursorUtil.getColumnIndexOrThrow(_cursor, "doneAt");
      final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
      final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
      final List<TodoItemEntity> _result = new ArrayList<TodoItemEntity>(_cursor.getCount());
      while (_cursor.moveToNext()) {
        final TodoItemEntity _item;
        final long _tmpId;
        _tmpId = _cursor.getLong(_cursorIndexOfId);
        final String _tmpCapsuleId;
        _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
        final String _tmpContent;
        _tmpContent = _cursor.getString(_cursorIndexOfContent);
        final int _tmpSortOrder;
        _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
        final boolean _tmpIsDone;
        final int _tmp;
        _tmp = _cursor.getInt(_cursorIndexOfIsDone);
        _tmpIsDone = _tmp != 0;
        final Long _tmpDoneAt;
        if (_cursor.isNull(_cursorIndexOfDoneAt)) {
          _tmpDoneAt = null;
        } else {
          _tmpDoneAt = _cursor.getLong(_cursorIndexOfDoneAt);
        }
        final long _tmpCreatedAt;
        _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
        final long _tmpUpdatedAt;
        _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
        _item = new TodoItemEntity(_tmpId,_tmpCapsuleId,_tmpContent,_tmpSortOrder,_tmpIsDone,_tmpDoneAt,_tmpCreatedAt,_tmpUpdatedAt);
        _result.add(_item);
      }
      return _result;
    } finally {
      _cursor.close();
      _statement.release();
    }
  }

  @Override
  public Flow<List<TodoItemEntity>> observeTodoItemsForActiveTodoCapsules() {
    final String _sql = "\n"
            + "        SELECT t.* FROM capsule_todo_items t\n"
            + "        INNER JOIN flash_capsules c ON c.id = t.capsuleId AND c.deletedAt IS NULL\n"
            + "        WHERE c.contentMode = 'TODO'\n"
            + "        ORDER BY t.capsuleId ASC, t.sortOrder ASC\n"
            + "        ";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"capsule_todo_items",
        "flash_capsules"}, new Callable<List<TodoItemEntity>>() {
      @Override
      @NonNull
      public List<TodoItemEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfId = CursorUtil.getColumnIndexOrThrow(_cursor, "id");
          final int _cursorIndexOfCapsuleId = CursorUtil.getColumnIndexOrThrow(_cursor, "capsuleId");
          final int _cursorIndexOfContent = CursorUtil.getColumnIndexOrThrow(_cursor, "content");
          final int _cursorIndexOfSortOrder = CursorUtil.getColumnIndexOrThrow(_cursor, "sortOrder");
          final int _cursorIndexOfIsDone = CursorUtil.getColumnIndexOrThrow(_cursor, "isDone");
          final int _cursorIndexOfDoneAt = CursorUtil.getColumnIndexOrThrow(_cursor, "doneAt");
          final int _cursorIndexOfCreatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "createdAt");
          final int _cursorIndexOfUpdatedAt = CursorUtil.getColumnIndexOrThrow(_cursor, "updatedAt");
          final List<TodoItemEntity> _result = new ArrayList<TodoItemEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final TodoItemEntity _item;
            final long _tmpId;
            _tmpId = _cursor.getLong(_cursorIndexOfId);
            final String _tmpCapsuleId;
            _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
            final String _tmpContent;
            _tmpContent = _cursor.getString(_cursorIndexOfContent);
            final int _tmpSortOrder;
            _tmpSortOrder = _cursor.getInt(_cursorIndexOfSortOrder);
            final boolean _tmpIsDone;
            final int _tmp;
            _tmp = _cursor.getInt(_cursorIndexOfIsDone);
            _tmpIsDone = _tmp != 0;
            final Long _tmpDoneAt;
            if (_cursor.isNull(_cursorIndexOfDoneAt)) {
              _tmpDoneAt = null;
            } else {
              _tmpDoneAt = _cursor.getLong(_cursorIndexOfDoneAt);
            }
            final long _tmpCreatedAt;
            _tmpCreatedAt = _cursor.getLong(_cursorIndexOfCreatedAt);
            final long _tmpUpdatedAt;
            _tmpUpdatedAt = _cursor.getLong(_cursorIndexOfUpdatedAt);
            _item = new TodoItemEntity(_tmpId,_tmpCapsuleId,_tmpContent,_tmpSortOrder,_tmpIsDone,_tmpDoneAt,_tmpCreatedAt,_tmpUpdatedAt);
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
  public int countByCapsuleId(final String capsuleId) {
    final String _sql = "SELECT COUNT(*) FROM capsule_todo_items WHERE capsuleId = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, capsuleId);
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
  public int countDoneByCapsuleId(final String capsuleId) {
    final String _sql = "SELECT COUNT(*) FROM capsule_todo_items WHERE capsuleId = ? AND isDone = 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, capsuleId);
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
  public Flow<List<TodoProgressRow>> observeTodoProgressAll() {
    final String _sql = "\n"
            + "        SELECT\n"
            + "            capsuleId AS capsuleId,\n"
            + "            COUNT(*) AS totalCount,\n"
            + "            SUM(CASE WHEN isDone = 1 THEN 1 ELSE 0 END) AS completedCount\n"
            + "        FROM capsule_todo_items\n"
            + "        GROUP BY capsuleId\n"
            + "        ";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"capsule_todo_items"}, new Callable<List<TodoProgressRow>>() {
      @Override
      @NonNull
      public List<TodoProgressRow> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfCapsuleId = 0;
          final int _cursorIndexOfTotalCount = 1;
          final int _cursorIndexOfCompletedCount = 2;
          final List<TodoProgressRow> _result = new ArrayList<TodoProgressRow>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final TodoProgressRow _item;
            final String _tmpCapsuleId;
            _tmpCapsuleId = _cursor.getString(_cursorIndexOfCapsuleId);
            final int _tmpTotalCount;
            _tmpTotalCount = _cursor.getInt(_cursorIndexOfTotalCount);
            final int _tmpCompletedCount;
            _tmpCompletedCount = _cursor.getInt(_cursorIndexOfCompletedCount);
            _item = new TodoProgressRow(_tmpCapsuleId,_tmpTotalCount,_tmpCompletedCount);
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
