package app.tandem.ui

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean

/** Listens to what the phone is playing while "Start the game" is tapped. */
@RunWith(AndroidJUnit4::class)
class StartChimeTest : UiTestBase() {

    @Test
    fun theChimePlaysWhenItIsOn() = assertEquals(true, chimeHeard(on = true))

    @Test
    fun soundIsOffUnlessSomeoneTurnsItOn() = assertEquals(false, chimeHeard(on = null))

    /** [on] null leaves the setting as it comes. */
    private fun chimeHeard(on: Boolean?): Boolean {
        launch { s -> ready(s).copy(askToSaveGames = false).let { if (on == null) it else it.copy(chime = on) } }
        tap("Start"); tap("Continue"); tap("Next")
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
            tap("Start the game")
            waitFor("Here are your pairs")
            // Longer than the chime takes to begin.
            val end = System.currentTimeMillis() + 3_000
            while (!heard.get() && System.currentTimeMillis() < end) Thread.sleep(50)
        } finally {
            audio.unregisterAudioPlaybackCallback(listener)
        }
        return heard.get()
    }
}
