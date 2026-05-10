package com.minddump.service

import com.minddump.core.data.local.ReminderDao
import com.minddump.core.data.local.FlashCapsuleDao
import com.minddump.core.settings.TriggerSettingsStore
import com.minddump.core.trigger.data.VolumeKeyTriggerManager
import com.minddump.core.trigger.domain.TriggerRouter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ServiceComponent
import dagger.hilt.android.scopes.ServiceScoped

@Module
@InstallIn(ServiceComponent::class)
object ServiceModule {

    @Provides
    @ServiceScoped
    fun provideVolumeKeyTriggerManager(): VolumeKeyTriggerManager = VolumeKeyTriggerManager()
}
