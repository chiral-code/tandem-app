package app.tandem.core.checkin

import app.tandem.core.game.Game
import app.tandem.core.session.Suggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class NextDayTest {

    private val today = LocalDate.of(2026, 12, 21)

    @Test
    fun askedTheDayAfterASessionOnly() {
        assertEquals("2026-12-20", NextDay.due(today, listOf("2026-12-20"), emptyList()))
        assertNull(NextDay.due(today, listOf("2026-12-19"), emptyList()))
        assertNull(NextDay.due(today, listOf("2026-12-21"), emptyList()))
        assertNull(NextDay.due(today, emptyList(), emptyList()))
    }

    @Test
    fun askedOnceAnswerOrSkip() {
        // Answered or skipped: both are stored for that day, and it isn't asked again.
        assertNull(NextDay.due(today, listOf("2026-12-20", "2026-12-20"), listOf("2026-12-20")))
    }

    @Test
    fun tiredOrWorseOffersSomethingGentlerNeverMore() {
        assertEquals(Suggestion.RepsOff, NextDay.suggestion(Afterward.WORSE, Game.SEQUENCE, repsChallenge = true))
        val lighter = NextDay.suggestion(Afterward.TIRED, Game.SEQUENCE, repsChallenge = false)
        assertTrue(lighter is Suggestion.LighterGame)
        assertTrue((lighter as Suggestion.LighterGame).game.load <= Game.SEQUENCE.load)
        assertEquals(Suggestion.None, NextDay.suggestion(Afterward.FINE, Game.SEQUENCE, repsChallenge = true))
        assertEquals(Suggestion.None, NextDay.suggestion(null, Game.SEQUENCE, repsChallenge = true))
    }
}
