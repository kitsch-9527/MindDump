package com.example.minddump.settings.speech

import java.io.File

data class SherpaOnnxOfflineAsrModelFiles(
    val model: File,
    val tokens: File,
)

/**
 * Resolves `model.int8.onnx` / `model.onnx` + `tokens.txt` for the bundled Sherpa offline ASR package
 * ([SherpaOnnxModelInstaller.MODEL_DIR_NAME]).
 */
fun resolveSherpaOnnxOfflineAsrModelFiles(modelDir: File): SherpaOnnxOfflineAsrModelFiles? {
    val tokens = File(modelDir, "tokens.txt").takeIf { it.isFile && it.length() > 0 } ?: return null
    val int8 = File(modelDir, "model.int8.onnx").takeIf { it.isFile && it.length() > 0 }
    val fp32 = File(modelDir, "model.onnx").takeIf { it.isFile && it.length() > 0 }
    val model = int8 ?: fp32 ?: return null
    return SherpaOnnxOfflineAsrModelFiles(model = model, tokens = tokens)
}
