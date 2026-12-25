package app.tandem.ui

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean

/** Listens to what the phone is playing from "Start the game" to the first cue. */
@RunWith(AndroidJUnit4::class)
class StartChimeTest : UiTestBase() {

    @Test
    fun theChimeWaitsForStartUnderThePairs() = listening { heard ->
        open(chime = true)
        tap("Start the game")
        waitFor("Here are your pairs")
        assertFalse("quiet while the pairs show", soon(heard))
        tap("Start")
        assertTrue("chimes as the first cue appears", soon(heard))
        assertTrue(circleShows())
    }

    @Test
    fun withPairsOffItPlaysWhenTheGameOpens() = listening { heard ->
        open(chime = true, pairs = false)
        tap("Start the game")
        assertTrue(soon(heard))
        assertTrue(circleShows())
    }

    @Test
    fun soundIsOffUnlessSomeoneTurnsItOn() = listening { heard ->
        open(chime = null)
        tap("Start the game")
        waitFor("Here are your pairs")
        tap("Start")
        assertFalse(soon(heard))
        assertTrue(circleShows())
    }

    /** [chime] null leaves the setting as it comes. */
    private fun open(chime: Boolean?, pairs: Boolean = true) {
        launch { s -> ready(s).copy(askToSaveGames = false, pairHints = pairs).let { if (chime == null) it else it.copy(chime = chime) } }
        tap("Start"); tap("Skip all"); tap("Next")
    }

    /** Waits longer than the chime takes to begin. */
    private fun soon(heard: AtomicBoolean): Boolean {
        val end = System.currentTimeMillis() + 3_000
        while (!heard.get() && System.currentTimeMillis() < end) Thread.sleep(50)
        return heard.get()
    }

    private fun listening(test: (AtomicBoolean) -> Unit) {
        val audio = context.getSystemService(AudioManager::class.java)
        val heard = AtomicBoolean(false)
        val listener = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
                val chime = configs.any {
                    it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA &&
                        it.audioAttributes.contentType == AudioAttributes.CONTENT_TYPE_SONIFICATION
                }
                if (chime) heard.set(true)
            }
        }
        audio.registerAudioPlaybackCallback(listener, Handler(Looper.getMainLooper()))
        try {
            test(heard)
        } finally {
            audio.unregisterAudioPlaybackCallback(listener)
        }
    }
}
