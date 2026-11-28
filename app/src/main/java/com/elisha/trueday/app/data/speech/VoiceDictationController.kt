package com.elisha.trueday.app.data.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Strictly on-device wrapper around Android's built-in SpeechRecognizer (Android 12+ / API 31+).
 *
 * Privacy guarantee:
 * - Only uses SpeechRecognizer.createOnDeviceSpeechRecognizer(context).
 * - Never falls back to SpeechRecognizer.createSpeechRecognizer(context) or
 *   RecognizerIntent.ACTION_RECOGNIZE_SPEECH (which may route audio to cloud servers).
 * - Streams live partial transcripts and voice-volume RMS updates locally on the device.
 */
class VoiceDictationController(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onRmsNormalized: (Float) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var activeListening: Boolean = false

    fun startListening() {
        stopAndReleaseInternal()

        val recognizer = createOnDeviceRecognizerOrNull()
        if (recognizer == null) {
            onListeningChanged(false)
            onRmsNormalized(0f)
            onErrorMessage(
                "On-device voice dictation isn't available on this phone. You can type anytime."
            )
            return
        }

        speechRecognizer = recognizer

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
                stopAndReleaseInternal()
                onListeningChanged(false)
                onRmsNormalized(0f)
                onErrorMessage(errorMessageForCode(error))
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

        val intent = buildOnDeviceRecognizerIntent()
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
            onErrorMessage(
                "Could not start on-device voice dictation. Check that an offline language pack is installed in Android Settings."
            )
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

    private fun createOnDeviceRecognizerOrNull(): SpeechRecognizer? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return null
        }
        val available = runCatching {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        }.getOrDefault(false)
        if (!available) return null

        return runCatching {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        }.getOrNull()
    }

    companion object {
        // Explicit numeric values for API 31+ language errors so error mapping works cleanly at compile & test time
        internal const val ERROR_CODE_LANGUAGE_NOT_SUPPORTED = 12
        internal const val ERROR_CODE_LANGUAGE_UNAVAILABLE = 13

        /**
         * Returns true ONLY when the phone runs Android 12+ (API 31+) and reports
         * that an on-device speech recognizer is available.
         */
        fun isOnDeviceRecognitionAvailable(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return false
            }
            return runCatching {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            }.getOrDefault(false)
        }

        fun buildOnDeviceRecognizerIntent(): Intent {
            return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
        }

        internal fun errorMessageForCode(error: Int): String = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                "Didn't catch any speech. Tap the mic to try again."

            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Microphone permission is required for on-device voice dictation."

            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "On-device speech recognizer is busy. Please try again."

            SpeechRecognizer.ERROR_AUDIO ->
                "Unable to access the device microphone."

            ERROR_CODE_LANGUAGE_NOT_SUPPORTED,
            ERROR_CODE_LANGUAGE_UNAVAILABLE ->
                "No offline voice language pack is installed for your language. Download one in Android Settings or type instead."

            else ->
                "On-device voice dictation isn't ready right now. You can keep typing anytime."
        }
    }
}
