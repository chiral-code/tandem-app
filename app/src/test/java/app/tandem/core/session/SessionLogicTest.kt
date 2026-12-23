package app.tandem.core.session

import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import app.tandem.core.game.GameCueGenerator
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Load
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DayAdjusterTest {

    private val usual = SessionPlan(game = Game.RULE_SWITCH, repsChallenge = true, pairs = 4)

    @Test
    fun skippingTheCheckInChangesNothing() {
        val a = DayAdjuster.adjust(usual, null, null)
        assertEquals(usual, a.plan)
        assertTrue(a.changes.isEmpty())
        assertNull(a.lighterGame)
    }

    @Test
    fun lowAndABitFoggySlowsAndSimplifies() {
        val a = DayAdjuster.adjust(usual, Energy.LOW, Fog.A_BIT)
        assertTrue(a.plan.pauseBetweenCuesSec > usual.pauseBetweenCuesSec)
        assertEquals(2, a.plan.pairs)
        assertTrue(a.plan.rounds < usual.rounds)
        assertTrue(a.plan.minRestSec > usual.minRestSec)
        assertFalse(a.plan.repsChallenge)
        assertTrue(a.changes.isNotEmpty())
    }

    @Test
    fun aHardDayOffersALighterGameButNeverSwitches() {
        val a = DayAdjuster.adjust(usual, Energy.LOW, Fog.FOGGY)
        assertEquals("the game itself never changes", Game.RULE_SWITCH, a.plan.game)
        val lighter = a.lighterGame!!
        assertEquals(Load.LIGHT, lighter.load)
        assertTrue(a.plan.cuesPerRound < usual.cuesPerRound)
    }

    @Test
    fun aLightGameHasNothingLighterToOffer() {
        val a = DayAdjuster.adjust(usual.copy(game = Game.COLORED_SHAPES), Energy.LOW, Fog.FOGGY)
        assertNull(a.lighterGame)
    }

    @Test
    fun noCheckInEverMakesASessionHarder() {
        val energies = listOf(null) + Energy.entries
        val fogs = listOf(null) + Fog.entries
        for (game in Game.entries) for (e in energies) for (f in fogs) {
            val u = usual.copy(game = game)
            val a = DayAdjuster.adjust(u, e, f)
            val p = a.plan
            assertEquals(game, p.game)
            assertTrue(p.pauseBetweenCuesSec >= u.pauseBetweenCuesSec)
            assertTrue(p.pairs <= u.pairs)
            assertTrue(p.rounds <= u.rounds)
            assertTrue(p.cuesPerRound <= u.cuesPerRound)
            assertTrue(p.minRestSec >= u.minRestSec)
            assertTrue(!p.repsChallenge || u.repsChallenge)
            a.lighterGame?.let { assertTrue(it.load < game.load) }
        }
    }

    @Test
    fun clearGoodDayOnlyOffersMore() {
        val a = DayAdjuster.adjust(usual.copy(repsChallenge = false), Energy.GOOD, Fog.CLEAR)
        assertTrue(a.offerMoreChallenge)
        assertFalse("offered, not applied", a.plan.repsChallenge)
    }

    @Test
    fun clockFormat() {
        assertEquals("1:30", DayAdjuster.formatClock(90))
        assertEquals("0:05", DayAdjuster.formatClock(5))
    }
}

class SessionEngineTest {

    private fun engine(plan: SessionPlan, options: GameOptions = GameOptions(pairs = plan.pairs)) =
        SessionEngine(plan, options, GameCueGenerator(Random(7))).also { it.begin() }

    /** Play one cue to its end, whatever it asks. */
    private fun SessionEngine.finishCue() {
        val cue = state.cue!!
        when {
            cue.hold -> holdPassed()
            else -> {
                if (state.memorizing) confirmRep()
                repeat(maxOf(cue.needed, 1)) { confirmRep() }
            }
        }
        advance()
    }

    @Test
    fun startsWithThePairsAndWaits() {
        val e = SessionEngine(SessionPlan(Game.COLORED_SHAPES, repsChallenge = false))
        assertEquals(Phase.INTRO, e.state.phase)
        assertEquals(Phase.INTRO, e.confirmRep().phase)
        assertEquals(Phase.CUE, e.begin().phase)
    }

    @Test
    fun cueWaitsForEveryRep() {
        val e = engine(SessionPlan(Game.COLORED_LETTERS, repsChallenge = true, maxReps = 3))
        while (e.state.cue!!.reps == 1) e.finishCue()
        val reps = e.state.cue!!.reps
        repeat(reps - 1) { assertEquals(Phase.CUE, e.confirmRep().phase) }
        assertEquals(Phase.PAUSE, e.confirmRep().phase)
    }

