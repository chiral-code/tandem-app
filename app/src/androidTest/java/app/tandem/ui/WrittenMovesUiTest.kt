package app.tandem.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.Effort
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.program.ProgramLimits
import app.tandem.data.Clinic
import app.tandem.data.CustomMoveStore
import app.tandem.data.DesignedGame
import app.tandem.data.GameCode
import app.tandem.data.GameLink
import app.tandem.data.GameSetup
import app.tandem.data.SavedGames
import app.tandem.data.Settings
import app.tandem.data.StorageProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A game that brings an exercise someone wrote for it, and one from the wider library. */
@RunWith(AndroidJUnit4::class)
class WrittenMovesUiTest : UiTestBase() {

    private val weeds = CustomMove(0, "Pull weeds", "Reach down, close your hand, and lift slowly.", seated = false, effort = Effort.LOWER)
    private val setup = GameSetup.from(
        Settings(game = Game.COLORED_SHAPES, slotMoves = listOf("own_0", "db_Barbell_Squat", "march") + SlotDefaults.moves.drop(3), paceSec = 1),
    )
    private val code = GameCode.encode(DesignedGame("Garden day", setup, listOf(weeds)))

    private fun ownMoves() = runBlocking { StorageProvider.get(context).let { CustomMoveStore(it.db.customMoves(), it.profileId).moves.first() } }

    private fun openIt() {
        waitFor("Garden day")
        tap("Start"); waitFor("How is your energy?"); tap("Skip all")
        waitFor("Tap any underlined words to change them, or leave it just as it is.")
    }

    @Test
    fun aWrittenExerciseIsNamedAndKeptOnceHoweverOftenItIsScanned() {
        launchFrom(GameLink.forQr(code)) { ready(it).copy(askToSaveGames = false) }
        assertEquals("nothing is added until Start", 0, ownMoves().size)
        openIt()
        waitFor("Purple circle means Pull weeds, 1", substring = true)
        assertTrue(exists("Blue square means Barbell Squat, 1", substring = true))
        assertTrue(exists("Pull weeds: Reach down, close your hand, and lift slowly."))
        assertTrue(exists("Past your usual starting level: Barbell Squat. Tap a name above to pick a different one."))
        assertFalse(exists("Undo my changes"))
        assertEquals(listOf(weeds.name to weeds.line), ownMoves().map { it.name to it.line })

        // The same game again, with the exercise already here.
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(GameLink.forQr(code))).setPackage(context.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        openIt()
        waitFor("Purple circle means Pull weeds, 1", substring = true)
        assertEquals(1, ownMoves().size)
        tap("Start the game")
        waitFor("Here are your pairs")
        assertTrue(exists("Pull weeds", substring = true))
    }

    @Test
    fun aPastedCodeSaysWhatItAddsBeforeSaving() {
        launch { ready(it).copy(askToSaveGames = false) }
        tap("Start"); tap("Skip all")
        tap("Add a game code")
        rule.onNode(hasSetTextAction() and hasText("Game code")).performTextReplacement(code)
        waitFor("Purple circle means Pull weeds, 1 rep.")
        assertTrue(exists("Saving it also adds these to your own moves:"))
        assertEquals(0, ownMoves().size)
        tap("Save this game")
        rule.waitUntil(10_000) { exists("Garden day") && ownMoves().size == 1 }
        val saved = runBlocking { StorageProvider.get(context).let { SavedGames(it.db.savedGames(), it.profileId).all() } }.single()
        assertEquals(listOf("custom_${ownMoves().single().id}", "db_Barbell_Squat", "march"), saved.setup.moves)
    }

    @Test
    fun aProgramThatPicksTheExercisesTakesNoNewOnes() {
        launch { ready(it).copy(askToSaveGames = false) }
        runBlocking {
            val s = StorageProvider.get(context)
            Clinic(s.db).setOwnProgram(s.profileId, ProgramLimits(moves = setOf("march", "toe_taps", "heel_raises")))
        }
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(GameLink.forQr(code))).setPackage(context.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        openIt()
        assertFalse(exists("Pull weeds", substring = true))
        assertFalse(exists("Barbell Squat", substring = true))
        assertEquals(0, ownMoves().size)
    }
}
