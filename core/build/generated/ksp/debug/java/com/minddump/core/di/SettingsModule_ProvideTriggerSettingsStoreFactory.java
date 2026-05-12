package com.minddump.core.di;

import androidx.datastore.core.DataStore;
import androidx.datastore.preferences.core.Preferences;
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
  private final Provider<DataStore<Preferences>> dataStoreProvider;

  public SettingsModule_ProvideTriggerSettingsStoreFactory(
      Provider<DataStore<Preferences>> dataStoreProvider) {
    this.dataStoreProvider = dataStoreProvider;
  }

  @Override
  public TriggerSettingsStore get() {
    return provideTriggerSettingsStore(dataStoreProvider.get());
  }

  public static SettingsModule_ProvideTriggerSettingsStoreFactory create(
      Provider<DataStore<Preferences>> dataStoreProvider) {
    return new SettingsModule_ProvideTriggerSettingsStoreFactory(dataStoreProvider);
  }

  public static TriggerSettingsStore provideTriggerSettingsStore(DataStore<Preferences> dataStore) {
    return Preconditions.checkNotNullFromProvides(SettingsModule.INSTANCE.provideTriggerSettingsStore(dataStore));
  }
}
