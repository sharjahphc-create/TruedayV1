package com.example.data.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Offline-preferring wrapper around Android's built-in SpeechRecognizer.
 * Prefers on-device recognition on Android 12+ (API 31+) when available, streams
 * live partial transcripts and voice-volume RMS updates, and signals a safe
 * fallback to RecognizerIntent.ACTION_RECOGNIZE_SPEECH whenever needed.
 */
class VoiceDictationController(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onRmsNormalized: (Float) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit,
    private val onRequestIntentFallback: () -> Unit
) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var usingOnDeviceRecognizer: Boolean = false
    private var activeListening: Boolean = false

    fun startListening() {
        stopAndReleaseInternal()

        val created = createPreferredRecognizer()
        if (created == null) {
            onListeningChanged(false)
            onRmsNormalized(0f)
            onRequestIntentFallback()
            return
        }

        val (recognizer, isOnDevice) = created
        speechRecognizer = recognizer
        usingOnDeviceRecognizer = isOnDevice

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                activeListening = true
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                // Typical SpeechRecognizer rmsdB spans ~[-2f, 10f]
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                onRmsNormalized(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                onRmsNormalized(0f)
            }

            override fun onError(error: Int) {
                val wasOnDevice = usingOnDeviceRecognizer
                stopAndReleaseInternal()
                onListeningChanged(false)
                onRmsNormalized(0f)

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        onErrorMessage("Didn't catch any speech. Tap the mic to try again.")
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        onErrorMessage("Microphone permission is required for voice dictation.")
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        onErrorMessage("Speech recognizer is busy. Please try again.")
                    }
                    SpeechRecognizer.ERROR_AUDIO -> {
                        onErrorMessage("Unable to access the device microphone.")
                    }
                    // On-device model missing, service disconnected, or client/network error -> safe Intent fallback
                    else -> {
                        if (wasOnDevice) {
                            onRequestIntentFallback()
                        } else {
                            onRequestIntentFallback()
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                stopAndReleaseInternal()
                onListeningChanged(false)
                onRmsNormalized(0f)

                if (spoken.isNotBlank()) {
                    onFinalText(spoken)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                if (partial.isNotBlank()) {
                    onPartialText(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = buildRecognizerIntent(prompt = null)
        val started = runCatching {
            recognizer.startListening(intent)
            activeListening = true
            onListeningChanged(true)
            true
        }.getOrDefault(false)

        if (!started) {
            stopAndReleaseInternal()
            onListeningChanged(false)
            onRmsNormalized(0f)
            onRequestIntentFallback()
        }
    }

    fun stopListening() {
        if (activeListening) {
            runCatching { speechRecognizer?.stopListening() }
        }
        stopAndReleaseInternal()
        onListeningChanged(false)
        onRmsNormalized(0f)
    }

    fun destroy() {
        stopAndReleaseInternal()
    }

    private fun stopAndReleaseInternal() {
        activeListening = false
        val current = speechRecognizer
        speechRecognizer = null
        if (current != null) {
            runCatching { current.cancel() }
            runCatching { current.destroy() }
        }
    }

    private fun createPreferredRecognizer(): Pair<SpeechRecognizer, Boolean>? {
        // 1. Prefer Android 12+ on-device SpeechRecognizer when available
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val onDeviceAvailable = runCatching {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            }.getOrDefault(false)
            if (onDeviceAvailable) {
                val recognizer = runCatching {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                }.getOrNull()
                if (recognizer != null) {
                    return recognizer to true
                }
            }
        }

        // 2. Fallback to standard system SpeechRecognizer (still requesting offline preference)
        val available = runCatching {
            SpeechRecognizer.isRecognitionAvailable(context)
        }.getOrDefault(false)
        if (available) {
            val recognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(context)
            }.getOrNull()
            if (recognizer != null) {
                return recognizer to false
            }
        }

        return null
    }

    companion object {
        fun buildRecognizerIntent(prompt: String?): Intent {
            return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (!prompt.isNullOrBlank()) {
                    putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
                }
            }
        }

        fun canHandleSpeechIntent(context: Context): Boolean {
            return runCatching {
                val intent = buildRecognizerIntent(prompt = null)
                intent.resolveActivity(context.packageManager) != null
            }.getOrDefault(false)
        }
    }
}
