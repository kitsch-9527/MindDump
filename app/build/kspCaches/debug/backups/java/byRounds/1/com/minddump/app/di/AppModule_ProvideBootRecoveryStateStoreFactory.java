package com.minddump.app.di;

import android.content.Context;
import com.minddump.service.a11y.recovery.BootRecoveryStateStore;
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
public final class AppModule_ProvideBootRecoveryStateStoreFactory implements Factory<BootRecoveryStateStore> {
  private final Provider<Context> contextProvider;

  public AppModule_ProvideBootRecoveryStateStoreFactory(Provider<Context> contextProvider) {
    this.contextProvider = contextProvider;
  }

  @Override
  public BootRecoveryStateStore get() {
    return provideBootRecoveryStateStore(contextProvider.get());
  }

  public static AppModule_ProvideBootRecoveryStateStoreFactory create(
      Provider<Context> contextProvider) {
    return new AppModule_ProvideBootRecoveryStateStoreFactory(contextProvider);
  }

  public static BootRecoveryStateStore provideBootRecoveryStateStore(Context context) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideBootRecoveryStateStore(context));
  }
}
