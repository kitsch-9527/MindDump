package com.minddump.service;

import com.minddump.core.trigger.data.VolumeKeyTriggerManager;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;

@ScopeMetadata("dagger.hilt.android.scopes.ServiceScoped")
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
public final class ServiceModule_ProvideVolumeKeyTriggerManagerFactory implements Factory<VolumeKeyTriggerManager> {
  @Override
  public VolumeKeyTriggerManager get() {
    return provideVolumeKeyTriggerManager();
  }

  public static ServiceModule_ProvideVolumeKeyTriggerManagerFactory create() {
    return InstanceHolder.INSTANCE;
  }

  public static VolumeKeyTriggerManager provideVolumeKeyTriggerManager() {
    return Preconditions.checkNotNullFromProvides(ServiceModule.INSTANCE.provideVolumeKeyTriggerManager());
  }

  private static final class InstanceHolder {
    private static final ServiceModule_ProvideVolumeKeyTriggerManagerFactory INSTANCE = new ServiceModule_ProvideVolumeKeyTriggerManagerFactory();
  }
}
