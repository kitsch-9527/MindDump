package com.minddump.core.di;

import android.content.Context;
import com.minddump.core.data.CapsuleRepository;
import com.minddump.core.data.local.CapsuleMediaItemDao;
import com.minddump.core.data.local.FlashCapsuleDao;
import com.minddump.core.data.local.PendingRemoteDeletionDao;
import com.minddump.core.data.local.TodoItemDao;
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
public final class RepositoryModule_ProvideCapsuleRepositoryFactory implements Factory<CapsuleRepository> {
  private final Provider<FlashCapsuleDao> capsuleDaoProvider;

  private final Provider<TodoItemDao> todoItemDaoProvider;

  private final Provider<CapsuleMediaItemDao> mediaItemDaoProvider;

  private final Provider<PendingRemoteDeletionDao> pendingRemoteDeletionDaoProvider;

  private final Provider<Context> contextProvider;

  public RepositoryModule_ProvideCapsuleRepositoryFactory(
      Provider<FlashCapsuleDao> capsuleDaoProvider, Provider<TodoItemDao> todoItemDaoProvider,
      Provider<CapsuleMediaItemDao> mediaItemDaoProvider,
      Provider<PendingRemoteDeletionDao> pendingRemoteDeletionDaoProvider,
      Provider<Context> contextProvider) {
    this.capsuleDaoProvider = capsuleDaoProvider;
    this.todoItemDaoProvider = todoItemDaoProvider;
    this.mediaItemDaoProvider = mediaItemDaoProvider;
    this.pendingRemoteDeletionDaoProvider = pendingRemoteDeletionDaoProvider;
    this.contextProvider = contextProvider;
  }

  @Override
  public CapsuleRepository get() {
    return provideCapsuleRepository(capsuleDaoProvider.get(), todoItemDaoProvider.get(), mediaItemDaoProvider.get(), pendingRemoteDeletionDaoProvider.get(), contextProvider.get());
  }

  public static RepositoryModule_ProvideCapsuleRepositoryFactory create(
      Provider<FlashCapsuleDao> capsuleDaoProvider, Provider<TodoItemDao> todoItemDaoProvider,
      Provider<CapsuleMediaItemDao> mediaItemDaoProvider,
      Provider<PendingRemoteDeletionDao> pendingRemoteDeletionDaoProvider,
      Provider<Context> contextProvider) {
    return new RepositoryModule_ProvideCapsuleRepositoryFactory(capsuleDaoProvider, todoItemDaoProvider, mediaItemDaoProvider, pendingRemoteDeletionDaoProvider, contextProvider);
  }

  public static CapsuleRepository provideCapsuleRepository(FlashCapsuleDao capsuleDao,
      TodoItemDao todoItemDao, CapsuleMediaItemDao mediaItemDao,
      PendingRemoteDeletionDao pendingRemoteDeletionDao, Context context) {
    return Preconditions.checkNotNullFromProvides(RepositoryModule.INSTANCE.provideCapsuleRepository(capsuleDao, todoItemDao, mediaItemDao, pendingRemoteDeletionDao, context));
  }
}
