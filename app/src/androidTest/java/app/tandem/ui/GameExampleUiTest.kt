package app.tandem.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tandem.core.game.Game
import app.tandem.core.game.GameDemo
import app.tandem.core.game.GameGroup
import app.tandem.core.game.Position
import app.tandem.data.Settings
import app.tandem.data.TextSize
import app.tandem.ui.components.GAME_EXAMPLE
import app.tandem.ui.components.animationsOff
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Picking a game shows a short example of it, between the games and the words about it. */
@RunWith(AndroidJUnit4::class)
class GameExampleUiTest : UiTestBase() {

    private var before = "1"

    @Before
    fun animationsOn() {
        before = android.provider.Settings.Global.getString(context.contentResolver, SCALE) ?: "1"
        animations("1")
    }

    @After
    fun animationsBack() = animations(before)

    private fun animations(scale: String) {
        // Read to the end, so the command has finished before the next line.
        val out = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("settings put global $SCALE $scale")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(out).use { it.readBytes() }
        val off = scale.toFloat() == 0f
        repeat(50) { if (animationsOff(context) == off) return else Thread.sleep(100) }
        error("the animation setting didn't change")
    }

    private fun openGames(setup: (Settings) -> Settings = { it }) {
        launch { setup(ready(it)) }
        tap("Start")
        tap("Skip all")
        waitFor("Pick a game")
    }

    private fun described(words: String) = rule.onAllNodesWithContentDescription(words, substring = true).fetchSemanticsNodes()

    private fun top(node: androidx.compose.ui.semantics.SemanticsNode) = node.positionInRoot.y

    @Test
    fun everyGameShowsItsExampleUnderThePills() {
        openGames()
        GameGroup.entries.forEach { group ->
            tap(group.title)
            Game.entries.filter { it.group == group }.forEach { game ->
                rule.onNode(hasText(game.title) and isSelectable()).performScrollTo().performClick()
                rule.waitForIdle()
                val example = GameDemo.of(game)
                val shown = described("Example of ${game.title}, in 3 steps.").single()
                val said = shown.config.getOrNull(SemanticsProperties.ContentDescription)!!.single()
                example.steps.forEach { assertTrue(said, said.contains(it.spoken)) }
                // Under every pill, above the words.
                val pills = Game.entries.filter { it.group == group }.map { g ->
                    pillTop(g.title)
                }
                assertTrue(pills.all { it < top(shown) })
                assertTrue(top(shown) < top(rule.onNodeWithText(game.detail, substring = true).fetchSemanticsNode()))
            }
        }
    }

    /** Where the pill with this name is: the first node with the words, since the text about the game comes after. */
    private fun pillTop(title: String): Float =
        rule.onAllNodes(hasText(title) and isSelectable()).fetchSemanticsNodes().first().positionInRoot.y

    @Test
    fun theExamplePausesAndStaysPausedInTheNextGame() {
        openGames()
        tap("Remembering")
        tap("Sequence")
        rule.onNodeWithContentDescription("Pause the example").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Play the example").assertExists()
        rule.onNodeWithText("One Back").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Play the example").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Pause the example").assertExists()
    }

    @Test
    fun withAnimationsOffItIsStillPicturesWithAPlayButton() {
        animations("0")
        openGames { it.copy(position = Position.SEATED, textSize = TextSize.LARGE) }
        tap("Switching and holding back")
        tap("Go / Hold")
        GameDemo.of(Game.GO_HOLD, Position.SEATED).steps.forEachIndexed { i, s ->
            assertEquals(1, described("Step ${i + 1} of 3. ${s.spoken}").size)
        }
        assertEquals("nothing moves until it is asked to", 0, described("Pause the example").size)
        rule.onNodeWithContentDescription("Play the example").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, described("Example of Go / Hold").size)
        rule.onNodeWithContentDescription("Stop the example and show it as still pictures").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, described("Step 1 of 3.").size)
        rule.onNodeWithTag(GAME_EXAMPLE).assertExists()
    }

    @Test
    fun aClosedRowHasNoExample() {
        openGames()
        assertEquals(0, rule.onAllNodesWithTag(GAME_EXAMPLE).fetchSemanticsNodes().size)
        tap("Remembering")
        waitFor("Tap one to see how it's played.")
        assertEquals("nothing picked here yet", 0, rule.onAllNodesWithTag(GAME_EXAMPLE).fetchSemanticsNodes().size)
    }

    private companion object {
        const val SCALE = android.provider.Settings.Global.ANIMATOR_DURATION_SCALE
    }
}
