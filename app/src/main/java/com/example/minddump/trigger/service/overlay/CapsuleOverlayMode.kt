package com.example.minddump.trigger.service.overlay

enum class CapsuleOverlayMode {
    /** Quick-capture input panel (default). */
    Input,

    /** Read-only feed from [com.example.minddump.feature.flashnote.ui.FlashCapsuleOverlayFeedRepository]. */
    Feed,
}

/** Default for [CapsuleOverlayController.show]; input is the primary, compatibility-first surface. */
fun defaultCapsuleOverlayShowMode(): CapsuleOverlayMode = CapsuleOverlayMode.Input

/**
 * When a feed overlay cannot attach, callers should fall back to full-screen input
 * (e.g. [com.example.minddump.feature.flashnote.ui.FlashNoteOverlayActivity]) instead of feed UI.
 */
fun capsuleOverlayFallbackToInputMode(): CapsuleOverlayMode = CapsuleOverlayMode.Input
