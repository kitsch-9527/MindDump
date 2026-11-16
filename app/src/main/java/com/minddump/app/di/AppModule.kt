package com.minddump.app.di

import android.content.Context
import com.minddump.service.a11y.recovery.BootRecoveryCoordinator
import com.minddump.service.a11y.recovery.BootRecoveryStateStore
import com.minddump.service.settings.AccessibilityStatusChecker
import com.minddump.service.settings.AndroidPermissionProbes
import com.minddump.service.settings.PermissionSettingsNavigator
import com.minddump.service.settings.PermissionStatusReader
import com.minddump.service.settings.RuntimePermissionHistory
import com.minddump.service.settings.SharedPreferencesRuntimePermissionHistory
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

    @Provides
    @Singleton
    fun provideRuntimePermissionHistory(
        @ApplicationContext context: Context,
    ): RuntimePermissionHistory = SharedPreferencesRuntimePermissionHistory(context)

    @Provides
    @Singleton
    fun providePermissionStatusReader(
        @ApplicationContext context: Context,
        checker: AccessibilityStatusChecker,
        history: RuntimePermissionHistory,
    ): PermissionStatusReader = PermissionStatusReader(
        probes = AndroidPermissionProbes(context, checker),
        history = history,
    )

    @Provides
    @Singleton
    fun providePermissionSettingsNavigator(
        @ApplicationContext context: Context,
    ): PermissionSettingsNavigator = PermissionSettingsNavigator(context)
}
