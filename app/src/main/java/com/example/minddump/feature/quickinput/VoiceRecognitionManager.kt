package com.example.minddump.feature.quickinput

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Thin wrapper around [SpeechRecognizer] for quick voice capture.
 *
 * [AUTO] User taps mic / starts listening.
 * [OUT] Partial/final transcripts delivered via callbacks on the main thread.
 */
class VoiceRecognitionManager(
    context: Context,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onError: (Int) -> Unit,
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            onError(error)
        }

        override fun onResults(results: Bundle?) {
            val text = extractBestString(results) ?: return
            if (text.isNotBlank()) onFinalText(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = extractBestString(partialResults) ?: return
            if (text.isNotBlank()) onPartialText(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(locale: Locale = Locale.getDefault()) {
        stopListening()
        val speech = SpeechRecognizer.createSpeechRecognizer(appContext) ?: return
        recognizer = speech
        speech.setRecognitionListener(listener)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        speech.startListening(intent)
    }

    fun stopListening() {
        recognizer?.run {
            try {
                stopListening()
            } catch (_: Exception) {
            }
            try {
                destroy()
            } catch (_: Exception) {
            }
        }
        recognizer = null
    }

    private fun extractBestString(bundle: Bundle?): String? {
        val list = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return null
        return list.firstOrNull()
    }
}
