package com.minddump.service;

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
public final class BootCompletedReceiver_MembersInjector implements MembersInjector<BootCompletedReceiver> {
  private final Provider<ReminderDao> reminderDaoProvider;

  public BootCompletedReceiver_MembersInjector(Provider<ReminderDao> reminderDaoProvider) {
    this.reminderDaoProvider = reminderDaoProvider;
  }

  public static MembersInjector<BootCompletedReceiver> create(
      Provider<ReminderDao> reminderDaoProvider) {
    return new BootCompletedReceiver_MembersInjector(reminderDaoProvider);
  }

  @Override
  public void injectMembers(BootCompletedReceiver instance) {
    injectReminderDao(instance, reminderDaoProvider.get());
  }

  @InjectedFieldSignature("com.minddump.service.BootCompletedReceiver.reminderDao")
  public static void injectReminderDao(BootCompletedReceiver instance, ReminderDao reminderDao) {
    instance.reminderDao = reminderDao;
  }
}
