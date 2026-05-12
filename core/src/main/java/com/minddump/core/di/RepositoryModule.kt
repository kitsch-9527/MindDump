package com.minddump.core.di

import android.content.Context
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.ReminderRepository
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.ReminderDao
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.sync.core.FnsFileSyncCursorStore
import com.minddump.core.sync.core.FnsNoteSyncCursorStore
import com.minddump.core.sync.core.FnsRealtimeSyncScheduler
import com.minddump.core.sync.core.FnsSyncOrchestrator
import com.minddump.core.sync.ws.FnsWebSocketSecExtensionsSanitizerInterceptor
import com.minddump.core.sync.ws.FnsWebSocketTransport
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideCapsuleRepository(
        capsuleDao: FlashCapsuleDao,
        todoItemDao: TodoItemDao,
        mediaItemDao: CapsuleMediaItemDao,
        pendingRemoteDeletionDao: PendingRemoteDeletionDao,
        @ApplicationContext context: Context,
    ): CapsuleRepository = CapsuleRepository(
        capsuleDao = capsuleDao,
        todoItemDao = todoItemDao,
        mediaItemDao = mediaItemDao,
        pendingRemoteDeletionDao = pendingRemoteDeletionDao,
        appFilesDir = context.filesDir,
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

    @Provides
    @Singleton
    fun provideOkHttpClient(
        secExtensionsSanitizer: FnsWebSocketSecExtensionsSanitizerInterceptor,
    ): OkHttpClient = OkHttpClient.Builder()
        .addNetworkInterceptor(secExtensionsSanitizer)
        .build()

    @Provides
    @Singleton
    fun provideFnsWebSocketSecExtensionsSanitizerInterceptor(): FnsWebSocketSecExtensionsSanitizerInterceptor =
        FnsWebSocketSecExtensionsSanitizerInterceptor()

    @Provides
    @Singleton
    fun provideFnsWebSocketTransport(okHttpClient: OkHttpClient): FnsWebSocketTransport =
        FnsWebSocketTransport(okHttpClient)

    @Provides
    @Singleton
    fun provideFnsSyncOrchestrator(
        settingsStore: TriggerSettingsStore,
        capsuleRepository: CapsuleRepository,
        wsTransport: FnsWebSocketTransport,
        @ApplicationContext ctx: Context,
    ): FnsSyncOrchestrator {
        val app = ctx.applicationContext
        return FnsSyncOrchestrator(
            settingsStore = settingsStore,
            capsuleRepository = capsuleRepository,
            wsTransport = wsTransport,
            appVersionName = "1.0",
            noteSyncCursorStore = FnsNoteSyncCursorStore(app),
            fileSyncCursorStore = FnsFileSyncCursorStore(app),
            appFilesDir = app.filesDir,
        )
    }

    @Provides
    @Singleton
    fun provideFnsRealtimeSyncScheduler(
        settingsStore: TriggerSettingsStore,
        orchestrator: FnsSyncOrchestrator,
    ): FnsRealtimeSyncScheduler = FnsRealtimeSyncScheduler(settingsStore, orchestrator)
}
