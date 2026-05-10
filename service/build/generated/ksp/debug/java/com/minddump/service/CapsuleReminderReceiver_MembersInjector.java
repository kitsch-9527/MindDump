package com.minddump.service;

import com.minddump.core.data.local.FlashCapsuleDao;
import com.minddump.core.data.local.ReminderDao;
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
public final class CapsuleReminderReceiver_MembersInjector implements MembersInjector<CapsuleReminderReceiver> {
  private final Provider<ReminderDao> reminderDaoProvider;

  private final Provider<FlashCapsuleDao> capsuleDaoProvider;

  public CapsuleReminderReceiver_MembersInjector(Provider<ReminderDao> reminderDaoProvider,
      Provider<FlashCapsuleDao> capsuleDaoProvider) {
    this.reminderDaoProvider = reminderDaoProvider;
    this.capsuleDaoProvider = capsuleDaoProvider;
  }

  public static MembersInjector<CapsuleReminderReceiver> create(
      Provider<ReminderDao> reminderDaoProvider, Provider<FlashCapsuleDao> capsuleDaoProvider) {
    return new CapsuleReminderReceiver_MembersInjector(reminderDaoProvider, capsuleDaoProvider);
  }

  @Override
  public void injectMembers(CapsuleReminderReceiver instance) {
    injectReminderDao(instance, reminderDaoProvider.get());
    injectCapsuleDao(instance, capsuleDaoProvider.get());
  }

  @InjectedFieldSignature("com.minddump.service.CapsuleReminderReceiver.reminderDao")
  public static void injectReminderDao(CapsuleReminderReceiver instance, ReminderDao reminderDao) {
    instance.reminderDao = reminderDao;
  }

  @InjectedFieldSignature("com.minddump.service.CapsuleReminderReceiver.capsuleDao")
  public static void injectCapsuleDao(CapsuleReminderReceiver instance,
      FlashCapsuleDao capsuleDao) {
    instance.capsuleDao = capsuleDao;
  }
}
