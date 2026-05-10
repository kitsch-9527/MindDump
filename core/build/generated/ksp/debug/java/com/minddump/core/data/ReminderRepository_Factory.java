package com.minddump.core.data;

import com.minddump.core.data.local.FlashCapsuleDao;
import com.minddump.core.data.local.ReminderDao;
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
public final class ReminderRepository_Factory implements Factory<ReminderRepository> {
  private final Provider<ReminderDao> reminderDaoProvider;

  private final Provider<FlashCapsuleDao> flashCapsuleDaoProvider;

  public ReminderRepository_Factory(Provider<ReminderDao> reminderDaoProvider,
      Provider<FlashCapsuleDao> flashCapsuleDaoProvider) {
    this.reminderDaoProvider = reminderDaoProvider;
    this.flashCapsuleDaoProvider = flashCapsuleDaoProvider;
  }

  @Override
  public ReminderRepository get() {
    return newInstance(reminderDaoProvider.get(), flashCapsuleDaoProvider.get());
  }

  public static ReminderRepository_Factory create(Provider<ReminderDao> reminderDaoProvider,
      Provider<FlashCapsuleDao> flashCapsuleDaoProvider) {
    return new ReminderRepository_Factory(reminderDaoProvider, flashCapsuleDaoProvider);
  }

  public static ReminderRepository newInstance(ReminderDao reminderDao,
      FlashCapsuleDao flashCapsuleDao) {
    return new ReminderRepository(reminderDao, flashCapsuleDao);
  }
}
