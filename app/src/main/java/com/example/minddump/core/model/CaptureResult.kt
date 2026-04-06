package com.example.minddump.core.model

import com.example.minddump.core.common.error.ErrorCode

sealed interface CaptureResult {
    data object Success : CaptureResult

    data class Failure(
        val errorCode: ErrorCode,
        val message: String? = null
    ) : CaptureResult
}
