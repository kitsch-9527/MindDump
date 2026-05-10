package com.minddump.service;

import com.minddump.core.settings.TriggerSettingsStore;
import dagger.MembersInjector;
import dagger.internal.DaggerGenerated;
import dagger.internal.InjectedFieldSignature;
import dagger.internal.QualifierMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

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
public final class VolumeKeyAccessibilityService_MembersInjector implements MembersInjector<VolumeKeyAccessibilityService> {
  private final Provider<TriggerSettingsStore> settingsStoreProvider;

  public VolumeKeyAccessibilityService_MembersInjector(
      Provider<TriggerSettingsStore> settingsStoreProvider) {
    this.settingsStoreProvider = settingsStoreProvider;
  }

  public static MembersInjector<VolumeKeyAccessibilityService> create(
      Provider<TriggerSettingsStore> settingsStoreProvider) {
    return new VolumeKeyAccessibilityService_MembersInjector(settingsStoreProvider);
  }

  @Override
  public void injectMembers(VolumeKeyAccessibilityService instance) {
    injectSettingsStore(instance, settingsStoreProvider.get());
  }

  @InjectedFieldSignature("com.minddump.service.VolumeKeyAccessibilityService.settingsStore")
  public static void injectSettingsStore(VolumeKeyAccessibilityService instance,
      TriggerSettingsStore settingsStore) {
    instance.settingsStore = settingsStore;
  }
}
