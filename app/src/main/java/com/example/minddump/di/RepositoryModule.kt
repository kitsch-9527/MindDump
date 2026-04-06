package com.example.minddump.di

import android.content.Context
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.flashnote.data.local.FlashNoteDao
import com.example.minddump.feature.flashnote.data.local.MindDumpDatabase
import com.example.minddump.trigger.data.TriggerRouterImpl
import com.example.minddump.trigger.domain.TriggerRouter

object RepositoryModule {
    @Volatile
    private var database: MindDumpDatabase? = null

    fun provideTriggerRouter(): TriggerRouter = TriggerRouterImpl()

    fun provideMindDumpDatabase(context: Context): MindDumpDatabase {
        return database ?: synchronized(this) {
            database ?: MindDumpDatabase.create(context.applicationContext).also { database = it }
        }
    }

    fun provideFlashNoteDao(context: Context): FlashNoteDao =
        provideMindDumpDatabase(context).flashNoteDao()

    fun provideFlashNoteRepository(context: Context): FlashNoteRepository =
        FlashNoteRepository(provideFlashNoteDao(context))
}
