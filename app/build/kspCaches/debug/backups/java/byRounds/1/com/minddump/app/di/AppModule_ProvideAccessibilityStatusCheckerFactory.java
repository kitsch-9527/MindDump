package com.minddump.app.di;

import android.content.Context;
import com.minddump.service.settings.AccessibilityStatusChecker;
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
public final class AppModule_ProvideAccessibilityStatusCheckerFactory implements Factory<AccessibilityStatusChecker> {
  private final Provider<Context> contextProvider;

  public AppModule_ProvideAccessibilityStatusCheckerFactory(Provider<Context> contextProvider) {
    this.contextProvider = contextProvider;
  }

  @Override
  public AccessibilityStatusChecker get() {
    return provideAccessibilityStatusChecker(contextProvider.get());
  }

  public static AppModule_ProvideAccessibilityStatusCheckerFactory create(
      Provider<Context> contextProvider) {
    return new AppModule_ProvideAccessibilityStatusCheckerFactory(contextProvider);
  }

  public static AccessibilityStatusChecker provideAccessibilityStatusChecker(Context context) {
    return Preconditions.checkNotNullFromProvides(AppModule.INSTANCE.provideAccessibilityStatusChecker(context));
  }
}
