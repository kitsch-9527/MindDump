package com.minddump.core.di;

import com.minddump.core.trigger.domain.TriggerManager;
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
public final class SettingsModule_ProvideTriggerManagerFactory implements Factory<TriggerManager> {
  @Override
  public TriggerManager get() {
    return provideTriggerManager();
  }

  public static SettingsModule_ProvideTriggerManagerFactory create() {
    return InstanceHolder.INSTANCE;
  }

  public static TriggerManager provideTriggerManager() {
    return Preconditions.checkNotNullFromProvides(SettingsModule.INSTANCE.provideTriggerManager());
  }

  private static final class InstanceHolder {
    private static final SettingsModule_ProvideTriggerManagerFactory INSTANCE = new SettingsModule_ProvideTriggerManagerFactory();
  }
}
