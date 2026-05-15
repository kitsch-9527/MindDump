package com.minddump.core.di;

import android.content.Context;
import com.minddump.core.data.CapsuleRepository;
import com.minddump.core.settings.TriggerSettingsStore;
import com.minddump.core.sync.core.FnsFileSyncCursorStore;
import com.minddump.core.sync.core.FnsNoteSyncCursorStore;
import com.minddump.core.sync.core.FnsSyncOrchestrator;
import com.minddump.core.sync.ws.FnsWebSocketTransport;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata("javax.inject.Singleton")
@QualifierMetadata("dagger.hilt.android.qualifiers.ApplicationContext")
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
public final class RepositoryModule_ProvideFnsSyncOrchestratorFactory implements Factory<FnsSyncOrchestrator> {
  private final Provider<TriggerSettingsStore> settingsStoreProvider;

  private final Provider<CapsuleRepository> capsuleRepositoryProvider;

  private final Provider<FnsWebSocketTransport> wsTransportProvider;

  private final Provider<FnsNoteSyncCursorStore> noteSyncCursorStoreProvider;

  private final Provider<FnsFileSyncCursorStore> fileSyncCursorStoreProvider;

  private final Provider<Context> ctxProvider;

  public RepositoryModule_ProvideFnsSyncOrchestratorFactory(
      Provider<TriggerSettingsStore> settingsStoreProvider,
      Provider<CapsuleRepository> capsuleRepositoryProvider,
      Provider<FnsWebSocketTransport> wsTransportProvider,
      Provider<FnsNoteSyncCursorStore> noteSyncCursorStoreProvider,
      Provider<FnsFileSyncCursorStore> fileSyncCursorStoreProvider, Provider<Context> ctxProvider) {
    this.settingsStoreProvider = settingsStoreProvider;
    this.capsuleRepositoryProvider = capsuleRepositoryProvider;
    this.wsTransportProvider = wsTransportProvider;
    this.noteSyncCursorStoreProvider = noteSyncCursorStoreProvider;
    this.fileSyncCursorStoreProvider = fileSyncCursorStoreProvider;
    this.ctxProvider = ctxProvider;
  }

  @Override
  public FnsSyncOrchestrator get() {
    return provideFnsSyncOrchestrator(settingsStoreProvider.get(), capsuleRepositoryProvider.get(), wsTransportProvider.get(), noteSyncCursorStoreProvider.get(), fileSyncCursorStoreProvider.get(), ctxProvider.get());
  }

  public static RepositoryModule_ProvideFnsSyncOrchestratorFactory create(
      Provider<TriggerSettingsStore> settingsStoreProvider,
      Provider<CapsuleRepository> capsuleRepositoryProvider,
      Provider<FnsWebSocketTransport> wsTransportProvider,
      Provider<FnsNoteSyncCursorStore> noteSyncCursorStoreProvider,
      Provider<FnsFileSyncCursorStore> fileSyncCursorStoreProvider, Provider<Context> ctxProvider) {
    return new RepositoryModule_ProvideFnsSyncOrchestratorFactory(settingsStoreProvider, capsuleRepositoryProvider, wsTransportProvider, noteSyncCursorStoreProvider, fileSyncCursorStoreProvider, ctxProvider);
  }

  public static FnsSyncOrchestrator provideFnsSyncOrchestrator(TriggerSettingsStore settingsStore,
      CapsuleRepository capsuleRepository, FnsWebSocketTransport wsTransport,
      FnsNoteSyncCursorStore noteSyncCursorStore, FnsFileSyncCursorStore fileSyncCursorStore,
      Context ctx) {
    return Preconditions.checkNotNullFromProvides(RepositoryModule.INSTANCE.provideFnsSyncOrchestrator(settingsStore, capsuleRepository, wsTransport, noteSyncCursorStore, fileSyncCursorStore, ctx));
  }
}
