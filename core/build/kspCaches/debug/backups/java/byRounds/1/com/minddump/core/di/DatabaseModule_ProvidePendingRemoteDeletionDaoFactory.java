package com.minddump.core.di;

import com.minddump.core.data.local.MindDumpDatabase;
import com.minddump.core.data.local.PendingRemoteDeletionDao;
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
public final class DatabaseModule_ProvidePendingRemoteDeletionDaoFactory implements Factory<PendingRemoteDeletionDao> {
  private final Provider<MindDumpDatabase> databaseProvider;

  public DatabaseModule_ProvidePendingRemoteDeletionDaoFactory(
      Provider<MindDumpDatabase> databaseProvider) {
    this.databaseProvider = databaseProvider;
  }

  @Override
  public PendingRemoteDeletionDao get() {
    return providePendingRemoteDeletionDao(databaseProvider.get());
  }

  public static DatabaseModule_ProvidePendingRemoteDeletionDaoFactory create(
      Provider<MindDumpDatabase> databaseProvider) {
    return new DatabaseModule_ProvidePendingRemoteDeletionDaoFactory(databaseProvider);
  }

  public static PendingRemoteDeletionDao providePendingRemoteDeletionDao(
      MindDumpDatabase database) {
    return Preconditions.checkNotNullFromProvides(DatabaseModule.INSTANCE.providePendingRemoteDeletionDao(database));
  }
}
