package com.minddump.core.di

import android.content.Context
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.MindDumpDatabase
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.ReminderDao
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.local.TriggerSettingsDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MindDumpDatabase =
        MindDumpDatabase.create(context)

    @Provides
    @Singleton
    fun provideFlashCapsuleDao(database: MindDumpDatabase): FlashCapsuleDao =
        database.flashCapsuleDao()

    @Provides
    @Singleton
    fun provideTodoItemDao(database: MindDumpDatabase): TodoItemDao =
        database.todoItemDao()

    @Provides
    @Singleton
    fun provideCapsuleMediaItemDao(database: MindDumpDatabase): CapsuleMediaItemDao =
        database.capsuleMediaItemDao()

    @Provides
    @Singleton
    fun providePendingRemoteDeletionDao(database: MindDumpDatabase): PendingRemoteDeletionDao =
        database.pendingRemoteDeletionDao()

    @Provides
    @Singleton
    fun provideReminderDao(database: MindDumpDatabase): ReminderDao =
        database.reminderDao()

    @Provides
    @Singleton
    fun provideTriggerSettingsDao(database: MindDumpDatabase): TriggerSettingsDao =
        database.triggerSettingsDao()
}
