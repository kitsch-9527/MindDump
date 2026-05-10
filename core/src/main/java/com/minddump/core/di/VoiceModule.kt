package com.minddump.core.di

import android.content.Context
import com.minddump.core.voice.SherpaOfflineVoiceCapture
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object VoiceModule {
    @Provides @Singleton
    fun provideSherpaVoiceCapture(
        @ApplicationContext ctx: Context,
    ): SherpaOfflineVoiceCapture = SherpaOfflineVoiceCapture(ctx)
}
