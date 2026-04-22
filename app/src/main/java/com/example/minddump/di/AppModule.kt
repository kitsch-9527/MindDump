package com.example.minddump.di

import android.content.Context
import com.example.minddump.a11y.recovery.BootRecoveryCoordinator
import com.example.minddump.a11y.recovery.BootRecoveryStateStore
import com.example.minddump.feature.capture.domain.SubmitCaptureUseCase
import com.example.minddump.feature.capsule.data.CapsuleRepository
import com.example.minddump.feature.capsule.data.ReminderRepository
import com.example.minddump.feature.editor.domain.LoadDraftUseCase
import com.example.minddump.feature.editor.domain.PublishDraftUseCase
import com.example.minddump.feature.editor.domain.UpdateDraftUseCase
import com.example.minddump.feature.flashnote.data.FlashNoteRepository
import com.example.minddump.feature.sharednote.data.CapsuleNoteGateway
import com.example.minddump.feature.sharednote.data.DefaultCapsuleNoteGateway
import com.example.minddump.feature.flashnote.ui.FlashCapsuleOverlayFeedRepository
import com.example.minddump.settings.AccessibilityStatusChecker
import com.example.minddump.settings.TriggerSettingsStore
import com.example.minddump.trigger.domain.TriggerRouter

object AppModule {
    private var appContext: Context? = null

    val triggerRouter: TriggerRouter by lazy {
        RepositoryModule.provideTriggerRouter()
    }

    val settingsStore: TriggerSettingsStore by lazy {
        TriggerSettingsStore(requireContext())
    }

    val accessibilityStatusChecker: AccessibilityStatusChecker by lazy {
        AccessibilityStatusChecker(requireContext())
    }

    val bootRecoveryStateStore: BootRecoveryStateStore by lazy {
        BootRecoveryStateStore(requireContext())
    }

    val bootRecoveryCoordinator: BootRecoveryCoordinator by lazy {
        BootRecoveryCoordinator(
            checker = accessibilityStatusChecker,
            store = bootRecoveryStateStore
        )
    }

    val flashNoteRepository: FlashNoteRepository by lazy {
        RepositoryModule.provideFlashNoteRepository(requireContext())
    }

    val capsuleRepository: CapsuleRepository by lazy {
        RepositoryModule.provideCapsuleRepository(requireContext())
    }

    val capsuleNoteGateway: CapsuleNoteGateway by lazy {
        DefaultCapsuleNoteGateway(capsuleRepository)
    }

    val loadDraftUseCase: LoadDraftUseCase by lazy {
        LoadDraftUseCase(capsuleNoteGateway)
    }

    val submitCaptureUseCase: SubmitCaptureUseCase by lazy {
        SubmitCaptureUseCase(capsuleNoteGateway)
    }

    val updateDraftUseCase: UpdateDraftUseCase by lazy {
        UpdateDraftUseCase(capsuleNoteGateway)
    }

    val publishDraftUseCase: PublishDraftUseCase by lazy {
        PublishDraftUseCase(capsuleNoteGateway)
    }

    val reminderRepository: ReminderRepository by lazy {
        RepositoryModule.provideReminderRepository(requireContext())
    }

    val flashCapsuleOverlayFeedRepository: FlashCapsuleOverlayFeedRepository by lazy {
        RepositoryModule.provideFlashCapsuleOverlayFeedRepository(requireContext())
    }

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    private fun requireContext(): Context {
        return checkNotNull(appContext) {
            "AppModule.init(context) must be called before accessing dependencies."
        }
    }
}
