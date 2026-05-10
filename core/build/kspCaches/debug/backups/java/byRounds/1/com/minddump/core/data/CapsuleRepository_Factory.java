package com.minddump.core.data;

import com.minddump.core.data.local.CapsuleMediaItemDao;
import com.minddump.core.data.local.FlashCapsuleDao;
import com.minddump.core.data.local.PendingRemoteDeletionDao;
import com.minddump.core.data.local.TodoItemDao;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import java.io.File;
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
public final class CapsuleRepository_Factory implements Factory<CapsuleRepository> {
  private final Provider<FlashCapsuleDao> capsuleDaoProvider;

  private final Provider<TodoItemDao> todoItemDaoProvider;

  private final Provider<CapsuleMediaItemDao> mediaItemDaoProvider;

  private final Provider<PendingRemoteDeletionDao> pendingRemoteDeletionDaoProvider;

  private final Provider<File> appFilesDirProvider;

  public CapsuleRepository_Factory(Provider<FlashCapsuleDao> capsuleDaoProvider,
      Provider<TodoItemDao> todoItemDaoProvider, Provider<CapsuleMediaItemDao> mediaItemDaoProvider,
      Provider<PendingRemoteDeletionDao> pendingRemoteDeletionDaoProvider,
      Provider<File> appFilesDirProvider) {
    this.capsuleDaoProvider = capsuleDaoProvider;
    this.todoItemDaoProvider = todoItemDaoProvider;
    this.mediaItemDaoProvider = mediaItemDaoProvider;
    this.pendingRemoteDeletionDaoProvider = pendingRemoteDeletionDaoProvider;
    this.appFilesDirProvider = appFilesDirProvider;
  }

  @Override
  public CapsuleRepository get() {
    return newInstance(capsuleDaoProvider.get(), todoItemDaoProvider.get(), mediaItemDaoProvider.get(), pendingRemoteDeletionDaoProvider.get(), appFilesDirProvider.get());
  }

  public static CapsuleRepository_Factory create(Provider<FlashCapsuleDao> capsuleDaoProvider,
      Provider<TodoItemDao> todoItemDaoProvider, Provider<CapsuleMediaItemDao> mediaItemDaoProvider,
      Provider<PendingRemoteDeletionDao> pendingRemoteDeletionDaoProvider,
      Provider<File> appFilesDirProvider) {
    return new CapsuleRepository_Factory(capsuleDaoProvider, todoItemDaoProvider, mediaItemDaoProvider, pendingRemoteDeletionDaoProvider, appFilesDirProvider);
  }

  public static CapsuleRepository newInstance(FlashCapsuleDao capsuleDao, TodoItemDao todoItemDao,
      CapsuleMediaItemDao mediaItemDao, PendingRemoteDeletionDao pendingRemoteDeletionDao,
      File appFilesDir) {
    return new CapsuleRepository(capsuleDao, todoItemDao, mediaItemDao, pendingRemoteDeletionDao, appFilesDir);
  }
}