    @Test
    fun sequenceShowsFirstThenCountsEachStep() {
        val e = engine(SessionPlan(Game.SEQUENCE, repsChallenge = false), GameOptions(sequenceLength = 3))
        assertTrue(e.state.memorizing)
        e.confirmRep()
        assertFalse("Got it hides the cues", e.state.memorizing)
        assertEquals(Phase.CUE, e.confirmRep().phase)
        assertEquals(Phase.CUE, e.confirmRep().phase)
        assertEquals(Phase.PAUSE, e.confirmRep().phase)
    }

    @Test
    fun oneBackStartsEachRoundWithNothingToDo() {
        val e = engine(SessionPlan(Game.ONE_BACK, repsChallenge = false, rounds = 2, cuesPerRound = 3))
        assertEquals(0, e.state.cue!!.needed)
        assertEquals(Phase.PAUSE, e.confirmRep().phase)
        e.advance()
        assertEquals(1, e.state.cue!!.needed)
    }

    @Test
    fun holdCuesPassWhenYouStayStill() {
        val e = engine(SessionPlan(Game.GO_HOLD, repsChallenge = false, rounds = 1, cuesPerRound = 40))
        var holds = 0
        while (e.state.phase != Phase.DONE) {
            if (e.state.cue?.hold == true) {
                holds++
                assertEquals(Phase.PAUSE, e.holdPassed().phase)
                e.advance()
            } else {
                e.finishCue()
            }
        }
        assertTrue(holds > 0)
        assertEquals("every cue counts as done", 40, e.cuesDone)
    }

    @Test
    fun movingOnAHoldCueIsLetGoQuietly() {
        val e = engine(SessionPlan(Game.GO_HOLD, repsChallenge = false, rounds = 1, cuesPerRound = 40))
        while (e.state.cue?.hold != true) e.finishCue()
        assertEquals(Phase.PAUSE, e.confirmRep().phase)
        assertEquals(1, e.state.roundSkipped)
    }

    @Test
    fun roundsRestThenWaitForReady() {
        val plan = SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, rounds = 2, cuesPerRound = 3)
        val e = engine(plan)
        repeat(3) { e.finishCue() }
        assertEquals(Phase.REST, e.state.phase)
        // Rest never ends by itself: advance does nothing.
        assertEquals(Phase.REST, e.advance().phase)
        e.ready()
        assertEquals(Phase.CUE, e.state.phase)
        assertEquals(2, e.state.round)
        repeat(3) { e.finishCue() }
        assertEquals(Phase.DONE, e.state.phase)
        assertEquals(2, e.roundsCompleted)
        assertEquals(6, e.cuesDone)
        assertFalse(e.state.stoppedEarly)
    }

    @Test
    fun everyGamePlaysToTheEnd() {
        val options = GameOptions(spots = listOf("Window", "Couch", "Door"))
        for (game in Game.entries) for (pairs in 2..4) {
            val e = engine(SessionPlan(game, repsChallenge = true, rounds = 2, cuesPerRound = 6, pairs = pairs), options.copy(pairs = pairs))
            var guard = 0
            while (e.state.phase != Phase.DONE && guard++ < 200) {
                if (e.state.phase == Phase.REST) e.ready() else e.finishCue()
            }
            assertEquals("$game with $pairs pairs", Phase.DONE, e.state.phase)
            assertEquals(12, e.cuesDone)
        }
    }

    @Test
    fun skipsAreCountedNotPunished() {
        val e = engine(SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, rounds = 1, cuesPerRound = 2))
        e.skipCue(); e.advance()
        e.confirmRep(); e.advance()
        assertEquals(listOf(RoundResult(done = 1, skipped = 1)), e.state.results)
    }

    @Test
    fun stopKeepsWhatWasDone() {
        val e = engine(SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, rounds = 3, cuesPerRound = 4))
        e.confirmRep(); e.advance()
        e.stop(feltWorse = true)
        assertEquals(Phase.DONE, e.state.phase)
        assertTrue(e.state.stoppedEarly)
        assertTrue(e.state.feltWorse)
        assertEquals(0, e.roundsCompleted)
        assertEquals(1, e.cuesDone)
    }

    @Test
    fun aCueGoalIsReachedButNeverStopsTheSession() {
        val e = engine(SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, goal = SessionGoal.Cues(10)))
        e.skipCue(); e.advance()
        repeat(7) { e.finishCue() }
        e.ready()
        repeat(2) { e.finishCue() }
        assertFalse("a skipped cue is not one of the ten", e.cueGoalMet)
        e.finishCue()
        assertTrue(e.cueGoalMet)
        assertEquals("the next cue still comes", Phase.CUE, e.state.phase)
    }

    @Test
    fun endingAtTheGoalIsNotStoppingEarly() {
        val cues = engine(SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, goal = SessionGoal.Cues(10)))
        repeat(8) { cues.finishCue() }
        cues.ready()
        repeat(2) { cues.finishCue() }
        cues.stop()
        assertFalse(cues.state.stoppedEarly)
        assertTrue(cues.state.goalMet)
        assertEquals(10, cues.cuesDone)

        val time = engine(SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, goal = SessionGoal.Minutes(5)))
        time.finishCue()
        time.stop(timeUp = true)
        assertFalse(time.state.stoppedEarly)
        assertTrue(time.state.goalMet)
    }

    @Test
    fun stoppingBeforeTheGoalOrFeelingWorseIsStillRecorded() {
        val plan = SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, goal = SessionGoal.Cues(10))
        val short = engine(plan)
        short.finishCue()
        short.stop()
        assertTrue(short.state.stoppedEarly)
        assertFalse(short.state.goalMet)

        val worse = engine(plan)
        worse.finishCue()
        worse.stop(feltWorse = true, timeUp = true)
        assertTrue(worse.state.stoppedEarly)
        assertTrue(worse.state.feltWorse)
        assertFalse(worse.state.goalMet)
    }

    @Test
    fun everyCueGoalFitsAUsualSession() {
        val usual = SessionPlan(Game.COLORED_SHAPES, repsChallenge = false)
        assertEquals("any number up to a whole session", usual.rounds * usual.cuesPerRound, SessionGoal.CUE_RANGE.last)
        assertEquals(listOf(5, 10, 15, 20, 25), SessionGoal.CUES.map { it.count })
        assertTrue(SessionGoal.CUES.all { it.count in SessionGoal.CUE_RANGE })
        assertEquals("1 cue", SessionGoal.Cues(1).words)
        assertEquals("That's your 13 cues. End here, or keep going if you like.", SessionGoal.Cues(13).note)
    }
}

