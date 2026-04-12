package com.example.minddump.feature.quickinput

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
    private val onRmsDecibel: ((Float) -> Unit)? = null,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    /** Some engines stream hypotheses only through partial results; keep the latest for fallback. */
    private var lastPartialText: String = ""
    private var suppressListenerCallbacks: Boolean = false

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            val cb = onRmsDecibel ?: return
            deliverOnMain { cb(rmsdB) }
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            deliverOnMain {
                if (suppressListenerCallbacks) return@deliverOnMain
                // Teardown / rapid restart often surfaces as ERROR_CLIENT; do not surface as user-visible failure.
                if (error == SpeechRecognizer.ERROR_CLIENT) return@deliverOnMain
                if (
                    (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                    lastPartialText.isNotBlank()
                ) {
                    val text = lastPartialText.trim()
                    lastPartialText = ""
                    onFinalText(text)
                    return@deliverOnMain
                }
                onError(error)
            }
        }

        override fun onResults(results: Bundle?) {
            deliverOnMain {
                if (suppressListenerCallbacks) return@deliverOnMain
                val fromBundle = extractBestString(results)?.trim().orEmpty()
                val text = fromBundle.ifBlank { lastPartialText.trim() }
                lastPartialText = ""
                if (text.isNotBlank()) onFinalText(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            deliverOnMain {
                if (suppressListenerCallbacks) return@deliverOnMain
                val text = extractBestString(partialResults)?.trim() ?: return@deliverOnMain
                if (text.isBlank()) return@deliverOnMain
                lastPartialText = text
                onPartialText(text)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun deliverOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    /**
     * @param hostContext Prefer the visible [android.app.Activity]; some devices fail to bind
     * the recognition service when only [android.app.Application] is used.
     * @return false if the engine could not be created (caller should exit "listening" UI).
     */
    fun startListening(hostContext: Context, locale: Locale = Locale.getDefault()): Boolean {
        stopListening()
        val speech = SpeechRecognizer.createSpeechRecognizer(hostContext) ?: return false
        recognizer = speech
        lastPartialText = ""
        suppressListenerCallbacks = false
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
        return true
    }

    fun stopListening() {
        suppressListenerCallbacks = true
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
        lastPartialText = ""
        // Late listener callbacks (e.g. after destroy) should not flip UI or show errors.
        mainHandler.post { suppressListenerCallbacks = false }
    }

    private fun extractBestString(bundle: Bundle?): String? {
        val list = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return null
        return list.firstOrNull()
    }
}
