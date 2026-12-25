package app.tandem.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Your pairs goes up to twenty, one at a time, and a game that needs fewer says so. */
@RunWith(AndroidJUnit4::class)
class ManyPairsTest : UiTestBase() {

    private fun more() = rule.onNodeWithContentDescription("One pair more")

    private fun openPairs(game: Game, pairs: Int) {
        launch { ready(it).copy(askToSaveGames = false, game = game, gameOptions = GameOptions(pairs = pairs)) }
        tap("Start"); tap("Skip all"); tap("Next"); tap("Your pairs")
    }

    @Test
    fun picturesGoUpToTwentyAndPlay() {
        openPairs(Game.PICTURES, 18)
        repeat(2) {
            more().performScrollTo().assertIsEnabled().performClick()
            rule.waitForIdle()
        }
        assertTrue(exists("20 pairs"))
        more().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Change the exercise for Envelope").performScrollTo()
        tap("Start the game")
        waitFor("Here are your pairs")
        tap("Start")
        assertTrue(circleShows())
        tapCircle()
        rule.waitUntil(15_000) { !betweenCues() }
        assertTrue(circleShows())
    }

    @Test
    fun colorsStopAtSixAndSayWhy() {
        openPairs(Game.COLORS, 20)
        assertTrue(exists("6 pairs"))
        more().performScrollTo().assertIsNotEnabled()
        assertTrue(exists("Up to 6 here", substring = true))
        rule.onNodeWithContentDescription("One pair fewer").performClick()
        rule.waitForIdle()
        assertTrue(exists("5 pairs"))
        more().assertIsEnabled()
    }
}