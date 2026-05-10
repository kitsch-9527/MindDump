package com.minddump.service;

import com.minddump.core.data.local.ReminderDao;
import com.minddump.service.a11y.recovery.BootRecoveryCoordinator;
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
public final class BootCompletedReceiver_MembersInjector implements MembersInjector<BootCompletedReceiver> {
  private final Provider<ReminderDao> reminderDaoProvider;

  private final Provider<BootRecoveryCoordinator> bootRecoveryCoordinatorProvider;

  public BootCompletedReceiver_MembersInjector(Provider<ReminderDao> reminderDaoProvider,
      Provider<BootRecoveryCoordinator> bootRecoveryCoordinatorProvider) {
    this.reminderDaoProvider = reminderDaoProvider;
    this.bootRecoveryCoordinatorProvider = bootRecoveryCoordinatorProvider;
  }

  public static MembersInjector<BootCompletedReceiver> create(
      Provider<ReminderDao> reminderDaoProvider,
      Provider<BootRecoveryCoordinator> bootRecoveryCoordinatorProvider) {
    return new BootCompletedReceiver_MembersInjector(reminderDaoProvider, bootRecoveryCoordinatorProvider);
  }

  @Override
  public void injectMembers(BootCompletedReceiver instance) {
    injectReminderDao(instance, reminderDaoProvider.get());
    injectBootRecoveryCoordinator(instance, bootRecoveryCoordinatorProvider.get());
  }

  @InjectedFieldSignature("com.minddump.service.BootCompletedReceiver.reminderDao")
  public static void injectReminderDao(BootCompletedReceiver instance, ReminderDao reminderDao) {
    instance.reminderDao = reminderDao;
  }

  @InjectedFieldSignature("com.minddump.service.BootCompletedReceiver.bootRecoveryCoordinator")
  public static void injectBootRecoveryCoordinator(BootCompletedReceiver instance,
      BootRecoveryCoordinator bootRecoveryCoordinator) {
    instance.bootRecoveryCoordinator = bootRecoveryCoordinator;
  }
}
