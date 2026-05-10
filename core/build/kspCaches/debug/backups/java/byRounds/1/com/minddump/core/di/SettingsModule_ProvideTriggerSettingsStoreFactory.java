package com.minddump.core.di;

import com.minddump.core.data.local.TriggerSettingsDao;
import com.minddump.core.settings.TriggerSettingsStore;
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
public final class SettingsModule_ProvideTriggerSettingsStoreFactory implements Factory<TriggerSettingsStore> {
  private final Provider<TriggerSettingsDao> daoProvider;

  public SettingsModule_ProvideTriggerSettingsStoreFactory(
      Provider<TriggerSettingsDao> daoProvider) {
    this.daoProvider = daoProvider;
  }

  @Override
  public TriggerSettingsStore get() {
    return provideTriggerSettingsStore(daoProvider.get());
  }

  public static SettingsModule_ProvideTriggerSettingsStoreFactory create(
      Provider<TriggerSettingsDao> daoProvider) {
    return new SettingsModule_ProvideTriggerSettingsStoreFactory(daoProvider);
  }

  public static TriggerSettingsStore provideTriggerSettingsStore(TriggerSettingsDao dao) {
    return Preconditions.checkNotNullFromProvides(SettingsModule.INSTANCE.provideTriggerSettingsStore(dao));
  }
}
