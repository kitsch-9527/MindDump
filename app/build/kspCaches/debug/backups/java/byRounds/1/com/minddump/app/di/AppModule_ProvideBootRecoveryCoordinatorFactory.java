package com.minddump.app.di;

import com.minddump.service.a11y.recovery.BootRecoveryCoordinator;
import com.minddump.service.a11y.recovery.BootRecoveryStateStore;
import com.minddump.service.settings.AccessibilityStatusChecker;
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
public final class AppModule_ProvideBootRecoveryCoordinatorFactory implements Factory<BootRecoveryCoordinator> {
  private final Provider<AccessibilityStatusChecker> checkerProvider;

  private final Provider<BootRecoveryStateStore> storeProvider;

  public AppModule_ProvideBootRecoveryCoordinatorFactory(
      Provider<AccessibilityStatusChecker> checkerProvider,
      Provider<BootRecoveryStateStore> storeProvider) {
    this.checkerProvider = checkerProvider;
    this.storeProvider = storeProvider;
  }

  @Override
  public BootRecoveryCoordinator get() {
    return provideBootRecoveryCoordinator(checkerProvider.get(), storeProvider.get());
  }

  public static AppModule_ProvideBootRecoveryCoordinatorFactory create(
      Provider<AccessibilityStatusChecker> checkerProvider,
      Provider<BootRecoveryStateStore> storeProvider) {
    return new AppModule_ProvideBootRecoveryCoordinatorFactory(checkerProvider, storeProvider);
  }

  public static BootRecoveryCoordinator provideBootRecoveryCoordinator(
      AccessibilityStatusChecker checker, BootRecoveryStateStore store) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideBootRecoveryCoordinator(checker, store));
  }
}
