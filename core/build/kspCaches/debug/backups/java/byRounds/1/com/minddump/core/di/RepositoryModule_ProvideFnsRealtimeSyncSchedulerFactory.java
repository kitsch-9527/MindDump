package com.minddump.core.di;

import com.minddump.core.settings.TriggerSettingsStore;
import com.minddump.core.sync.core.FnsRealtimeSyncScheduler;
import com.minddump.core.sync.core.FnsSyncOrchestrator;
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
public final class RepositoryModule_ProvideFnsRealtimeSyncSchedulerFactory implements Factory<FnsRealtimeSyncScheduler> {
  private final Provider<TriggerSettingsStore> settingsStoreProvider;

  private final Provider<FnsSyncOrchestrator> orchestratorProvider;

  public RepositoryModule_ProvideFnsRealtimeSyncSchedulerFactory(
      Provider<TriggerSettingsStore> settingsStoreProvider,
      Provider<FnsSyncOrchestrator> orchestratorProvider) {
    this.settingsStoreProvider = settingsStoreProvider;
    this.orchestratorProvider = orchestratorProvider;
  }

  @Override
  public FnsRealtimeSyncScheduler get() {
    return provideFnsRealtimeSyncScheduler(settingsStoreProvider.get(), orchestratorProvider.get());
  }

  public static RepositoryModule_ProvideFnsRealtimeSyncSchedulerFactory create(
      Provider<TriggerSettingsStore> settingsStoreProvider,
      Provider<FnsSyncOrchestrator> orchestratorProvider) {
    return new RepositoryModule_ProvideFnsRealtimeSyncSchedulerFactory(settingsStoreProvider, orchestratorProvider);
  }

  public static FnsRealtimeSyncScheduler provideFnsRealtimeSyncScheduler(
      TriggerSettingsStore settingsStore, FnsSyncOrchestrator orchestrator) {
    return Preconditions.checkNotNullFromProvides(RepositoryModule.INSTANCE.provideFnsRealtimeSyncScheduler(settingsStore, orchestrator));
  }
}
