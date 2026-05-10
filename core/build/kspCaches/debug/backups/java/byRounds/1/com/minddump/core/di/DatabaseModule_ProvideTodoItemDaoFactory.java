package com.minddump.core.di;

import com.minddump.core.data.local.MindDumpDatabase;
import com.minddump.core.data.local.TodoItemDao;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
@QualifierMetadata
@DaggerGenerated
@Generated(
    value = "dagger.internal.codegen.ComponentProcessor",
    comments = "https://dagger.dev"
)
@SuppressWarnings({
    "unchecked",
    "rawtypes",
    "KotlinInternal",
    "KotlinInternalInJava",
    "cast",
    "deprecation",
    "nullness:initialization.field.uninitialized"
})
public final class DatabaseModule_ProvideTodoItemDaoFactory implements Factory<TodoItemDao> {
  private final Provider<MindDumpDatabase> databaseProvider;

  public DatabaseModule_ProvideTodoItemDaoFactory(Provider<MindDumpDatabase> databaseProvider) {
    this.databaseProvider = databaseProvider;
  }

  @Override
  public TodoItemDao get() {
    return provideTodoItemDao(databaseProvider.get());
  }

  public static DatabaseModule_ProvideTodoItemDaoFactory create(
      Provider<MindDumpDatabase> databaseProvider) {
    return new DatabaseModule_ProvideTodoItemDaoFactory(databaseProvider);
  }

  public static TodoItemDao provideTodoItemDao(MindDumpDatabase database) {
    return Preconditions.checkNotNullFromProvides(DatabaseModule.INSTANCE.provideTodoItemDao(database));
  }
}
