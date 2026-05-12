package com.minddump.core.di;

import com.minddump.core.sync.ws.FnsWebSocketSecExtensionsSanitizerInterceptor;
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
public final class RepositoryModule_ProvideOkHttpClientFactory implements Factory<OkHttpClient> {
  private final Provider<FnsWebSocketSecExtensionsSanitizerInterceptor> secExtensionsSanitizerProvider;

  public RepositoryModule_ProvideOkHttpClientFactory(
      Provider<FnsWebSocketSecExtensionsSanitizerInterceptor> secExtensionsSanitizerProvider) {
    this.secExtensionsSanitizerProvider = secExtensionsSanitizerProvider;
  }

  @Override
  public OkHttpClient get() {
    return provideOkHttpClient(secExtensionsSanitizerProvider.get());
  }

  public static RepositoryModule_ProvideOkHttpClientFactory create(
      Provider<FnsWebSocketSecExtensionsSanitizerInterceptor> secExtensionsSanitizerProvider) {
    return new RepositoryModule_ProvideOkHttpClientFactory(secExtensionsSanitizerProvider);
  }

  public static OkHttpClient provideOkHttpClient(
      FnsWebSocketSecExtensionsSanitizerInterceptor secExtensionsSanitizer) {
    return Preconditions.checkNotNullFromProvides(RepositoryModule.INSTANCE.provideOkHttpClient(secExtensionsSanitizer));
  }
}
