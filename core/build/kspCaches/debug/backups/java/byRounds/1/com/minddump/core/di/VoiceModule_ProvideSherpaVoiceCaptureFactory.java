package com.minddump.core.di;

import android.content.Context;
import com.minddump.core.voice.SherpaOfflineVoiceCapture;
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
public final class VoiceModule_ProvideSherpaVoiceCaptureFactory implements Factory<SherpaOfflineVoiceCapture> {
  private final Provider<Context> ctxProvider;

  public VoiceModule_ProvideSherpaVoiceCaptureFactory(Provider<Context> ctxProvider) {
    this.ctxProvider = ctxProvider;
  }

  @Override
  public SherpaOfflineVoiceCapture get() {
    return provideSherpaVoiceCapture(ctxProvider.get());
  }

  public static VoiceModule_ProvideSherpaVoiceCaptureFactory create(Provider<Context> ctxProvider) {
    return new VoiceModule_ProvideSherpaVoiceCaptureFactory(ctxProvider);
  }

  public static SherpaOfflineVoiceCapture provideSherpaVoiceCapture(Context ctx) {
    return Preconditions.checkNotNullFromProvides(VoiceModule.INSTANCE.provideSherpaVoiceCapture(ctx));
  }
}
