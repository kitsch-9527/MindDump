package com.minddump.core.di;

import com.minddump.core.sync.ws.FnsWebSocketTransport;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import okhttp3.OkHttpClient;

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
public final class RepositoryModule_ProvideFnsWebSocketTransportFactory implements Factory<FnsWebSocketTransport> {
  private final Provider<OkHttpClient> okHttpClientProvider;

  public RepositoryModule_ProvideFnsWebSocketTransportFactory(
      Provider<OkHttpClient> okHttpClientProvider) {
    this.okHttpClientProvider = okHttpClientProvider;
  }

  @Override
  public FnsWebSocketTransport get() {
    return provideFnsWebSocketTransport(okHttpClientProvider.get());
  }

  public static RepositoryModule_ProvideFnsWebSocketTransportFactory create(
      Provider<OkHttpClient> okHttpClientProvider) {
    return new RepositoryModule_ProvideFnsWebSocketTransportFactory(okHttpClientProvider);
  }

  public static FnsWebSocketTransport provideFnsWebSocketTransport(OkHttpClient okHttpClient) {
    return Preconditions.checkNotNullFromProvides(RepositoryModule.INSTANCE.provideFnsWebSocketTransport(okHttpClient));
  }
}
