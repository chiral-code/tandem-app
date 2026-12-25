package app.tandem.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.session.Rating
import app.tandem.data.StorageProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The Log holds real sessions only, and how they felt, however someone leaves. */
@RunWith(AndroidJUnit4::class)
class SessionLogUiTest : UiTestBase() {

    private fun saved() = runBlocking { StorageProvider.get(context).let { s -> s.db.log().sessions(s.profileId).first() } }

    private fun openPairs() {
        launch { ready(it).copy(askToSaveGames = false) }
        pairsFromHome()
    }

    private fun pairsFromHome() {
        waitFor("MOVE & REMEMBER")
        tap("Start"); tap("Skip all"); tap("Next"); tap("Start the game")
        waitFor("Here are your pairs")
    }

    @Test
    fun leavingBeforeStartSavesNothing() {
        openPairs()
        tap("Stop"); waitFor("Stop here?"); tap("End session")
        waitFor("MOVE & REMEMBER")
        assertTrue(!exists("How did that feel?"))
        // The phone's Back asks the same question.
        pairsFromHome()
        back()
        waitFor("Stop here?"); tap("End session")
        waitFor("MOVE & REMEMBER")
        Thread.sleep(1_000) // long enough for anything wrongly saved to show up
        assertEquals(0, saved().size)
    }

    @Test
    fun feelingWorseBeforeStartIsKept() {
        openPairs()
        tap("Stop"); waitFor("Stop here?"); tap("I feel worse, end now")
        waitFor("Session ended")
        rule.waitUntil(5_000) { saved().singleOrNull()?.feltWorse == true }
    }

    @Test
    fun howItFeltIsKeptWithoutDone() {
        launch { ready(it).copy(askToSaveGames = false) }
        startGameFromHome()
        tap("Stop"); waitFor("Stop here?"); tap("End session")
        waitFor("How did that feel?")
        tap("Easy")
        rule.waitUntil(5_000) { saved().singleOrNull()?.rating == Rating.EASY.name }
        // A change of mind counts, and the same session is updated, not added again.
        tap("Too much")
        back()
        waitFor("MOVE & REMEMBER")
        rule.waitUntil(5_000) { saved().singleOrNull()?.rating == Rating.TOO_MUCH.name }
    }
}
