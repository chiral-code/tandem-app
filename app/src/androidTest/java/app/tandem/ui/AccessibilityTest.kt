package app.tandem.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccessibilityTest : UiTestBase() {

    @Test
    fun stopIsReadFirstAndTheCueHasWords() {
        launch { ready(it).copy(game = Game.COLORED_SHAPES, askToSaveGames = false) }
        startGameFromHome()
        rule.onNodeWithText("Stop").assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, -1f))
        // The cue is read as words (color, shape and pattern), though none are written.
        val faces = rule.onAllNodes(SemanticsMatcher("has a cue description") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { d ->
                listOf("circle", "square", "triangle", "diamond", "star", "heart").any { it in d.lowercase() }
            }
        }).fetchSemanticsNodes()
        assertTrue(faces.isNotEmpty())
        faces.forEach { n ->
            val d = n.config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue(d, d.split(" ").size >= 2)
        }
    }

    @Test
    fun switchesSayTheirStateOnce() {
        launch(::ready)
        tap("Settings")
        tap("Sound")
        waitFor("Chime")
        val row = rule.onNode(hasText("Chime", substring = false), useUnmergedTree = false).fetchSemanticsNode()
        val texts = row.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        assertFalse(texts.toString(), "Off" in texts)
        assertTrue(row.config.contains(SemanticsProperties.ToggleableState))
    }
}
