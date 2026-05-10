package com.minddump.core.di;

import com.minddump.core.data.local.CapsuleMediaItemDao;
import com.minddump.core.data.local.MindDumpDatabase;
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
public final class DatabaseModule_ProvideCapsuleMediaItemDaoFactory implements Factory<CapsuleMediaItemDao> {
  private final Provider<MindDumpDatabase> databaseProvider;

  public DatabaseModule_ProvideCapsuleMediaItemDaoFactory(
      Provider<MindDumpDatabase> databaseProvider) {
    this.databaseProvider = databaseProvider;
  }

  @Override
  public CapsuleMediaItemDao get() {
    return provideCapsuleMediaItemDao(databaseProvider.get());
  }

  public static DatabaseModule_ProvideCapsuleMediaItemDaoFactory create(
      Provider<MindDumpDatabase> databaseProvider) {
    return new DatabaseModule_ProvideCapsuleMediaItemDaoFactory(databaseProvider);
  }

  public static CapsuleMediaItemDao provideCapsuleMediaItemDao(MindDumpDatabase database) {
    return Preconditions.checkNotNullFromProvides(DatabaseModule.INSTANCE.provideCapsuleMediaItemDao(database));
  }
}
