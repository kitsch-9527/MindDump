package com.minddump.core.di;

import com.minddump.core.trigger.domain.TriggerRouter;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;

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
public final class SettingsModule_ProvideTriggerRouterFactory implements Factory<TriggerRouter> {
  @Override
  public TriggerRouter get() {
    return provideTriggerRouter();
  }

  public static SettingsModule_ProvideTriggerRouterFactory create() {
    return InstanceHolder.INSTANCE;
  }

  public static TriggerRouter provideTriggerRouter() {
    return Preconditions.checkNotNullFromProvides(SettingsModule.INSTANCE.provideTriggerRouter());
  }

  private static final class InstanceHolder {
    private static final SettingsModule_ProvideTriggerRouterFactory INSTANCE = new SettingsModule_ProvideTriggerRouterFactory();
  }
}
