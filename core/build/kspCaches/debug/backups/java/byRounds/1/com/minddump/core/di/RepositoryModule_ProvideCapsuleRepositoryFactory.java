package com.minddump.core.di;

import android.content.Context;
import com.minddump.core.data.CapsuleRepository;
import com.minddump.core.data.jot.JotBlockBuilder;
import com.minddump.core.data.local.CapsuleMediaItemDao;
import com.minddump.core.data.local.FlashCapsuleDao;
import com.minddump.core.data.local.PendingRemoteDeletionDao;
import com.minddump.core.data.local.TodoItemDao;
import com.minddump.core.data.media.CapsuleMediaManager;
import com.minddump.core.data.sync.CapsuleSyncHelper;
import com.minddump.core.data.todo.CapsuleTodoManager;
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

  private final Provider<JotBlockBuilder> jotBlockBuilderProvider;

  private final Provider<CapsuleMediaManager> capsuleMediaManagerProvider;

  private final Provider<CapsuleSyncHelper> capsuleSyncHelperProvider;

  private final Provider<CapsuleTodoManager> capsuleTodoManagerProvider;

  public RepositoryModule_ProvideCapsuleRepositoryFactory(
      Provider<FlashCapsuleDao> capsuleDaoProvider, Provider<TodoItemDao> todoItemDaoProvider,
      Provider<CapsuleMediaItemDao> mediaItemDaoProvider,
      Provider<PendingRemoteDeletionDao> pendingRemoteDeletionDaoProvider,
      Provider<Context> contextProvider, Provider<JotBlockBuilder> jotBlockBuilderProvider,
      Provider<CapsuleMediaManager> capsuleMediaManagerProvider,
      Provider<CapsuleSyncHelper> capsuleSyncHelperProvider,
      Provider<CapsuleTodoManager> capsuleTodoManagerProvider) {
    this.capsuleDaoProvider = capsuleDaoProvider;
    this.todoItemDaoProvider = todoItemDaoProvider;
    this.mediaItemDaoProvider = mediaItemDaoProvider;
    this.pendingRemoteDeletionDaoProvider = pendingRemoteDeletionDaoProvider;
    this.contextProvider = contextProvider;
    this.jotBlockBuilderProvider = jotBlockBuilderProvider;
    this.capsuleMediaManagerProvider = capsuleMediaManagerProvider;
    this.capsuleSyncHelperProvider = capsuleSyncHelperProvider;
    this.capsuleTodoManagerProvider = capsuleTodoManagerProvider;
  }

  @Override
  public CapsuleRepository get() {
    return provideCapsuleRepository(capsuleDaoProvider.get(), todoItemDaoProvider.get(), mediaItemDaoProvider.get(), pendingRemoteDeletionDaoProvider.get(), contextProvider.get(), jotBlockBuilderProvider.get(), capsuleMediaManagerProvider.get(), capsuleSyncHelperProvider.get(), capsuleTodoManagerProvider.get());
  }

  public static RepositoryModule_ProvideCapsuleRepositoryFactory create(
      Provider<FlashCapsuleDao> capsuleDaoProvider, Provider<TodoItemDao> todoItemDaoProvider,
      Provider<CapsuleMediaItemDao> mediaItemDaoProvider,
      Provider<PendingRemoteDeletionDao> pendingRemoteDeletionDaoProvider,
      Provider<Context> contextProvider, Provider<JotBlockBuilder> jotBlockBuilderProvider,
      Provider<CapsuleMediaManager> capsuleMediaManagerProvider,
      Provider<CapsuleSyncHelper> capsuleSyncHelperProvider,
      Provider<CapsuleTodoManager> capsuleTodoManagerProvider) {
    return new RepositoryModule_ProvideCapsuleRepositoryFactory(capsuleDaoProvider, todoItemDaoProvider, mediaItemDaoProvider, pendingRemoteDeletionDaoProvider, contextProvider, jotBlockBuilderProvider, capsuleMediaManagerProvider, capsuleSyncHelperProvider, capsuleTodoManagerProvider);
  }

  public static CapsuleRepository provideCapsuleRepository(FlashCapsuleDao capsuleDao,
      TodoItemDao todoItemDao, CapsuleMediaItemDao mediaItemDao,
      PendingRemoteDeletionDao pendingRemoteDeletionDao, Context context,
      JotBlockBuilder jotBlockBuilder, CapsuleMediaManager capsuleMediaManager,
      CapsuleSyncHelper capsuleSyncHelper, CapsuleTodoManager capsuleTodoManager) {
    return Preconditions.checkNotNullFromProvides(RepositoryModule.INSTANCE.provideCapsuleRepository(capsuleDao, todoItemDao, mediaItemDao, pendingRemoteDeletionDao, context, jotBlockBuilder, capsuleMediaManager, capsuleSyncHelper, capsuleTodoManager));
  }
}
