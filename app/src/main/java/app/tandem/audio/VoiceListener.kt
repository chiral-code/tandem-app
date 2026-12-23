package app.tandem.audio

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Listens for "done" using Android's on-device recognizer only (Android 12+).
 * Where on-device recognition is missing, voice is not offered at all, so no
 * audio ever leaves the phone. Tap always works.
 */
class VoiceListener(private val context: Context, private val onDone: () -> Unit) {

    private var recognizer: SpeechRecognizer? = null
    private var active = false

    /**
     * When set, whole phrases go here instead of listening for "done": the recall card uses it.
     * Only finished phrases are passed on, so nothing is heard twice.
     */
    var onPhrases: ((List<String>) -> Unit)? = null

    fun start() {
        if (!isAvailable(context) || active) return
        active = true
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).apply {
                setRecognitionListener(listener)
            }
        }
        listen()
    }

    fun stop() {
        active = false
        recognizer?.cancel()
    }

    fun destroy() {
        active = false
        recognizer?.destroy()
        recognizer = null
    }

    private fun listen() {
        if (!active) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        runCatching { recognizer?.startListening(intent) }
    }

    private fun heard(bundle: Bundle?): Boolean {
        val words = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        return words.any { phrase -> matchesDone(phrase) }
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            val phrases = onPhrases
            if (phrases != null) {
                phrases(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())
            } else if (heard(results)) {
                onDone()
            }
            listen()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (onPhrases == null && heard(partialResults)) {
                recognizer?.cancel()
                onDone()
                listen()
            }
        }

        override fun onError(error: Int) {
            // No speech, timeouts and the like: just listen again, quietly.
            if (error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) listen() else active = false
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        private val DONE_WORDS = setOf("done", "dun", "don")

        fun matchesDone(phrase: String): Boolean =
            phrase.lowercase().split(Regex("[^a-z]+")).any { it in DONE_WORDS }

        fun isAvailable(context: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }
}
