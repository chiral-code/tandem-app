package app.tandem.core.session

import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoRestTest {

    private val plan = SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, pauseBetweenCuesSec = 0)

    @Test
    fun straightOnOnlyWhenAnotherCueFollows() {
        val e = SessionEngine(plan)
        e.begin()
        repeat(plan.cuesPerRound) { i ->
            assertEquals("cue ${i + 1}", i + 1 < plan.cuesPerRound, e.nextIsCue)
            val shown = e.state.cue!!.shown
            e.confirmRep()
            val follows = e.nextIsCue
            val next = e.advance()
            assertEquals("cue ${i + 1}", follows, next.phase == Phase.CUE)
            // With no pause, the change of cue is the only sign that the tap counted.
            if (follows) assertNotEquals(shown, next.cue!!.shown)
        }
        assertEquals(Phase.REST, e.state.phase)
    }

    @Test
    fun aRecallCardIsNotACue() {
        val e = SessionEngine(SessionPlan(Game.COUNT_RECALL, repsChallenge = false, pauseBetweenCuesSec = 0, recall = true, listLength = 3))
        e.begin()
        repeat(3) { i ->
            assertEquals(i < 2, e.nextIsCue)
            e.confirmRep()
            e.advance()
        }
        assertEquals(Phase.RECALL, e.state.phase)
    }

    @Test
    fun aHardDayStillAddsRest() {
        for (energy in Energy.entries) for (fog in Fog.entries) {
            val today = DayAdjuster.adjust(plan, energy, fog)
            assertTrue(today.plan.pauseBetweenCuesSec >= if (today.plan.gentleness > 0) 1 else 0)
        }
        assertTrue(DayAdjuster.adjust(plan, Energy.entries.maxBy { it.gentleness }, Fog.entries.maxBy { it.gentleness }).plan.pauseBetweenCuesSec >= 6)
    }
}
