package com.minddump.core.settings;

import androidx.datastore.core.DataStore;
import androidx.datastore.preferences.core.Preferences;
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
  private final Provider<DataStore<Preferences>> dataStoreProvider;

  public TriggerSettingsStore_Factory(Provider<DataStore<Preferences>> dataStoreProvider) {
    this.dataStoreProvider = dataStoreProvider;
  }

  @Override
  public TriggerSettingsStore get() {
    return newInstance(dataStoreProvider.get());
  }

  public static TriggerSettingsStore_Factory create(
      Provider<DataStore<Preferences>> dataStoreProvider) {
    return new TriggerSettingsStore_Factory(dataStoreProvider);
  }

  public static TriggerSettingsStore newInstance(DataStore<Preferences> dataStore) {
    return new TriggerSettingsStore(dataStore);
  }
}