class ProgressionAdvisorTest {

    private val strong = RoundResult(done = 9, skipped = 1) // 90%
    private val okay = RoundResult(done = 7, skipped = 3) // 70%
    private val weak = RoundResult(done = 5, skipped = 5) // 50%

    @Test
    fun twoStrongRoundsSuggestSomethingNewThatAsksNoMore() {
        val s = ProgressionAdvisor.suggest(Game.COLORED_SHAPES, false, listOf(okay, strong, strong), Rating.ABOUT_RIGHT, setOf(Game.COLORED_SHAPES))
        assertTrue(s is Suggestion.TryNewGame)
        val g = (s as Suggestion.TryNewGame).game
        assertTrue(g.load <= Game.COLORED_SHAPES.load)
        assertEquals("same group first", Game.COLORED_SHAPES.group, g.group)
    }

    @Test
    fun neverSuggestsAGameThatAsksMore() {
        for (game in Game.entries) {
            val s = ProgressionAdvisor.suggest(game, false, listOf(strong, strong), null, setOf(game))
            if (s is Suggestion.TryNewGame) assertTrue("$game -> ${s.game}", s.game.load <= game.load)
        }
    }

    @Test
    fun oneStrongRoundIsNotEnough() {
        assertEquals(Suggestion.None, ProgressionAdvisor.suggest(Game.COLORED_SHAPES, false, listOf(okay, strong), null))
    }

    @Test
    fun whenEverythingLightIsPlayedOfferRepsThenNothing() {
        val lights = Game.entries.filter { it.load == Load.LIGHT }.toSet()
        assertEquals(Suggestion.TryRepsChallenge, ProgressionAdvisor.suggest(Game.PICTURES, false, listOf(strong, strong), null, lights))
        assertEquals(Suggestion.None, ProgressionAdvisor.suggest(Game.PICTURES, true, listOf(strong, strong), null, lights))
    }

    @Test
    fun tooMuchAlwaysOffersLighterNeverMore() {
        assertEquals(
            Suggestion.LighterGame(Game.COLORED_SHAPES),
            ProgressionAdvisor.suggest(Game.SEQUENCE, false, listOf(strong, strong), Rating.TOO_MUCH),
        )
        assertEquals(Suggestion.RepsOff, ProgressionAdvisor.suggest(Game.SEQUENCE, true, listOf(strong), Rating.TOO_MUCH))
    }

    @Test
    fun lowShareOffersLighter() {
        assertEquals(
            Suggestion.LighterGame(Game.COLORED_LETTERS),
            ProgressionAdvisor.suggest(Game.RULE_SWITCH, false, listOf(weak, weak), null),
        )
        assertEquals(Suggestion.None, ProgressionAdvisor.suggest(Game.COLORED_SHAPES, false, listOf(weak), null))
    }

    @Test
    fun nothingPlayedNothingSuggested() {
        assertEquals(Suggestion.None, ProgressionAdvisor.suggest(Game.COLORED_SHAPES, false, emptyList(), null))
    }
}
