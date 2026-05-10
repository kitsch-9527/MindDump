package com.minddump.core.di;

import com.minddump.core.data.ReminderRepository;
import com.minddump.core.data.local.FlashCapsuleDao;
import com.minddump.core.data.local.ReminderDao;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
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
public final class RepositoryModule_ProvideReminderRepositoryFactory implements Factory<ReminderRepository> {
  private final Provider<ReminderDao> reminderDaoProvider;

  private final Provider<FlashCapsuleDao> flashCapsuleDaoProvider;

  public RepositoryModule_ProvideReminderRepositoryFactory(
      Provider<ReminderDao> reminderDaoProvider,
      Provider<FlashCapsuleDao> flashCapsuleDaoProvider) {
    this.reminderDaoProvider = reminderDaoProvider;
    this.flashCapsuleDaoProvider = flashCapsuleDaoProvider;
  }

  @Override
  public ReminderRepository get() {
    return provideReminderRepository(reminderDaoProvider.get(), flashCapsuleDaoProvider.get());
  }

  public static RepositoryModule_ProvideReminderRepositoryFactory create(
      Provider<ReminderDao> reminderDaoProvider,
      Provider<FlashCapsuleDao> flashCapsuleDaoProvider) {
    return new RepositoryModule_ProvideReminderRepositoryFactory(reminderDaoProvider, flashCapsuleDaoProvider);
  }

  public static ReminderRepository provideReminderRepository(ReminderDao reminderDao,
      FlashCapsuleDao flashCapsuleDao) {
    return Preconditions.checkNotNullFromProvides(RepositoryModule.INSTANCE.provideReminderRepository(reminderDao, flashCapsuleDao));
  }
}
