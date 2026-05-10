package com.minddump.core.settings;

import com.minddump.core.data.local.TriggerSettingsDao;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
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
public final class TriggerSettingsStore_Factory implements Factory<TriggerSettingsStore> {
  private final Provider<TriggerSettingsDao> daoProvider;

  public TriggerSettingsStore_Factory(Provider<TriggerSettingsDao> daoProvider) {
    this.daoProvider = daoProvider;
  }

  @Override
  public TriggerSettingsStore get() {
    return newInstance(daoProvider.get());
  }

  public static TriggerSettingsStore_Factory create(Provider<TriggerSettingsDao> daoProvider) {
    return new TriggerSettingsStore_Factory(daoProvider);
  }

  public static TriggerSettingsStore newInstance(TriggerSettingsDao dao) {
    return new TriggerSettingsStore(dao);
  }
}
