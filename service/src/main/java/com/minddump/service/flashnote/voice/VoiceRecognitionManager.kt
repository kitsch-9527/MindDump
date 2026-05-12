package com.minddump.service.flashnote.voice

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
 * Thin wrapper around [SpeechRecognizer] for system ASR fallback.
 *
 * Provides partial/final transcripts and RMS level via callbacks on the main thread.
 * Used when Sherpa-ONNX offline ASR is unavailable or fails.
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
                if (error == SpeechRecognizer.ERROR_CLIENT) return@deliverOnMain
                // Some engines only stream partial results; use last known partial as fallback
                if ((error == SpeechRecognizer.ERROR_NO_MATCH ||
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
     * @param hostContext Prefer a visible Activity context; some devices fail to bind
     *   the recognition service with only Application context.
     * @return false if the recognizer could not be created.
     */
    fun startListening(hostContext: Context, locale: Locale = Locale.getDefault()): Boolean {
        stopListening()
        val speech = SpeechRecognizer.createSpeechRecognizer(hostContext) ?: return false
        recognizer = speech
        lastPartialText = ""
        suppressListenerCallbacks = false
        speech.setRecognitionListener(listener)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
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
            try { stopListening() } catch (_: Exception) {}
            try { destroy() } catch (_: Exception) {}
        }
        recognizer = null
        lastPartialText = ""
        mainHandler.post { suppressListenerCallbacks = false }
    }

    private fun extractBestString(bundle: Bundle?): String? {
        val list = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return null
        return list.firstOrNull()
    }
}
