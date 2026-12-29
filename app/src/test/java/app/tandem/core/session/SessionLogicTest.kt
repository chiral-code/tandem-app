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
    fun tenCuesAreTenCuesInOneGo() {
        val plan = SessionPlan(Game.COLORED_SHAPES, repsChallenge = false).picked(SessionGoal.Cues(10))
        assertEquals("10 cues", plan.lengthWords)
        val e = engine(plan)
        e.skipCue(); e.advance()
        repeat(8) { i ->
            assertEquals("Cue ${i + 2} of 10", plan.cueWords(e.state.round, e.state.cueIndex))
            e.finishCue()
        }
        assertEquals("no rest on the way", Phase.CUE, e.state.phase)
        e.finishCue()
        assertEquals(Phase.DONE, e.state.phase)
        assertTrue("a skipped cue is let go, not added on", e.state.goalMet)
        assertFalse(e.state.stoppedEarly)
        assertEquals(9, e.cuesDone)
    }

    /** Every number, game, day and program: exactly that many cues, and never longer without a rest than was set. */
    @Test
    fun aPickedNumberIsAlwaysTheWholeSession() {
        val days = listOf(null to null, Energy.LOW to Fog.A_BIT, Energy.LOW to Fog.FOGGY)
        for (game in Game.entries) for (beat in listOf(null, 4)) for ((energy, fog) in days) for (most in listOf(null, 2)) for (n in SessionGoal.CUE_RANGE) {
            val length = if (game == Game.COUNT_RECALL || game == Game.SEQUENCE) 3 else 0
            val day = DayAdjuster.adjust(SessionPlan(game, repsChallenge = false, listLength = length, beatSec = beat).sized(), energy, fog).plan.copy(mostRounds = most)
            val p = day.picked(SessionGoal.Cues(n))
            val what = "$game $beat $energy $fog $most $n"
            val expected = if (most == null) n else minOf(n, most * day.cuesPerRound)
            assertEquals(what, expected, p.totalCues)
            assertTrue(what, most == null || p.rounds <= most)
            assertTrue(what, p.stretches!!.all { it >= 1 })
            val longest = if (day.onABeat || day.restLongerOnPurpose || game == Game.COUNT_RECALL) day.cuesPerRound else day.cuesPerRound * 3 / 2
            assertTrue("$what ${p.stretches}", p.stretches!!.all { it <= longest })
            val numbers = (1..p.rounds).flatMap { r -> (1..p.cuesIn(r)).map { p.cueWords(r, it) } }
            assertEquals(what, (1..expected).map { "Cue $it of $expected" }, numbers)
        }
    }

    @Test
    fun aLongerPickHasRestsAndStillEndsAtItsNumber() {
        val plan = SessionPlan(Game.COLORS, repsChallenge = false).picked(SessionGoal.Cues(20))
        assertEquals(listOf(7, 7, 6), plan.stretches)
        val e = engine(plan)
        var rests = 0
        var cues = 0
        while (e.state.phase != Phase.DONE) if (e.state.phase == Phase.REST) { rests++; e.ready() } else { cues++; e.finishCue() }
        assertEquals(2, rests)
        assertEquals(20, cues)
        assertEquals("a time has no number to count to", "Cue 9", plan.copy(stretches = null).picked(SessionGoal.Minutes(5)).cueWords(2, 1))
    }

    @Test
    fun endingAtTheGoalIsNotStoppingEarly() {
        val cues = engine(SessionPlan(Game.COLORED_SHAPES, repsChallenge = false).picked(SessionGoal.Cues(10)))
        repeat(9) { cues.finishCue() }
        cues.confirmRep()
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
        val plan = SessionPlan(Game.COLORED_SHAPES, repsChallenge = false).picked(SessionGoal.Cues(10))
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
        assertTrue(SessionGoal.CUES_START in SessionGoal.CUE_RANGE && SessionGoal.MINUTES_START in SessionGoal.MINUTE_RANGE)
        assertEquals("1 cue", SessionGoal.Cues(1).words)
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
