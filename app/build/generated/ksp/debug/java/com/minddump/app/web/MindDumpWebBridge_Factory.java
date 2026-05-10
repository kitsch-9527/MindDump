package com.minddump.app.web;

import android.content.Context;
import com.minddump.core.data.CapsuleRepository;
import com.minddump.core.settings.TriggerSettingsStore;
import com.minddump.core.voice.SherpaOfflineVoiceCapture;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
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
public final class MindDumpWebBridge_Factory implements Factory<MindDumpWebBridge> {
  private final Provider<Context> contextProvider;

  private final Provider<CapsuleRepository> capsuleRepositoryProvider;

  private final Provider<TriggerSettingsStore> settingsStoreProvider;

  private final Provider<SherpaOfflineVoiceCapture> sherpaVoiceCaptureProvider;

  public MindDumpWebBridge_Factory(Provider<Context> contextProvider,
      Provider<CapsuleRepository> capsuleRepositoryProvider,
      Provider<TriggerSettingsStore> settingsStoreProvider,
      Provider<SherpaOfflineVoiceCapture> sherpaVoiceCaptureProvider) {
    this.contextProvider = contextProvider;
    this.capsuleRepositoryProvider = capsuleRepositoryProvider;
    this.settingsStoreProvider = settingsStoreProvider;
    this.sherpaVoiceCaptureProvider = sherpaVoiceCaptureProvider;
  }

  @Override
  public MindDumpWebBridge get() {
    return newInstance(contextProvider.get(), capsuleRepositoryProvider.get(), settingsStoreProvider.get(), sherpaVoiceCaptureProvider.get());
  }

  public static MindDumpWebBridge_Factory create(Provider<Context> contextProvider,
      Provider<CapsuleRepository> capsuleRepositoryProvider,
      Provider<TriggerSettingsStore> settingsStoreProvider,
      Provider<SherpaOfflineVoiceCapture> sherpaVoiceCaptureProvider) {
    return new MindDumpWebBridge_Factory(contextProvider, capsuleRepositoryProvider, settingsStoreProvider, sherpaVoiceCaptureProvider);
  }

  public static MindDumpWebBridge newInstance(Context context, CapsuleRepository capsuleRepository,
      TriggerSettingsStore settingsStore, SherpaOfflineVoiceCapture sherpaVoiceCapture) {
    return new MindDumpWebBridge(context, capsuleRepository, settingsStore, sherpaVoiceCapture);
  }
}
