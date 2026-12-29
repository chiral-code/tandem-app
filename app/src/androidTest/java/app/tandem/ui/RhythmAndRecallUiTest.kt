package app.tandem.ui

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.session.CuesMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RhythmAndRecallUiTest : UiTestBase() {

    private fun said(text: String, substring: Boolean = false) =
        rule.onAllNodesWithContentDescription(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

    private fun circleSays(): String = circle().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")

    @Test
    fun onABeatCuesComeByThemselvesAndWaitBehindTheStopQuestion() {
        launch { ready(it).copy(askToSaveGames = false, game = Game.COLORS, cuesMove = CuesMove.ON_A_BEAT, beatSec = 4, roundSec = 60) }
        startGameFromHome()
        // Nothing to tap: the circle is only a picture, and the line says so.
        circle().assertHasNoClickAction()
        waitFor("The next cue comes by itself", substring = true)
        waitFor("Cue 2 of 75", substring = true, timeoutMs = 20_000)
        tap("Stop")
        waitFor("Stop here?")
        val at = (1..15).first { exists("Cue $it of 75", substring = true) }
        Thread.sleep(9_000)
        rule.waitForIdle()
        assertTrue("the beat waits while someone decides", exists("Cue $at of 75", substring = true))
        tap("Keep going")
        waitFor("Cue ${at + 1} of 75", substring = true, timeoutMs = 20_000)
    }

    @Test
    fun onABeatNothingIsMissedWhileOutOfTheApp() {
        launch { ready(it).copy(askToSaveGames = false, game = Game.COLORS, cuesMove = CuesMove.ON_A_BEAT, beatSec = 8, roundSec = 120) }
        startGameFromHome()
        fun cue() = (1..15).first { exists("Cue $it of 75", substring = true) }
        val before = cue()
        moveTo(Lifecycle.State.CREATED)
        // Long enough for three cues, if the beat were still running.
        Thread.sleep(26_000)
        moveTo(Lifecycle.State.RESUMED)
        waitFor("Cue ", substring = true)
        val after = cue()
        // One may pass on the way out or on the way back in.
        assertTrue("went from cue $before to cue $after while away", after - before <= 1)
    }

    @Test
    fun countAndRecallAsksForTheListAndNeverShowsAScore() {
        launch { ready(it).copy(askToSaveGames = false, game = Game.COUNT_RECALL, paceSec = 2) }
        tap("Start"); tap("Skip all"); tap("Next"); tap("Start the game")
        waitFor("Here is your move")
        tap("Start")
        val shown = mutableListOf<String>()
        repeat(3) {
            rule.waitUntil(20_000) { circleShows() && !betweenCues() }
            shown += circleSays()
            tapCircle()
        }
        waitFor("What were they, in order?", timeoutMs = 20_000)
        assertTrue(!exists("This includes any you skipped."))
        // One wrong on purpose, to see that nothing is said about it.
        tapChoice(shown[0]); tapChoice(shown[1]); tap("Undo"); tapChoice(shown[1])
        tapChoice(if (shown[2] == "Nine") "One" else "Nine")
        waitFor("Thanks. Here they are.")
        assertTrue(said("Place 3: ${shown[2]}"))
        listOf("wrong", "correct", "score", "%", "right").forEach { assertTrue(it, !exists(it, substring = true)) }
        tap("Continue")
        waitFor("Cue 4 of 45", substring = true)
    }

    @Test
    fun showMeAlwaysGivesTheAnswerAndTheSessionCarriesOn() {
        launch {
            ready(it).copy(askToSaveGames = false, game = Game.SEQUENCE, paceSec = 2, gameOptions = GameOptions(pairs = 4, sequenceLength = 7))
        }
        startGameFromHome()
        // Seven small cues fit, and are all read out.
        assertEquals(7, circleSays().split(", then ").size)
        repeat(8) {
            rule.waitUntil(20_000) { exists("Skip this one") && !betweenCues() }
            tap("Skip this one")
        }
        waitFor("What were they, in order?", timeoutMs = 20_000)
        assertTrue(said("Place 7: empty"))
        assertTrue("empty places show nothing", !exists("7"))
        // They were skipped, and the card says those are in the list.
        assertTrue(exists("This includes any you skipped."))
        tap("Show me")
        waitFor("Thanks. Here they are.")
        assertTrue(exists("This includes any you skipped."))
        assertTrue(!said("Place 7: empty"))
        tap("Continue")
        waitFor("Rest. Start when you are ready.")
    }

    @Test
    fun theNewOptionsAreOnTheGamesPage() {
        launch(::ready)
        tap("Start"); tap("Skip all"); tap("Remembering"); tap("Count and Recall"); tap("Next"); tap("Game options")
        waitFor("How many at a time")
        tap("Letters")
        tap("Pace")
        tap("On a beat")
        waitFor("How long before a rest")
        assertTrue(exists("3 seconds"))
        rule.onNodeWithContentDescription("One second more").performClick()
        waitFor("4 seconds")
        tap("Extras")
        // It always asks, and has no reps to challenge, so neither switch is there to confuse anyone.
        assertTrue(!exists("Recall card"))
        assertTrue(!exists("Reps challenge"))
        back(); tap("Spotting"); tap("Colored Shapes"); tap("Next"); tap("Extras")
        waitFor("Recall card")
    }

    private fun tapChoice(words: String) {
        // Filled places say "Place 1: Seven", so the plain word is only ever the button.
        rule.onAllNodesWithContentDescription(words).onFirst().assertHasClickAction().performClick()
        rule.waitForIdle()
    }
}
