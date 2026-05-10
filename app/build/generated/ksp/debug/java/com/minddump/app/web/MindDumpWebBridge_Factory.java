package com.minddump.app.web;

import com.minddump.core.data.CapsuleRepository;
import com.minddump.core.settings.TriggerSettingsStore;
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
public final class MindDumpWebBridge_Factory implements Factory<MindDumpWebBridge> {
  private final Provider<CapsuleRepository> capsuleRepositoryProvider;

  private final Provider<TriggerSettingsStore> settingsStoreProvider;

  public MindDumpWebBridge_Factory(Provider<CapsuleRepository> capsuleRepositoryProvider,
      Provider<TriggerSettingsStore> settingsStoreProvider) {
    this.capsuleRepositoryProvider = capsuleRepositoryProvider;
    this.settingsStoreProvider = settingsStoreProvider;
  }

  @Override
  public MindDumpWebBridge get() {
    return newInstance(capsuleRepositoryProvider.get(), settingsStoreProvider.get());
  }

  public static MindDumpWebBridge_Factory create(
      Provider<CapsuleRepository> capsuleRepositoryProvider,
      Provider<TriggerSettingsStore> settingsStoreProvider) {
    return new MindDumpWebBridge_Factory(capsuleRepositoryProvider, settingsStoreProvider);
  }

  public static MindDumpWebBridge newInstance(CapsuleRepository capsuleRepository,
      TriggerSettingsStore settingsStore) {
    return new MindDumpWebBridge(capsuleRepository, settingsStore);
  }
}
