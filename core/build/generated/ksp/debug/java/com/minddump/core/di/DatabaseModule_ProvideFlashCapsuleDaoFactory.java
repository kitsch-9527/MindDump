package com.minddump.core.di;

import com.minddump.core.data.local.FlashCapsuleDao;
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
public final class DatabaseModule_ProvideFlashCapsuleDaoFactory implements Factory<FlashCapsuleDao> {
  private final Provider<MindDumpDatabase> databaseProvider;

  public DatabaseModule_ProvideFlashCapsuleDaoFactory(Provider<MindDumpDatabase> databaseProvider) {
    this.databaseProvider = databaseProvider;
  }

  @Override
  public FlashCapsuleDao get() {
    return provideFlashCapsuleDao(databaseProvider.get());
  }

  public static DatabaseModule_ProvideFlashCapsuleDaoFactory create(
      Provider<MindDumpDatabase> databaseProvider) {
    return new DatabaseModule_ProvideFlashCapsuleDaoFactory(databaseProvider);
  }

  public static FlashCapsuleDao provideFlashCapsuleDao(MindDumpDatabase database) {
    return Preconditions.checkNotNullFromProvides(DatabaseModule.INSTANCE.provideFlashCapsuleDao(database));
  }
}
