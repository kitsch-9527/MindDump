package com.minddump.core.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.ReminderRepository
import com.minddump.core.data.jot.JotBlockBuilder
import com.minddump.core.data.local.CapsuleMediaItemDao
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.data.local.PendingRemoteDeletionDao
import com.minddump.core.data.local.ReminderDao
import com.minddump.core.data.local.TodoItemDao
import com.minddump.core.data.media.AttachmentStore
import com.minddump.core.data.media.CapsuleMediaManager
import com.minddump.core.data.sync.CapsuleSyncHelper
import com.minddump.core.data.todo.CapsuleTodoManager
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.sync.core.FnsFileSyncCursorStore
import com.minddump.core.sync.core.FnsNoteSyncCursorStore
import com.minddump.core.sync.core.FnsRealtimeSyncScheduler
import com.minddump.core.sync.core.FnsSyncOrchestrator
import com.minddump.core.sync.ws.FnsWebSocketSecExtensionsSanitizerInterceptor
import com.minddump.core.sync.ws.FnsWebSocketTransport
import com.minddump.core.trigger.data.TriggerRouterImpl
import com.minddump.core.trigger.data.VolumeKeyTriggerManager
import com.minddump.core.trigger.domain.TriggerRouter
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import com.minddump.core.voice.VoiceCapture
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideJotBlockBuilder(): JotBlockBuilder = JotBlockBuilder()

    @Provides
    @Singleton
    fun provideCapsuleMediaManager(
        capsuleDao: FlashCapsuleDao,
        mediaItemDao: CapsuleMediaItemDao,
        pendingRemoteDeletionDao: PendingRemoteDeletionDao,
        @ApplicationContext context: Context,
        jotBlockBuilder: JotBlockBuilder,
    ): CapsuleMediaManager = CapsuleMediaManager(
        capsuleDao = capsuleDao,
        mediaItemDao = mediaItemDao,
        pendingRemoteDeletionDao = pendingRemoteDeletionDao,
        appFilesDir = context.filesDir,
        jotBlockBuilder = jotBlockBuilder,
    )

    @Provides
    @Singleton
    fun provideAttachmentStore(
        @ApplicationContext context: Context,
    ): AttachmentStore = AttachmentStore(appFilesDir = context.filesDir)

    @Provides
    @Singleton
    fun provideCapsuleSyncHelper(
        capsuleDao: FlashCapsuleDao,
        pendingRemoteDeletionDao: PendingRemoteDeletionDao,
    ): CapsuleSyncHelper = CapsuleSyncHelper(
        capsuleDao = capsuleDao,
        pendingRemoteDeletionDao = pendingRemoteDeletionDao,
    )

    @Provides
    @Singleton
    fun provideCapsuleTodoManager(
        todoItemDao: TodoItemDao,
        capsuleDao: FlashCapsuleDao,
    ): CapsuleTodoManager = CapsuleTodoManager(
        todoItemDao = todoItemDao,
        capsuleDao = capsuleDao,
    )

    @Provides
    @Singleton
    fun provideCapsuleRepository(
        capsuleDao: FlashCapsuleDao,
        todoItemDao: TodoItemDao,
        mediaItemDao: CapsuleMediaItemDao,
        pendingRemoteDeletionDao: PendingRemoteDeletionDao,
        @ApplicationContext context: Context,
        jotBlockBuilder: JotBlockBuilder,
        capsuleMediaManager: CapsuleMediaManager,
        capsuleSyncHelper: CapsuleSyncHelper,
        capsuleTodoManager: CapsuleTodoManager,
    ): CapsuleRepository = CapsuleRepository(
        capsuleDao = capsuleDao,
        todoItemDao = todoItemDao,
        mediaItemDao = mediaItemDao,
        pendingRemoteDeletionDao = pendingRemoteDeletionDao,
        appFilesDir = context.filesDir,
        jotBlockBuilder = jotBlockBuilder,
        capsuleMediaManager = capsuleMediaManager,
        capsuleSyncHelper = capsuleSyncHelper,
        capsuleTodoManager = capsuleTodoManager,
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
    fun provideFnsNoteSyncCursorStore(
        @ApplicationContext ctx: Context,
    ): FnsNoteSyncCursorStore = FnsNoteSyncCursorStore(ctx)

    @Provides
    @Singleton
    fun provideFnsFileSyncCursorStore(
        @ApplicationContext ctx: Context,
    ): FnsFileSyncCursorStore = FnsFileSyncCursorStore(ctx)

    @Provides
    @Singleton
    fun provideFnsSyncOrchestrator(
        settingsStore: TriggerSettingsStore,
        capsuleRepository: CapsuleRepository,
        wsTransport: FnsWebSocketTransport,
        noteSyncCursorStore: FnsNoteSyncCursorStore,
        fileSyncCursorStore: FnsFileSyncCursorStore,
        @ApplicationContext ctx: Context,
    ): FnsSyncOrchestrator = FnsSyncOrchestrator(
        settingsStore = settingsStore,
        capsuleRepository = capsuleRepository,
        wsTransport = wsTransport,
        appVersionName = "1.0",
        noteSyncCursorStore = noteSyncCursorStore,
        fileSyncCursorStore = fileSyncCursorStore,
        appFilesDir = ctx.applicationContext.filesDir,
    )

    @Provides
    @Singleton
    fun provideFnsRealtimeSyncScheduler(
        settingsStore: TriggerSettingsStore,
        orchestrator: FnsSyncOrchestrator,
    ): FnsRealtimeSyncScheduler = FnsRealtimeSyncScheduler(settingsStore, orchestrator)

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

    @Provides
    @Singleton
    fun provideVolumeKeyTriggerManager(): VolumeKeyTriggerManager = VolumeKeyTriggerManager()

    @Provides
    @Singleton
    fun provideTriggerRouter(): TriggerRouter = TriggerRouterImpl()
}
