package app.tandem.audio

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Spoken cues and affirmations. Uses only voices that run on the phone, so no
 * text leaves the device. If no on-device voice exists, it stays quiet.
 * Speech is a little slow and never at full volume.
 */
class Speaker(context: Context) {
    private var ready = false
    private var initDone = false
    private var pending: Pair<String, (() -> Unit)?>? = null
    private val main = Handler(Looper.getMainLooper())
    private var onDone: (() -> Unit)? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS && pickLocalVoice()
        initDone = true
        if (ready) {
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = finished()

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = finished()
                override fun onError(utteranceId: String?, errorCode: Int) = finished()
            })
            pending?.let { (text, done) -> say(text, done) }
        } else {
            pending?.second?.let { main.post(it) }
        }
        pending = null
    }

    private fun finished() {
        val done = onDone
        onDone = null
        done?.let { main.post(it) }
    }

    private fun pickLocalVoice(): Boolean {
        val voices = runCatching { tts.voices }.getOrNull().orEmpty()
        val local = voices.filter { !it.isNetworkConnectionRequired }
        val preferred = local.firstOrNull { it.locale.language == Locale.getDefault().language }
            ?: local.firstOrNull()
            ?: return false
        tts.voice = preferred
        tts.setSpeechRate(0.9f)
        return true
    }

    /** Speaks [text], replacing anything still being said. [done] runs once speech ends, or at once if it can't speak. */
    fun say(text: String, done: (() -> Unit)? = null) {
        if (!ready) {
            // Still starting up: keep the latest line. No voice at all: carry on in silence.
            if (initDone) done?.let { main.post(it) } else pending = text to done
            return
        }
        onDone = done
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0.8f)
        }
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "tandem-${System.nanoTime()}")
        if (result != TextToSpeech.SUCCESS) finished()
    }

    fun stop() {
        onDone = null
        pending = null
        runCatching { tts.stop() }
    }

    fun shutdown() {
        stop()
        tts.shutdown()
    }
}
