package app.tandem.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Turns one spoken phrase into text for a text box, with Android's on-device recognizer only
 * (Android 12 and newer). It listens once per tap and stops by itself when the person does.
 */
class Dictation(private val context: Context) {

    enum class End { HEARD, NOTHING_HEARD, NOT_ON_THIS_PHONE }

    private var recognizer: SpeechRecognizer? = null

    /** [onText] may come several times as the words are worked out, each time with all of them so far. */
    fun listen(onText: (String) -> Unit, onEnd: (End) -> Unit) {
        stop()
        if (!VoiceListener.isAvailable(context)) return onEnd(End.NOT_ON_THIS_PHONE)
        val r = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() ?: return onEnd(End.NOT_ON_THIS_PHONE)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            private fun first(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

            override fun onPartialResults(partialResults: Bundle?) { first(partialResults)?.let(onText) }

            override fun onResults(results: Bundle?) {
                val words = first(results)
                words?.let(onText)
                finish(if (words == null) End.NOTHING_HEARD else End.HEARD)
            }

            override fun onError(error: Int) = finish(
                // 12 and 13: the phone has no speech files for this language.
                if (error == 12 || error == 13) End.NOT_ON_THIS_PHONE else End.NOTHING_HEARD,
            )

            private fun finish(end: End) {
                if (recognizer !== r) return
                stop()
                onEnd(end)
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        runCatching {
            r.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true),
            )
        }.onFailure { stop(); onEnd(End.NOTHING_HEARD) }
    }

    fun stop() {
        val r = recognizer ?: return
        recognizer = null
        runCatching { r.cancel(); r.destroy() }
    }

    companion object {
        /**
         * What the box holds once [heard] is in. A search is replaced, since people search for one
         * thing at a time; anything else is added after what was already typed.
         */
        fun fill(before: String, heard: String, replace: Boolean): String {
            val words = heard.trim().trimEnd('.', '?', '!', ',')
            return if (replace || before.isBlank()) words else before.trimEnd() + " " + words
        }
    }
}
