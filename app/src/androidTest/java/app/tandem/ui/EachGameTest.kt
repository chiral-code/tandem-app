package app.tandem.ui

import androidx.compose.ui.semantics.SemanticsProperties
import app.tandem.core.game.CountItems
import app.tandem.core.game.CountKind
import app.tandem.core.game.Game
import app.tandem.core.game.KeyColor
import app.tandem.core.game.Position
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Every game starts, shows its first cue in the circle with Stop below, and stops cleanly to the summary. */
@RunWith(Parameterized::class)
class EachGameTest(private val game: Game) : UiTestBase() {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun games(): List<Array<Any>> = Game.entries.map { arrayOf<Any>(it) }
    }

    @Test
    fun playsAndStops() {
        // Game Room seated: the spots become reaches, so no clear-path check is needed.
        launch { ready(it).copy(game = game, askToSaveGames = false, position = if (game == Game.GAME_ROOM) Position.SEATED else it.position) }
        startGameFromHome()
        rule.waitUntil(15_000) { circleShows() }
        // The key's name isn't written, but screen readers always get words for the circle.
        val words = circle().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        // In Colors the color is the whole name, and in Count and Recall the number is.
        val oneWord = when (game) {
            Game.COLORS -> KeyColor.entries.map { it.word }
            Game.COUNT_RECALL -> CountItems.of(CountKind.NUMBERS).map { it.word }
            else -> emptyList()
        }
        assertTrue(words, if (oneWord.isNotEmpty()) words in oneWord else words.split(" ").size >= 2)
        // One tap is Done (or Got it), and nothing breaks on the way to the next cue.
        tapCircle()
        assertTrue(exists(game.title) || exists("Cue 1 of", substring = true))
        tap("Stop")
        waitFor("Stop here?")
        tap("End session")
        waitFor("How did that feel?")
    }
}
