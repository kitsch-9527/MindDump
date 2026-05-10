package com.minddump.core.di;

import com.minddump.core.data.local.MindDumpDatabase;
import com.minddump.core.data.local.TriggerSettingsDao;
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
public final class DatabaseModule_ProvideTriggerSettingsDaoFactory implements Factory<TriggerSettingsDao> {
  private final Provider<MindDumpDatabase> databaseProvider;

  public DatabaseModule_ProvideTriggerSettingsDaoFactory(
      Provider<MindDumpDatabase> databaseProvider) {
    this.databaseProvider = databaseProvider;
  }

  @Override
  public TriggerSettingsDao get() {
    return provideTriggerSettingsDao(databaseProvider.get());
  }

  public static DatabaseModule_ProvideTriggerSettingsDaoFactory create(
      Provider<MindDumpDatabase> databaseProvider) {
    return new DatabaseModule_ProvideTriggerSettingsDaoFactory(databaseProvider);
  }

  public static TriggerSettingsDao provideTriggerSettingsDao(MindDumpDatabase database) {
    return Preconditions.checkNotNullFromProvides(DatabaseModule.INSTANCE.provideTriggerSettingsDao(database));
  }
}
