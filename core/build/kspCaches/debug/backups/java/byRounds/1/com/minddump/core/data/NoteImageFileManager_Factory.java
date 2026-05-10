package com.minddump.core.data;

import android.content.Context;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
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
public final class NoteImageFileManager_Factory implements Factory<NoteImageFileManager> {
  private final Provider<Context> contextProvider;

  public NoteImageFileManager_Factory(Provider<Context> contextProvider) {
    this.contextProvider = contextProvider;
  }

  @Override
  public NoteImageFileManager get() {
    return newInstance(contextProvider.get());
  }

  public static NoteImageFileManager_Factory create(Provider<Context> contextProvider) {
    return new NoteImageFileManager_Factory(contextProvider);
  }

  public static NoteImageFileManager newInstance(Context context) {
    return new NoteImageFileManager(context);
  }
}
