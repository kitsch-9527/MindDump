package com.example.minddump.feature.capture.domain

sealed class CaptureResult {
    data class Success(val noteId: Long) : CaptureResult()
    data class Failure(val throwable: Throwable) : CaptureResult()
}
