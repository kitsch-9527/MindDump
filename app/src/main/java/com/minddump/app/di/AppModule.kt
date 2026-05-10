package com.minddump.app.di

import android.content.Context
import com.minddump.service.a11y.recovery.BootRecoveryCoordinator
import com.minddump.service.a11y.recovery.BootRecoveryStateStore
import com.minddump.service.settings.AccessibilityStatusChecker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAccessibilityStatusChecker(
        @ApplicationContext context: Context,
    ): AccessibilityStatusChecker = AccessibilityStatusChecker(context)

    @Provides
    @Singleton
    fun provideBootRecoveryStateStore(
        @ApplicationContext context: Context,
    ): BootRecoveryStateStore = BootRecoveryStateStore(context)

    @Provides
    @Singleton
    fun provideBootRecoveryCoordinator(
        checker: AccessibilityStatusChecker,
        store: BootRecoveryStateStore,
    ): BootRecoveryCoordinator = BootRecoveryCoordinator(checker, store)
}
