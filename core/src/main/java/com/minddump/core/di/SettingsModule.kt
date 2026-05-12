package com.minddump.core.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.trigger.data.TriggerRouterImpl
import com.minddump.core.trigger.data.VolumeKeyTriggerManager
import com.minddump.core.trigger.domain.TriggerManager
import com.minddump.core.trigger.domain.TriggerRouter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SettingsModule {

    @Provides
    @Singleton
    fun provideTriggerSettingsStore(dataStore: DataStore<Preferences>): TriggerSettingsStore =
        TriggerSettingsStore(dataStore)

    @Provides
    @Singleton
    fun provideTriggerManager(): TriggerManager = VolumeKeyTriggerManager()

    @Provides
    @Singleton
    fun provideTriggerRouter(): TriggerRouter = TriggerRouterImpl()
}
