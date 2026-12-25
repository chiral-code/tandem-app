package app.tandem.ui

import android.content.pm.ActivityInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.data.TextSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppFlowTest : UiTestBase() {

    @Test
    fun onboardingWalksThroughToHome() {
        launch()
        tap("Set up")
        waitFor("Your privacy")
        tap("Got it")
        waitFor("Font and text size")
        tap("Continue")
        waitFor("Do these all look different to you?")
        tap("Color-blind palette")
        tap("Continue")
        waitFor("How do you move best?")
        tap("Wheelchair")
        tap("Continue")
        waitFor("Choose a starting level")
        tap("Continue")
        waitFor("Feeling worse afterwards")
        tap("Start using Tandem")
        waitFor("MOVE & REMEMBER")
        // Home is just the greeting and Start; the check-in comes after Start.
        assertTrue(!exists("How are you arriving today?"))
        tap("Start")
        waitFor("How are you arriving today?")
        assertTrue(exists("How much today?"))
        // A time or a number of cues: both rows are there.
        assertTrue(exists("10 min"))
        assertTrue(exists("20 cues"))
        // Plus and minus pick the exact number, starting from wherever the quick pick was.
        tap("15 cues")
        rule.onNodeWithContentDescription("One cue fewer").performScrollTo()
        repeat(2) { rule.onNodeWithContentDescription("One cue fewer").performClick(); rule.waitForIdle() }
        waitFor("13 cues")
        // Picking a time lets go of the cues.
        tap("10 min")
        rule.onNodeWithContentDescription("No number of cues picked").assertExists()
    }

    @Test
    fun saveAGameThenPlayItAgain() {
        launch(::ready)
        tap("Start")
        tap("Continue")
        tap("Next")
        tap("Start the game")
        waitFor("Save this game for next time?")
        rule.onNodeWithText("Colored Shapes, 3 pairs").performTextReplacement("Morning shapes")
        tap("Save")
        // The answers were skipped on Before we begin, so the session starts without asking again.
        waitFor("Stop")
        assertTrue(!exists("Quick check-in"))
        tap("Stop")
        waitFor("Stop here?")
        tap("End session")
        waitFor("How did that feel?")
        tap("About right")
        tap("Done")
        waitFor("MOVE & REMEMBER")
        tap("Start")
        tap("Continue")
        waitFor("Your saved games")
        assertTrue(exists("Morning shapes"))
        // The same setup again: no question this time.
        tap("Next")
        tap("Start the game")
        waitFor("Stop")
        assertTrue(!exists("Save this game for next time?"))
    }

    @Test
    fun repsArePickedPerExerciseAndThePairsScreenNamesNoKeys() {
        launch { ready(it).copy(askToSaveGames = false, game = app.tandem.core.game.Game.COLORS) }
        tap("Start")
        tap("Continue")
        tap("Next")
        tap("Your pairs")
        val more = rule.onNodeWithContentDescription("One rep more, Marching in place")
        val fewer = rule.onNodeWithContentDescription("One rep fewer, Marching in place")
        more.performScrollTo()
        fewer.assertIsNotEnabled()
        repeat(14) { more.performClick(); rule.waitForIdle() }
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("15 reps per cue").fetchSemanticsNodes().isNotEmpty() }
        more.assertIsNotEnabled()
        tap("Start the game")
        waitFor("Here are your pairs")
        // Just the color and the exercise: the name is there for screen readers only.
        assertTrue(!exists("Teal"))
        assertTrue(rule.onAllNodesWithContentDescription("Teal").fetchSemanticsNodes().isNotEmpty())
        assertTrue(exists("15 reps", substring = true))
        // Fifteen reps are still one tap.
        tap("Start")
        rule.waitUntil(15_000) { circleShows() }
        tapCircle()
        rule.waitUntil(5_000) { betweenCues() }
    }

    @Test
    fun gamesArePickedOnOneScreenAndSetUpOnTheNext() {
        launch(::ready)
        tap("Start")
        tap("Continue")
        waitFor("Pick a game")
        // Four folded rows. Each says what it asks of you before it is opened.
        app.tandem.core.game.GameGroup.entries.forEach { g ->
            assertTrue(g.title, exists(g.title) && exists(g.detail))
            assertEquals("Collapsed", rowState(g.title))
        }
        assertTrue(!exists("Patterns"))
        // Nothing about setting up is here.
        listOf("Your pairs", "Pace", "Extras", "Start the game").forEach { assertTrue(it, !exists(it)) }
        tap("Spotting")
        tap("Colors")
        waitFor("Challenges you to match a color", substring = true)
        waitFor("Picked: Colors")
        // Opening another row folds this one, and the tapped row stays where it was.
        rule.onNodeWithText("Switching and holding back").performScrollTo()
        val before = rule.onNodeWithText("Switching and holding back").fetchSemanticsNode().positionInRoot.y
        tap("Switching and holding back")
        assertEquals("Collapsed", rowState("Spotting"))
        val after = rule.onNodeWithText("Switching and holding back").fetchSemanticsNode().positionInRoot.y
        assertTrue("moved from $before to $after", after <= before + 1f)
        tap("Next")
        // Colors points to Settings for the palette, and has no options of its own.
        waitFor("turn on the color-blind palette in Settings", substring = true)
        assertTrue(!exists("Game options"))
        assertTrue(!exists("What cues show"))
        assertTrue(exists("4 seconds between cues"))
    }

    @Test
    fun goingBackAndForthKeepsEveryChoice() {
        launch(::ready)
        tap("Start")
        tap("Continue")
        tap("Remembering")
        tap("One Back")
        tap("Next")
        waitFor("One cue back")
        tap("Game options")
        rule.onNodeWithContentDescription("Two cues back").performClick()
        tap("What cues show")
        tap("Just color")
        tap("Pace")
        rule.onNodeWithContentDescription("One second more rest").performScrollTo().performClick()
        waitFor("5 seconds")
        tap("Pace")
        // The phone's own Back, to the games and even further, then forward again.
        back()
        waitFor("Picked: One Back")
        assertEquals("the row that was open still is", "Expanded", rowState("Remembering"))
        back()
        waitFor("Before we begin")
        tap("Continue")
        waitFor("Picked: One Back")
        tap("Next")
        waitFor("Two cues back")
        assertTrue(exists("Just color"))
        assertTrue(exists("5 seconds between cues"))
    }

    private fun rowState(title: String): String =
        rule.onNodeWithText(title).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test
    fun sessionRestStopSummaryAndLog() {
        launch { ready(it).copy(paceSec = 2, askToSaveGames = false) }
        startGameFromHome()
        // Skip through the first round to reach rest.
        repeat(8) {
            rule.waitUntil(15_000) { exists("Skip this one") && !betweenCues() }
            tap("Skip this one")
        }
        waitFor("Rest. Start when you are ready.")
        // Stop: always there, always asks first.
        tap("Stop")
        waitFor("Stop here?")
        tap("End session")
        waitFor("How did that feel?")
        // Nothing was done: a kind line, and no ideas for next time until it's rated.
        assertTrue(exists("You showed up today", substring = true))
        assertTrue(!exists("An idea for next time"))
        tap("About right")
        tap("Done")
        waitFor("MOVE & REMEMBER")
        tap("Log")
        waitFor("My check-ins")
        waitFor("sessions done")
    }

    @Test
    fun paceGoesDownToNoRestAtAll() {
        launch { ready(it).copy(paceSec = 1, askToSaveGames = false) }
        tap("Start"); tap("Continue"); tap("Next")
        waitFor("1 second between cues")
        tap("Pace")
        rule.onNodeWithContentDescription("One second less rest").performScrollTo().performClick()
        waitFor("0 seconds")
        // An open row leaves its summary out.
        tap("Pace")
        waitFor("0 seconds between cues")
        tap("Start the game")
        waitFor("Stop")
        tap("Start")
        waitFor("Cue 1 of 8", substring = true)
        // Two taps at once: the second one must not use up a cue nobody has seen.
        val done = circle().fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        rule.runOnUiThread { done(); done() }
        rule.waitForIdle()
        assertTrue("straight to the next cue", exists("Cue 2 of 8", substring = true) && !betweenCues())
        for (cue in 2..7) {
            Thread.sleep(900)
            tapCircle()
            assertTrue("cue $cue", exists("Cue ${cue + 1} of 8", substring = true) && !betweenCues())
        }
        // The end of a round still gets its words before the rest screen.
        Thread.sleep(900)
        tapCircle()
        assertTrue(betweenCues())
        waitFor("Rest. Start when you are ready.")
    }

    @Test
    fun showTheExerciseKeepsTheCircleStill() {
        launch { ready(it).copy(askToSaveGames = false, textSize = TextSize.EXTRA_LARGE) }
        startGameFromHome()
        val before = circle().fetchSemanticsNode().boundsInRoot
        assertTrue(!exists("Hide"))
        tap("Show the exercise")
        waitFor("Hide")
        assertTrue(!exists("Show the exercise"))
        assertEquals(before, circle().fetchSemanticsNode().boundsInRoot)
        tap("Hide")
        waitFor("Show the exercise")
        assertEquals(before, circle().fetchSemanticsNode().boundsInRoot)
        // Open or not, the circle is still Done.
        tap("Show the exercise")
        tapCircle()
        rule.waitUntil(5_000) { betweenCues() }
        // The exercise goes with the cue, and the circle still hasn't moved.
        assertTrue(!exists("Hide"))
        assertEquals(before, circle().fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun settingsAndDeleteAll() {
        launch(::ready)
        tap("Settings")
        waitFor("Theme")
        // Everything is folded, and the rows about the person come first and say what is set.
        assertTrue(exists("Made for you"))
        assertTrue(exists("Not set yet, so every move shows"))
        tap("How you move best")
        tap("Wheelchair")
        tap("How you move best")
        waitFor("Wheelchair")
        // The color check sits with the switch that changes the colors.
        tap("Telling colors apart")
        assertTrue(exists("Do these all look different to you?"))
        assertTrue(exists("Color-blind palette"))
        tap("Theme")
        tap("Light")
        // Setup can be gone through again without losing anything.
        tap("Go through setup again")
        waitFor("Step 1 of 5", substring = true)
        repeat(3) { tap("Continue") }
        waitFor("Choose a starting level")
        // No two levels read the same.
        rule.waitUntil(15_000) { exists("no equipment. ", substring = true) }
        val levels = rule.onAllNodesWithText("no equipment. ", substring = true, useUnmergedTree = true).fetchSemanticsNodes()
            .map { n -> n.config[SemanticsProperties.Text].joinToString(" ") }
        assertEquals(4, levels.distinct().size)
        tap("Continue")
        tap("Done")
        // It ends where it began.
        waitFor("Made for you")
        assertTrue(!exists("MOVE & REMEMBER"))
        tap("Privacy")
        tap("Delete all my data")
        waitFor("Delete all your data?")
        tap("Delete everything")
        waitFor("Set up")
    }

    @Test
    fun sessionFitsBothOrientationsAtLargeText() {
        launch { ready(it).copy(textSize = TextSize.LARGE, askToSaveGames = false) }
        startGameFromHome()
        tapCircle()
        rule.waitUntil(15_000) { exists("Cue 2 of 8", substring = true) }
        checkSessionControlsShow()
        rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        // Turning the phone keeps the session where it was.
        waitFor("Cue 2 of 8", substring = true)
        checkSessionControlsShow()
        rotate(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        waitFor("Cue 2 of 8", substring = true)
        checkSessionControlsShow()
    }

    @Test
    fun twiceTheSystemFontSizeWithLargeText() {
        shell("settings put system font_scale 2.0")
        try {
            launch { ready(it).copy(textSize = TextSize.LARGE, askToSaveGames = false) }
            waitFor("Start")
            rule.onAllNodesWithText("Start").onFirst().assertIsDisplayed()
            startGameFromHome()
            checkSessionControlsShow()
            rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
            waitFor("Stop")
            checkSessionControlsShow()
        } finally {
            shell("settings put system font_scale 1.0")
        }
    }

    private fun checkSessionControlsShow() {
        rule.onNodeWithText("Stop").assertIsDisplayed()
        circle().assertIsDisplayed()
        rule.onNodeWithText("Skip this one").assertIsDisplayed()
    }

}
