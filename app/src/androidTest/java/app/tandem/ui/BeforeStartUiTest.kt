package app.tandem.ui

import android.content.pm.ActivityInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.down
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.data.FontChoice
import app.tandem.data.db.LogMapping
import app.tandem.data.StorageProvider
import app.tandem.data.TextSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** One question at a time between Start and the games. */
@RunWith(AndroidJUnit4::class)
class BeforeStartUiTest : UiTestBase() {

    private fun savedDays() = runBlocking {
        StorageProvider.get(context).let { s -> s.db.log().checkIns(s.profileId).first() }.map(LogMapping::checkIn)
    }

    private fun selected(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected)

    private fun press(name: String, times: Int = 1) =
        repeat(times) { rule.onNodeWithContentDescription(name).performScrollTo().performClick(); rule.waitForIdle() }

    @Test
    fun answersTickMoveOnAndAreSaved() {
        launch(::ready)
        tap("Start")
        waitFor("How is your energy?")
        rule.onNodeWithText("Some").performClick()
        waitFor("Any brain fog?")
        assertTrue(exists("2 of 3"))
        // A word, then back to the same question.
        tap("Add a word about today")
        waitFor("Any words that fit?")
        assertTrue("fog has its own question", !exists("Foggy") || rule.onNodeWithText("Foggy").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == false)
        tap("Sore"); tap("Done")
        waitFor("Your word: Sore")
        tap("A bit")
        waitFor("How much today?")
        rule.waitUntil(5_000) { savedDays().singleOrNull()?.let { it.energy == Energy.SOME && it.fog == Fog.A_BIT && it.feelings == listOf(Feeling.SORE) } == true }
        // Back goes one question at a time, and shows what was said.
        back()
        waitFor("Any brain fog?")
        assertEquals(true, selected("A bit"))
        back()
        assertEquals(true, selected("Some"))
        // Skipping something tapped by mistake takes it back.
        tap("Skip this one"); tap("Skip this one")
        waitFor("How much today?")
        rule.waitUntil(5_000) { savedDays().single().let { it.energy == null && it.fog == null } }
        repeat(3) { back() }
        waitFor("MOVE & REMEMBER")
    }

    @Test
    fun anAnswerFromEarlierTodayIsKept() {
        launch(::ready)
        tap("Start"); tap("Low"); tap("Foggy")
        waitFor("How much today?")
        rule.waitUntil(5_000) { savedDays().singleOrNull()?.fog == Fog.FOGGY }
        repeat(3) { back() }
        tap("Start")
        waitFor("Keep this answer")
        assertEquals(true, selected("Low"))
        tap("Keep this answer"); tap("Keep this answer")
        waitFor("How much today?")
        assertEquals(Energy.LOW to Fog.FOGGY, savedDays().single().let { it.energy to it.fog })
    }

    @Test
    fun oneNumberMinutesOrCues() {
        launch { ready(it).copy(askToSaveGames = false, paceSec = 1) }
        tap("Start"); tap("Skip this one"); tap("Skip this one")
        // A number of cues is offered first.
        waitFor("cues")
        tap("Minutes")
        waitFor("minutes")
        assertTrue(exists("10"))
        press("One minute less", 9)
        assertTrue(exists("1") && exists("minute"))
        rule.onNodeWithContentDescription("One minute less").assertIsNotEnabled()
        tap("Cues")
        waitFor("cues")
        assertTrue(exists("20"))
        press("One cue fewer", 7)
        waitFor("13")
        // Holding keeps counting, and letting go doesn't add one more.
        rule.onNodeWithContentDescription("One cue more").performTouchInput { down(center) }
        rule.waitUntil(8_000) { exists("16") }
        rule.onNodeWithContentDescription("One cue more").performTouchInput { up() }
        rule.waitForIdle()
        val held = (16..18).first { exists("$it") }
        // Each side keeps its own number, also after stepping back a question.
        tap("Minutes")
        assertTrue(exists("1"))
        tap("Cues")
        back(); tap("Skip this one")
        waitFor("$held")
        // And the session is that many cues, then it ends.
        press("One cue fewer", held - 2)
        waitFor("2")
        tap("Continue"); tap("Next"); tap("Start the game")
        waitFor("Stop")
        tap("Start")
        repeat(2) {
            rule.waitUntil(15_000) { circleShows() && !betweenCues() }
            tapCircle()
        }
        waitFor("Session done")
        assertTrue(exists("You picked 2 cues") && exists("2 cues done"))
    }

    @Test
    fun everythingCanBeReachedWithLargeTextAndSideways() {
        launch { ready(it).copy(font = FontChoice.OPEN_DYSLEXIC, textSize = TextSize.EXTRA_LARGE) }
        tap("Start")
        listOf(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE).forEach { way ->
            rotate(way)
            waitFor("How is your energy?")
            listOf("Good", "Some", "Low", "Skip this one").forEach { node(it).assertIsDisplayed() }
            tap("Skip this one")
            listOf("Clear", "A bit", "Foggy", "Add a word about today").forEach { node(it).assertIsDisplayed() }
            tap("Skip this one")
            listOf("Minutes", "Cues", "Stop any time. A short session is a whole session.", "No set amount", "Continue").forEach { node(it).assertIsDisplayed() }
            rule.onNodeWithContentDescription("One cue more").performScrollTo().assertIsDisplayed()
            back(); back()
        }
    }
}
