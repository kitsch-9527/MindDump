package com.example.minddump.di

import android.content.Context
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.capsule.data.ReminderRepository
import com.example.minddump.feature.flashnote.ui.FlashCapsuleOverlayFeedRepository
import com.example.minddump.feature.capsule.data.local.FlashCapsuleDao
import com.example.minddump.feature.capsule.data.local.ReminderDao
import com.example.minddump.feature.capsule.data.local.TodoItemDao
import com.example.minddump.feature.capsule.data.local.CapsuleMediaItemDao
import com.example.minddump.feature.notification.ReminderScheduler
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.data.local.FlashNoteDao
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import com.example.minddump.feature.flashnote.ui.MarkwonFactory
import com.example.minddump.settings.data.local.SINGLETON_SETTINGS_ID
import com.example.minddump.trigger.data.TriggerRouterImpl
import com.example.minddump.trigger.domain.TriggerRouter

object RepositoryModule {
    @Volatile
    private var database: MindDumpDatabase? = null

    @Volatile
    private var markwonFactory: MarkwonFactory? = null

    fun provideTriggerRouter(): TriggerRouter = TriggerRouterImpl()

    fun provideMindDumpDatabase(context: Context): MindDumpDatabase {
        return database ?: synchronized(this) {
            database ?: MindDumpDatabase.create(context.applicationContext).also { database = it }
        }
    }

    fun provideFlashNoteDao(context: Context): FlashNoteDao =
        provideMindDumpDatabase(context).flashNoteDao()

    fun provideFlashCapsuleDao(context: Context): FlashCapsuleDao =
        provideMindDumpDatabase(context).flashCapsuleDao()

    fun provideReminderDao(context: Context): ReminderDao =
        provideMindDumpDatabase(context).reminderDao()

    fun provideTodoItemDao(context: Context): TodoItemDao =
        provideMindDumpDatabase(context).todoItemDao()

    fun provideCapsuleMediaItemDao(context: Context): CapsuleMediaItemDao =
        provideMindDumpDatabase(context).capsuleMediaItemDao()

    fun provideFlashNoteRepository(context: Context): FlashNoteRepository =
        FlashNoteRepository(provideFlashNoteDao(context))

    fun provideCapsuleRepository(context: Context): CapsuleRepository {
        val app = context.applicationContext
        val db = provideMindDumpDatabase(app)
        return CapsuleRepository(
            db,
            db.flashCapsuleDao(),
            db.todoItemDao(),
            db.capsuleMediaItemDao(),
            app.filesDir,
            shouldAutoCleanupImages = {
                db.triggerSettingsDao().getById(SINGLETON_SETTINGS_ID)?.autoCleanupImages ?: true
            },
        )
    }

    fun provideReminderScheduler(context: Context): ReminderScheduler =
        ReminderScheduler(context.applicationContext)

    fun provideReminderRepository(context: Context): ReminderRepository {
        val app = context.applicationContext
        return ReminderRepository(
            provideReminderDao(app),
            provideFlashCapsuleDao(app),
            provideReminderScheduler(app),
        )
    }

    fun provideFlashCapsuleOverlayFeedRepository(context: Context): FlashCapsuleOverlayFeedRepository {
        val app = context.applicationContext
        return FlashCapsuleOverlayFeedRepository(
            provideCapsuleRepository(app),
            provideReminderRepository(app),
        )
    }

    fun provideMarkwonFactory(context: Context): MarkwonFactory {
        val app = context.applicationContext
        return markwonFactory ?: synchronized(this) {
            markwonFactory ?: MarkwonFactory(app).also { markwonFactory = it }
        }
    }
}
