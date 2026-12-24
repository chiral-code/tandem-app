package app.tandem.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.game.CountItems
import app.tandem.core.game.CountKind
import app.tandem.core.log.SessionRecord
import app.tandem.core.progress.CheckUpResult
import app.tandem.data.StorageProvider
import app.tandem.data.db.LogMapping
import app.tandem.ui.progress.CHECK_CIRCLE
import app.tandem.ui.progress.CheckUpViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CheckUpUiTest : UiTestBase() {

    private val numbers = CountItems.of(CountKind.NUMBERS).map { it.word }

    @After
    fun usualSpeed() { CheckUpViewModel.secondMs = 1000 }

    private fun saved() = runBlocking {
        val s = StorageProvider.get(context)
        s.db.checkUps().observe(s.profileId).first().map(LogMapping::checkUp)
    }

    /** The number in the circle right now, as a screen reader says it, or null. */
    private fun number(): String? {
        val node = rule.onAllNodesWithTag(CHECK_CIRCLE).fetchSemanticsNodes().firstOrNull() ?: return null
        val says = node.config[SemanticsProperties.ContentDescription].joinToString(" ")
        return numbers.firstOrNull { says.startsWith(it) }
    }

    /** Watches one part to its three recall cards, answering each from what was seen. */
    private fun rememberThree(tapping: Boolean) = repeat(3) {
        val seen = mutableListOf<String>()
        rule.waitUntil(30_000) {
            number()?.let { if (seen.lastOrNull() != it) seen += it }
            if (tapping) runCatching { rule.onNodeWithTag(CHECK_CIRCLE).performClick() }
            exists("What were they, in order?")
        }
        assertEquals("$seen", 4, seen.size)
        seen.forEach { w -> rule.onAllNodesWithContentDescription(w).onFirst().performClick(); rule.waitForIdle() }
        tap("Continue")
    }

    @Test
    fun aWholeCheckUpIsKeptOnceAndShownInTheLog() {
        CheckUpViewModel.secondMs = 250
        launch(::ready)
        tap("Log"); tap("Try a check-up")
        waitFor("Moving only")
        tap("Start")
        repeat(10) { rule.onNodeWithTag(CHECK_CIRCLE).performClick() }
        waitFor("Next: Remembering only", timeoutMs = 60_000)
        waitFor("I'm ready", timeoutMs = 60_000)
        tap("I'm ready")
        rememberThree(tapping = false)
        waitFor("Next: Both together")
        assertTrue("nothing kept before it's finished", saved().isEmpty())
        waitFor("I'm ready", timeoutMs = 60_000)
        tap("I'm ready")
        rememberThree(tapping = true)
        waitFor("All three parts done")
        rotate(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        waitFor("All three parts done")
        rotate(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        val r = saved().single()
        assertEquals(10, r.movesAlone)
        assertTrue(r.movesTogether > 0)
        assertEquals(1.0, r.recallAlone, 0.0)
        assertEquals(1.0, r.recallTogether, 0.0)
        assertTrue("says what happened, with no score", exists("You moved", substring = true) && !exists("%", substring = true))
        listOf("score", "good job", "worse", "fail").forEach { assertTrue(it, !exists(it, substring = true)) }
        tap("Done")
        waitFor("Do another check-up")
        assertTrue("the same words in the Log", exists(": You moved", substring = true))
    }

    @Test
    fun theLogDrawsWhatWasNotedAndLeavesGapsForTheRest() {
        launch(::ready)
        val today = LocalDate.now()
        runBlocking {
            val s = StorageProvider.get(context)
            for (i in 0L..13L) if (i != 4L) s.db.log().upsertCheckIn(
                LogMapping.checkInRow(CheckIn(today.minusDays(i).toString(), Energy.entries[(i % 3).toInt()], Fog.entries[(i % 3).toInt()], savedAtMillis = i + 1), 1),
            )
            for (i in listOf(0L, 2L, 9L, 20L)) s.db.log().upsertSession(
                LogMapping.sessionRows(SessionRecord(today.minusDays(i).toString(), 2, 5, 16, game = "COLORS", stoppedEarly = i == 2L, savedAtMillis = 100 + i), 1),
            )
        }
        runBlocking {
            val s = StorageProvider.get(context)
            s.db.checkUps().insert(LogMapping.checkUpRow(CheckUpResult(today.minusDays(40).toString(), "march", 40, 32, 1.0, 0.75, 5), s.profileId))
        }
        tap("Log")
        waitFor("Over time")
        assertTrue(rule.onAllNodesWithContentDescription("Sessions each week. ", substring = true).fetchSemanticsNodes().size == 1)
        assertTrue(rule.onAllNodesWithContentDescription(": not noted", substring = true).fetchSemanticsNodes().size == 1)
        assertTrue(rule.onAllNodesWithContentDescription("a session ended early", substring = true).fetchSemanticsNodes().isNotEmpty())
        tap("Share with my care team")
        waitFor("Heart rate")
        assertTrue(exists("Check-ups"))
        assertTrue("says so before sharing further back", exists("from before these dates", substring = true))
        tap("Everything")
        assertTrue(!exists("from before these dates", substring = true))
        tap("Cancel")
    }
}
