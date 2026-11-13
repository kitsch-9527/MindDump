package com.minddump.core.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.DbTransactionRunner
import com.minddump.core.data.ReminderRepository
import androidx.room.withTransaction
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.MindDumpDatabase
import com.minddump.core.data.local.ReminderDao
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.media.AttachmentStore
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.core.voice.VoiceCapture
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.runBlocking

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideAttachmentStore(
        @ApplicationContext context: Context,
    ): AttachmentStore = AttachmentStore(appFilesDir = context.filesDir)

    /**
     * DB v24 基线（19 号）：全量 CapsuleRepository（无同步/pendingRemoteDeletion 依赖）。
     * 事务边界 = Room withTransaction；媒体写入路径经 [AttachmentStore] 落库；
     * autoCleanupImages 快照来自 DataStore 设置。
     */
    @Provides
    @Singleton
    fun provideCapsuleRepository(
        database: MindDumpDatabase,
        capsuleDao: FlashCapsuleDao,
        todoItemDao: TodoItemDao,
        mediaItemDao: CapsuleMediaItemDao,
        attachmentStore: AttachmentStore,
        settingsStore: TriggerSettingsStore,
        @ApplicationContext context: Context,
    ): CapsuleRepository = CapsuleRepository(
        capsuleDao = capsuleDao,
        todoItemDao = todoItemDao,
        mediaItemDao = mediaItemDao,
        attachmentStore = attachmentStore,
        appFilesDir = context.filesDir,
        shouldAutoCleanupImages = { runBlocking { settingsStore.snapshot().autoCleanupImages } },
        transactionRunner = object : DbTransactionRunner {
            override suspend fun <R> inTransaction(block: suspend () -> R): R =
                database.withTransaction { block() }
        },
    )

    @Provides
    @Singleton
    fun provideReminderRepository(
        reminderDao: ReminderDao,
        flashCapsuleDao: FlashCapsuleDao,
    ): ReminderRepository = ReminderRepository(
        reminderDao = reminderDao,
        flashCapsuleDao = flashCapsuleDao,
    )

    // --- providers merged from DataStoreModule ---

    @Provides
    @Singleton
    fun provideSettingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.settingsDataStore

    // --- providers merged from VoiceModule ---

    @Provides
    @Singleton
    fun provideVoiceCapture(
        @ApplicationContext ctx: Context,
    ): VoiceCapture = SherpaOfflineVoiceCapture(ctx)

    // --- providers merged from SettingsModule ---

    @Provides
    @Singleton
    fun provideTriggerSettingsStore(dataStore: DataStore<Preferences>): TriggerSettingsStore =
        TriggerSettingsStore(dataStore)


}
