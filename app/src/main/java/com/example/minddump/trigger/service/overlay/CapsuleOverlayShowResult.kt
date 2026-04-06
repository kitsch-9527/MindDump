package com.example.minddump.trigger.service.overlay

sealed class CapsuleOverlayShowResult {
    data object Success : CapsuleOverlayShowResult()
    data object UnsupportedApi : CapsuleOverlayShowResult()
    data object OverlayPermissionDenied : CapsuleOverlayShowResult()
    data object AttachFailed : CapsuleOverlayShowResult()
    data object WrongThread : CapsuleOverlayShowResult()
}
