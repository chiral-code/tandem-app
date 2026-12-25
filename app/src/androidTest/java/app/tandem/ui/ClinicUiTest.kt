package app.tandem.ui

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.program.ProgramCode
import app.tandem.core.program.ProgramLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ClinicUiTest : UiTestBase() {

    private fun type(label: String, text: String) {
        waitFor(label)
        rule.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performTextReplacement(text)
        rule.waitForIdle()
    }

    private fun openClinic() {
        tap("Settings")
        tap("Programs and clinicians")
        tap("For clinicians")
    }

    private fun makePin() {
        type("New PIN, 4 to 8 numbers", "4821")
        type("The same PIN again", "4821")
        tap("Set this PIN")
        waitFor("Profiles", timeoutMs = 60_000)
    }

    @Test
    fun aNewProfileStartsFreshAndSeesNothingOfTheFirst() {
        launch { ready(it).copy(name = "Robin", askToSaveGames = false) }
        openClinic()
        makePin()
        tap("Add a profile")
        type("Code or initials", "K.L.")
        tap("Add this profile")
        tap("Switch to K.L.")
        // Someone new sees their own setup first, not the other person's Home.
        waitFor("Set up", timeoutMs = 30_000)
        assertTrue(!exists("Robin", substring = true))
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        waitFor("Set up")
    }

    @Test
    fun theAreaLocksWhenTheAppLeavesTheScreen() {
        launch(::ready)
        openClinic()
        makePin()
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        waitFor("This part needs the clinician PIN.")
        type("PIN", "1111")
        tap("Open")
        waitFor("That isn't the PIN. Try again.", timeoutMs = 60_000)
        type("PIN", "4821")
        tap("Open")
        waitFor("Profiles", timeoutMs = 60_000)
    }

    @Test
    fun aCodeShowsItsLimitsFirstThenHoldsTheGamesPageToThem() {
        val code = ProgramCode.encode(ProgramLimits(games = setOf(Game.COLORS, Game.SEQUENCE), maxPairs = 2, minPaceSec = 6, seatedOnly = true))
        launch { ready(it).copy(askToSaveGames = false, game = Game.PATTERNS, gameOptions = GameOptions(pairs = 4), paceSec = 3) }
        tap("Settings")
        tap("Programs and clinicians")
        tap("Add a program code")
        type("Program code", code.dropLast(3))
        waitFor("Not a whole code yet", substring = true)
        type("Program code", code.lowercase())
        waitFor("This program sets")
        assertTrue(exists("Up to 2 pairs"))
        assertTrue(exists("Seated only"))
        tap("Use this program")
        waitFor("Remove this program")
        tap("Home"); tap("Start"); tap("Skip all")
        // The game that was picked isn't in the program, so an allowed one took its place.
        waitFor("Colors")
        waitFor("Your program has these games.")
        // Only the kinds of game that have one, and only the ones allowed in them.
        assertTrue(!exists("Finding a place"))
        tap("Remembering")
        assertTrue(exists("Sequence"))
        assertTrue(!exists("One Back"))
        tap("Spotting")
        assertEquals(0, rule.onAllNodesWithText("Patterns").fetchSemanticsNodes().size)
        tap("Next")
        tap("Pace")
        waitFor("6 seconds")
        rule.onNodeWithContentDescription("One second less rest").assertIsNotEnabled()
        tap("Start the game")
        waitFor("Here are your pairs")
    }
}
