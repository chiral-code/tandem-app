package app.tandem.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import app.tandem.data.DesignedGame
import app.tandem.data.GameCode
import app.tandem.data.GameSetup
import app.tandem.data.SavedGames
import app.tandem.data.Settings
import app.tandem.data.StorageProvider
import app.tandem.data.TextSize
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Small things that once left people guessing: a reason beside a grey button, a word kept whole. */
@RunWith(AndroidJUnit4::class)
class LittleThingsUiTest : UiTestBase() {

    private val setup = GameSetup.from(Settings(game = Game.SEQUENCE))

    private fun saveOne(name: String) = runBlocking {
        val s = StorageProvider.get(context)
        SavedGames(s.db.savedGames(), s.profileId).save(name, setup)
    }

    private fun toGames() { tap("Start"); tap("Skip all"); waitFor("Your saved games") }

    @Test
    fun aSavedGameKeepsItsNameUntilItIsGivenAnother() {
        launch { ready(it).copy(askToSaveGames = false) }
        saveOne("Evening walk")
        toGames()
        tap("Edit")
        rule.onNodeWithContentDescription("Rename Evening walk").performClick()
        val box = rule.onNode(hasSetTextAction() and hasText("Evening walk"))
        box.performTextReplacement("")
        waitFor("It needs a name. Cancel keeps the old one.")
        rule.onNodeWithText("Save name").assertIsNotEnabled()
        // Three emoji are three letters, and none is ever cut in half.
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        rule.onNode(hasSetTextAction()).performTextReplacement(family.repeat(3))
        waitFor("3 of 40 letters")
        rule.onNode(hasSetTextAction()).performTextReplacement(family.repeat(50))
        waitFor("That's the longest a name can be.")
        assertEquals(family.repeat(40), rule.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.onNode(hasSetTextAction()).performTextReplacement("Morning walk")
        rule.onNodeWithText("Save name").assertIsEnabled()
        tap("Save name")
        waitFor("Morning walk")
    }

    @Test
    fun aGameTheyAlreadyHaveSaysSo() {
        launch { ready(it).copy(askToSaveGames = false) }
        saveOne("Evening walk")
        toGames()
        tap("Add a game code")
        rule.onNode(hasSetTextAction() and hasText("Game code")).performTextReplacement(GameCode.encode(DesignedGame("From the clinic", setup)))
        waitFor("From the clinic")
        waitFor("It's in your saved games as \u201cEvening walk\u201d.", substring = true)
        assertFalse(exists("Save this game"))
        tap("Close")
        assertFalse(exists("From the clinic"))
    }

    @Test
    fun aGreyMakePdfButtonSaysWhy() {
        launch(::ready)
        tap("Log"); tap("Share with my care team")
        waitFor("Make PDF")
        val why = "Tick at least one thing to make a PDF."
        assertFalse(exists(why))
        app.tandem.core.log.ReportPart.entries.forEach { p ->
            if (node(p.title).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription) == "Checked") tap(p.title)
        }
        waitFor(why)
        rule.onNodeWithText("Make PDF").assertIsNotEnabled()
        tap(app.tandem.core.log.ReportPart.entries.first().title)
        assertFalse(exists(why))
        rule.onNodeWithText("Make PDF").assertIsEnabled()
    }

    private fun layout(n: SemanticsNodeInteraction): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        val action = n.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!
        rule.runOnUiThread { action(out) }
        return out.first()
    }

    private fun written(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).onLast()

    @Test
    fun theLargestTextKeepsWordsWholeAndTabsOneSize() {
        shell("settings put system font_scale 2.0")
        shell("wm density 540") // a small phone, 320 wide
        try {
            launch { ready(it).copy(textSize = TextSize.EXTRA_LARGE) }
            waitFor("Settings")
            val tabs = listOf("Home", "Moves", "Log", "Settings").map { layout(written(it)).layoutInput.style.fontSize.value }
            assertEquals("all four tabs share one size: $tabs", 1, tabs.distinct().size)
            tap("Settings")
            listOf("Companion", "Font and text size", "Programs and clinicians").forEach { row ->
                node(row)
                val l = layout(written(row))
                // A line may only start where a word does.
                (1 until l.lineCount).forEach { assertTrue(row, row[l.getLineStart(it) - 1] == ' ') }
            }
        } finally {
            shell("wm density reset")
            shell("settings put system font_scale 1.0")
        }
    }
}