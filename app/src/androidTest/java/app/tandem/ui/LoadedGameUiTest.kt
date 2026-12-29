package app.tandem.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.program.ProgramLimits
import app.tandem.data.DesignedGame
import app.tandem.data.GameCode
import app.tandem.data.GameLink
import app.tandem.data.GameSetup
import app.tandem.data.Settings
import app.tandem.data.StorageProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A game from a QR code: its title page, the check-in, then the game in sentences, then the session. */
@RunWith(AndroidJUnit4::class)
class LoadedGameUiTest : UiTestBase() {

    private val setup = GameSetup.from(
        Settings(
            game = Game.SEQUENCE, gameOptions = GameOptions(pairs = 3, sequenceLength = 2),
            slotMoves = List(20) { listOf("march", "squat", "toe_taps")[it % 3] }, slotReps = List(20) { if (it == 1) 2 else 1 }, paceSec = 3,
        ),
    )
    private val code = GameCode.encode(DesignedGame("Kitchen counter", setup))

    /** As a phone's camera or browser does it, while Tandem is open. */
    private fun openLink(link: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        rule.waitForIdle()
    }

    /** Taps [words] inside the sentence that holds them, as a finger does. */
    private fun tapWords(sentence: String, words: String) {
        waitFor(sentence)
        val node = rule.onAllNodesWithText(sentence).onFirst().performScrollTo()
        val layouts = mutableListOf<TextLayoutResult>()
        val read = node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!
        rule.runOnIdle { read(layouts) }
        val at = sentence.indexOf(words)
        val box = layouts.single().getBoundingBox(at + words.length / 2)
        node.performTouchInput { click(Offset(box.center.x, box.center.y)) }
        rule.waitForIdle()
    }

    @Test
    fun aScannedGameHasATitlePageACheckInAndIsWrittenOutBeforeItStarts() {
        launchFrom(GameLink.forQr(code)) { ready(it).copy(askToSaveGames = false, game = Game.PICTURES) }
        waitFor("Kitchen counter")
        assertTrue(exists("FROM A QR CODE"))
        assertTrue(exists("This is the game you loaded from a QR code.\nReady when you are."))
        tap("Start")
        waitFor("How is your energy?")
        tap("Skip all")
        // No game picking: the game is there, in sentences.
        waitFor("This is the game you loaded from a QR code.")
        assertFalse(exists("Pick a game"))
        assertTrue(exists("You remember 2\u00A0cues at a time."))
        assertTrue(exists("When you finish one, you rest for 3\u00A0seconds before the next."))
        assertFalse(exists("Undo my changes"))
        tap("Start the game")
        waitFor("Here are your pairs")
    }

    @Test
    fun underlinedWordsOpenTheirChoiceAndTheGameCanGoBackAsItCame() {
        launch { ready(it).copy(askToSaveGames = false) }
        openLink("tandem://game/${code.replace("-", "")}")
        waitFor("Kitchen counter")
        assertTrue(exists("This is the game you opened from a link.\nReady when you are."))
        tap("Start"); waitFor("How is your energy?"); tap("Skip all")

        tapWords("You remember 2\u00A0cues at a time.", "2\u00A0cues")
        waitFor("Cues at a time")
        rule.onNodeWithContentDescription("4 cues at a time").performClick()
        tap("Done")
        waitFor("You remember 4\u00A0cues at a time.")

        // An exercise goes straight to the list to pick from, and back.
        val purple = rule.onAllNodesWithText("Purple circle means", substring = true).onFirst().fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text
        tapWords(purple, purple.removePrefix("Purple circle means ").substringBeforeLast(","))
        rule.waitUntil(15_000) { rule.onAllNodesWithContentDescription("Pick a move for Purple circle").fetchSemanticsNodes().isNotEmpty() }
        back()
        waitFor("You remember 4\u00A0cues at a time.")

        tap("Undo my changes")
        waitFor("You remember 2\u00A0cues at a time.")
    }

    @Test
    fun aGameWithANumberOfCuesIsThatLong() {
        val three = GameCode.encode(DesignedGame("Kitchen counter", GameSetup.from(Settings(game = Game.COLORS, paceSec = 1, cues = 3))))
        launchFrom(GameLink.forQr(three)) { ready(it).copy(askToSaveGames = false, cues = 25) }
        waitFor("Kitchen counter")
        tap("Start"); waitFor("How is your energy?")
        tap("Skip this one"); tap("Skip this one")
        waitFor("How much today?")
        assertTrue("it opens on the game's number", exists("3") && exists("cues"))
        tap("Continue")
        tapWords("The game is 3\u00A0cues long.", "3\u00A0cues")
        waitFor("Number of cues")
        rule.onNodeWithContentDescription("One cue fewer").performClick()
        tap("Done")
        waitFor("The game is 2\u00A0cues long.")
        tap("Start the game")
        waitFor("2 cues")
        tap("Start")
        repeat(2) {
            rule.waitUntil(15_000) { circleShows() && !betweenCues() }
            tapCircle()
        }
        waitFor("Session done")
        assertTrue(exists("You picked 2 cues"))
    }

    @Test
    fun aColorCanBePickedAndSwapsWithTheOneItTakes() {
        launch { ready(it).copy(askToSaveGames = false, game = Game.COLORED_SHAPES) }
        tap("Start"); tap("Skip all"); tap("Next"); tap("Your pairs")
        rule.onNodeWithContentDescription("Purple circle").performScrollTo().performClick()
        waitFor("Orange")
        tap("Blue")
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Blue circle").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("the two swapped", rule.onAllNodesWithContentDescription("Purple square").fetchSemanticsNodes().isNotEmpty())
        tap("Use the usual colors")
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Purple circle").fetchSemanticsNodes().isNotEmpty() }
        // Teal is far from the first three, so it comes in and purple waits.
        tap("Teal")
        rule.onNodeWithContentDescription("Teal circle").performScrollTo().performClick()
        tap("Start the game")
        waitFor("Here are your pairs")
        assertTrue(rule.onAllNodesWithText("Teal circle", substring = true).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithContentDescription("Teal circle", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun aGameWaitsForSetupAndABrokenOneSaysSo() {
        launchFrom(GameLink.forQr(code)) { it }
        // New to the app: setup comes first, and the title page does not jump in.
        rule.waitForIdle()
        Thread.sleep(800)
        assertFalse(exists("Kitchen counter"))
        closeApp()

        launchFrom(GameLink.forQr(code.dropLast(4))) { ready(it) }
        waitFor("This game didn\u2019t come through")
        assertFalse(exists("Start"))
        tap("Go to Home")
        waitFor("MOVE & REMEMBER")
    }

    @Test
    fun aGameOutsideSomeonesProgramIsNotStarted() {
        launch { ready(it) }
        kotlinx.coroutines.runBlocking {
            val s = StorageProvider.get(context)
            app.tandem.data.Clinic(s.db).setOwnProgram(s.profileId, ProgramLimits(games = setOf(Game.COLORS)))
        }
        openLink(GameLink.forQr(code))
        waitFor("Kitchen counter")
        waitFor("Your program doesn\u2019t include Sequence", substring = true)
        assertFalse(exists("Start"))
    }
}
