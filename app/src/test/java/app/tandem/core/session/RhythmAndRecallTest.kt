package app.tandem.core.session

import app.tandem.core.a11y.Contrast
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.game.CountItems
import app.tandem.core.game.CountKind
import app.tandem.core.game.CueLook
import app.tandem.core.game.Game
import app.tandem.core.game.GameCueGenerator
import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.game.Recall
import app.tandem.core.game.Slots
import app.tandem.data.GentleSteps
import app.tandem.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BeatTest {

    private fun on(game: Game, beat: Int = 3, round: Int = 45) = Settings(game = game, cuesMove = CuesMove.ON_A_BEAT, beatSec = beat, roundSec = round)

    @Test
    fun withManyPairsBothWordsAreNeededAndHeard() {
        val many = Slots.build(20)
        val choices = Recall.choices(Game.COLORED_SHAPES, GameOptions(pairs = 20), many, CueLook.COLOR_AND_SHAPE)
        many.forEach { s -> assertEquals(s.coloredShape, listOf(s.index), Recall.heard("um ${s.coloredShape} please", choices)) }
        assertEquals(listOf(0, 7), Recall.heard("${many[0].coloredShape} then ${many[7].coloredShape}", choices))
        // One word could be any of several, so nothing is guessed.
        assertEquals(emptyList<Int>(), Recall.heard("purple", choices))
    }

    @Test
    fun theBeatIsNeverUnderTwoSecondsAndGameRoomHasTimeToMove() {
        for (g in Game.entries) for (sec in -3..20) {
            val b = on(g, sec).usualPlan().beatSec!!
            assertTrue("$g $sec", b in Beat.minFor(g)..Beat.MAX_SEC)
        }
        assertEquals(6, on(Game.GAME_ROOM, 2).usualPlan().beatSec)
        assertNull("tap-paced is still the default", Settings().usualPlan().beatSec)
    }

    @Test
    fun roundsAreMeasuredInTimeOnABeat() {
        assertEquals(15, on(Game.COLORS, beat = 3, round = 45).usualPlan().cuesPerRound)
        assertEquals(60, on(Game.COLORS, beat = 2, round = 120).usualPlan().cuesPerRound)
        assertEquals("tap-paced rounds still count cues", 8, Settings(game = Game.COLORS).usualPlan().cuesPerRound)
        // A sequence of three takes six beats: three to look, three to do.
        val seq = on(Game.SEQUENCE, beat = 3, round = 90).copy(gameOptions = GameOptions(sequenceLength = 3)).usualPlan()
        assertEquals(5, seq.cuesPerRound)
        assertTrue(on(Game.SEQUENCE, beat = 8, round = 20).usualPlan().cuesPerRound >= 1)
    }

    @Test
    fun aHardDayOnlyEverSlowsTheBeatAndShortensTheRound() {
        for (g in Game.entries) for (beat in 2..8) for (e in Energy.entries) for (f in Fog.entries) {
            val usual = on(g, beat).usualPlan()
            val p = DayAdjuster.adjust(usual, e, f).plan
            assertTrue(p.beatSec!! >= usual.beatSec!!)
            assertTrue(p.roundSec <= usual.roundSec)
            assertTrue(p.listLength <= usual.listLength)
            assertTrue(p.cuesPerRound >= 1)
        }
        val slowed = DayAdjuster.adjust(on(Game.COLORS, 3).usualPlan(), Energy.SOME, Fog.CLEAR)
        assertEquals(4, slowed.plan.beatSec)
        assertTrue(slowed.changes.any { it.knob == "Beat" })
        assertFalse("pace isn't used on a beat, so it isn't mentioned", slowed.changes.any { it.knob == "Pace" })
    }

    @Test
    fun cuesPassByThemselvesAndAMissedOneIsNeverCountedAgainstAnyone() {
        val e = SessionEngine(on(Game.COLORS).usualPlan().copy(rounds = 1), GameOptions(), GameCueGenerator(Random(1)))
        e.begin()
        var seen = 1
        while (e.state.phase == Phase.CUE) { e.beatPassed(); if (e.state.phase == Phase.CUE) seen++ }
        assertEquals(15, seen)
        assertEquals(Phase.DONE, e.state.phase)
        assertEquals(0, e.state.results.single().skipped)
        assertFalse(e.state.stoppedEarly)
    }

    @Test
    fun aSequenceGoesFromLookingToDoingStepByStep() {
        val plan = on(Game.SEQUENCE, beat = 3, round = 60).usualPlan()
        val e = SessionEngine(plan, GameOptions(sequenceLength = 3))
        e.begin()
        assertTrue(e.state.memorizing)
        assertEquals("a beat for each cue to look at", 9, e.beatSeconds)
        e.beatPassed()
        assertFalse(e.state.memorizing)
        assertEquals(3, e.beatSeconds)
        e.beatPassed(); assertEquals(1, e.state.repsDone)
        e.beatPassed(); assertEquals(2, e.state.repsDone)
        e.beatPassed(); assertEquals(2, e.state.cueIndex)
        assertTrue(e.state.memorizing)
    }

    @Test
    fun theQuickestBeatStaysFarUnderTheFlashLimitInBothPalettes() {
        // On a beat cues blend straight into each other. The hardest case: two cues taking turns at 2 s.
        for (cb in listOf(false, true)) {
            val colors = KeyColor.entries.map { it.argb(cb) } + KeyColor.entries.map { it.shade(cb) } + 0xFF2C3544 + 0xFFF2F4F7
            val fade = CueFade.samples(CueFade.forPace(Beat.MIN_SEC))
            assertTrue(CueFade.forPace(Beat.MIN_SEC) >= CueFade.MIN_MS)
            for (a in colors) for (b in colors) {
                val hold = (Beat.MIN_SEC * 1000 - CueFade.forPace(Beat.MIN_SEC)) / CueFade.FRAME_MS
                fun turn(from: Long, to: Long) = fade.map { Contrast.mix(from, to, it) } + List(hold) { to }
                val run = turn(a, b) + turn(b, a) + turn(a, b)
                val worst = run.windowed(1000 / CueFade.FRAME_MS + 1, step = 4, partialWindows = true).maxOf(FlashCheck::flashes)
                assertEquals("%x and %x".format(a, b), 0, worst)
            }
        }
    }
}

class RecallTest {

    private val slots = Slots.build(4)

    @Test
    fun aListIsScoredByPlaceAndOnlyAsAShare() {
        assertEquals(1.0, Recall.share(listOf(1, 2, 3), listOf(1, 2, 3)), 0.0)
        assertEquals(1.0 / 3, Recall.share(listOf(1, 2, 3), listOf(1, 3, 2)), 1e-9)
        assertEquals(2.0 / 3, Recall.share(listOf(1, 2, 3), listOf(1, 2)), 1e-9)
        assertEquals(0.0, Recall.share(emptyList(), listOf(1)), 0.0)
    }

    @Test
    fun theCardComesAtTheEndOfARoundAndAfterEveryListInCountAndRecall() {
        val s = Settings(game = Game.COUNT_RECALL, gameOptions = GameOptions(recallLength = 3))
        val e = SessionEngine(s.usualPlan().copy(rounds = 2), s.gameOptions, GameCueGenerator(Random(3)))
        e.begin()
        repeat(3) { list ->
            val shown = mutableListOf<Int>()
            repeat(3) { shown += e.state.cue!!.shown.single(); e.confirmRep(); e.advance() }
            assertEquals(Phase.RECALL, e.state.phase)
            assertEquals("list $list", shown, e.recallExpected)
            e.finishRecall(if (list == 1) null else 1.0)
        }
        assertEquals(Phase.REST, e.state.phase)
        // "Show me" is left out, never counted as a miss.
        assertEquals(1.0, e.state.results.single().recall!!, 0.0)
        assertEquals(3, e.state.results.single().recallLength)
    }

    @Test
    fun otherGamesAskOnlyForTheLastFew() {
        val plan = SessionPlan(Game.COLORS, repsChallenge = false, rounds = 1, cuesPerRound = 6, recall = true)
        val e = SessionEngine(plan, GameOptions(), GameCueGenerator(Random(5)))
        e.begin()
        val shown = mutableListOf<Int>()
        repeat(6) { shown += e.state.cue!!.shown.first(); e.confirmRep(); e.advance() }
        assertEquals(shown.takeLast(3), e.recallExpected)
        assertEquals(Phase.DONE, e.finishRecall(null).phase)
        assertNull(e.state.results.single().recall)
        // With the card off, the round simply ends.
        val off = SessionEngine(plan.copy(recall = false))
        off.begin(); repeat(6) { off.confirmRep(); off.advance() }
        assertEquals(Phase.DONE, off.state.phase)
    }

    @Test
    fun theCardSaysSoOnlyWhenItAsksForASkippedCue() {
        // Count and Recall, lists of three. Only the second list has a skipped one.
        val s = Settings(game = Game.COUNT_RECALL, gameOptions = GameOptions(recallLength = 3))
        val e = SessionEngine(s.usualPlan().copy(rounds = 2), s.gameOptions, GameCueGenerator(Random(3)))
        e.begin()
        for (list in 0..2) {
            repeat(3) { i -> if (list == 1 && i == 0) e.skipCue() else e.confirmRep(); e.advance() }
            assertEquals("list $list", list == 1, e.recallIncludesSkipped)
            assertEquals("a skipped cue still showed", 3, e.recallExpected.size)
            e.finishRecall(1.0)
        }
        e.ready()
        repeat(3) { e.confirmRep(); e.advance() }
        assertFalse("a new round starts fresh", e.recallIncludesSkipped)

        // Other games ask for the last three of six, so an earlier skip has nothing to do with it.
        fun colors(skip: Int) = SessionEngine(SessionPlan(Game.COLORS, repsChallenge = false, rounds = 1, cuesPerRound = 6, recall = true)).also { c ->
            c.begin(); for (i in 1..6) { if (i == skip) c.skipCue() else c.confirmRep(); c.advance() }
        }
        assertFalse(colors(skip = 3).recallIncludesSkipped)
        assertTrue(colors(skip = 4).recallIncludesSkipped)
    }

    @Test
    fun theCardIsOnForListsAndOffForTheRest() {
        val s = Settings()
        assertEquals(listOf(Game.SEQUENCE, Game.COUNT_RECALL), Game.entries.filter(s::asksRecall))
        assertTrue("Count and Recall always asks", s.copy(recallGames = emptySet()).asksRecall(Game.COUNT_RECALL))
    }

    @Test
    fun everyAskedForThingCanBeAnswered() {
        for (g in Game.entries) for (kind in CountKind.entries) {
            val o = GameOptions(pairs = 4, countKind = kind)
            val choices = Recall.choices(g, o, slots, CueLook.COLOR_AND_SHAPE)
            assertEquals("$g", choices.size, choices.map { it.words }.toSet().size)
            val gen = GameCueGenerator(Random(9))
            var prev = gen.next(g, o, 4, false, 1, null, 1)
            repeat(80) { i ->
                assertTrue("$g", prev.shown.all { id -> choices.any { it.id == id } } || g == Game.RULE_SWITCH || g == Game.INK_VS_WORD)
                assertTrue("$g", choices.any { it.id == prev.shown.first() })
                prev = gen.next(g, o, 4, false, 1, prev, i + 2)
            }
            assertTrue(Recall.question(g, 3).endsWith("?"))
        }
    }

    @Test
    fun answersAreHeardByTheirTellingWords() {
        fun heard(g: Game, said: String, o: GameOptions = GameOptions(pairs = 4)) = Recall.heard(said, Recall.choices(g, o, slots, CueLook.COLOR_AND_SHAPE))
        assertEquals(listOf(0, 1, 2), heard(Game.COLORED_SHAPES, "purple circle, blue square and yellow triangle"))
        assertEquals(listOf(3, 0), heard(Game.COLORS, "um pink then purple"))
        assertEquals(listOf(0, 3), heard(Game.PICTURES, "apple duck"))
        assertEquals(listOf(6, 1, 3), heard(Game.COUNT_RECALL, "seven 2 for"))
        assertEquals(listOf(0, 1, 7), heard(Game.COUNT_RECALL, "a f ess", GameOptions(countKind = CountKind.LETTERS)))
        assertEquals(emptyList<Int>(), heard(Game.COLORS, "I don't remember"))
    }

    @Test
    fun countItemsAreClearlyDifferent() {
        for (k in CountKind.entries) CountItems.of(k).let { assertEquals(it.size, it.map { i -> i.label }.toSet().size); assertTrue(it.size >= 7) }
    }

    @Test
    fun twoBackLooksPastTheLastCue() {
        val o = GameOptions(back = 2, pairs = 4)
        val gen = GameCueGenerator(Random(4))
        val shown = mutableListOf<Int>()
        var prev: app.tandem.core.game.GameCue? = null
        for (i in 1..30) {
            val c = gen.next(Game.ONE_BACK, o, 4, false, 1, prev, i)
            if (i <= 2) assertTrue("nothing to do yet", c.todo.isEmpty()) else assertEquals(shown[i - 3], c.todo.single())
            shown += c.shown.single(); prev = c
        }
    }
}

class GentleStepsTest {

    private fun rounds(vararg recall: Double?) = recall.map { RoundResult(8, 0, it, 3) }

    @Test
    fun stepsAreOneSettingAndOneStepAndCanBeUndoneByTheOppositeStep() {
        for (g in Game.entries) for (up in listOf(true, false)) {
            val s = Settings(game = g, cuesMove = CuesMove.ON_A_BEAT, beatSec = 7)
            val step = GentleSteps.suggest(s, up, beatSessions = 5) ?: continue
            val next = GentleSteps.apply(s, step)
            assertNotEquals(g.name, s, next)
            assertTrue(GentleSteps.words(step).endsWith(if (up) "?" else "."))
            val back = Suggestion.Step(step.knob, !up, 0)
            assertTrue(GentleSteps.knobs(g).contains(back.knob))
        }
    }

    @Test
    fun aQuickerBeatWaitsUntilSomeoneIsUsedToOne() {
        val s = Settings(game = Game.GO_HOLD, cuesMove = CuesMove.ON_A_BEAT, beatSec = 5)
        assertNull(GentleSteps.suggest(s, up = true, beatSessions = 2))
        assertEquals(4, GentleSteps.suggest(s, up = true, beatSessions = 3)!!.to)
        assertEquals("slower is always on offer", 6, GentleSteps.suggest(s, up = false)!!.to)
        assertNull("no beat to change when tap-paced", GentleSteps.suggest(s.copy(cuesMove = CuesMove.WHEN_DONE), up = true, beatSessions = 9))
    }

    @Test
    fun recallDecidesWhenItWasAskedAndRatingsDecideWhenItWasNot() {
        val up = Suggestion.Step(Knob.SEQUENCE_LENGTH, true, 4)
        val down = Suggestion.Step(Knob.SEQUENCE_LENGTH, false, 2)
        fun ask(r: List<RoundResult>, rating: Rating?, before: Rating? = null, hard: Boolean = false) =
            ProgressionAdvisor.suggest(Game.SEQUENCE, false, r, rating, Game.entries.toSet(), before, hard, up, down)
        assertEquals(up, ask(rounds(1.0, 1.0), Rating.ABOUT_RIGHT))
        assertEquals(down, ask(rounds(0.33, 0.33), Rating.ABOUT_RIGHT))
        assertEquals(down, ask(rounds(1.0, 1.0), Rating.TOO_MUCH))
        assertNotEquals("the middle holds steady", up, ask(rounds(0.66, 0.75), Rating.ABOUT_RIGHT))
        // No card, or only "Show me": two sessions that felt fine.
        assertEquals(up, ask(rounds(null, null), Rating.EASY, before = Rating.ABOUT_RIGHT))
        assertNotEquals(up, ask(rounds(null, null), Rating.EASY, before = null))
        assertNotEquals(up, ask(rounds(null, null), Rating.EASY, before = Rating.TOO_MUCH))
    }

    @Test
    fun aHardDayIsNeverAReasonToStepUp() {
        val up = Suggestion.Step(Knob.PAIRS, true, 4)
        for (r in listOf(Rating.EASY, Rating.ABOUT_RIGHT, null)) {
            val s = ProgressionAdvisor.suggest(Game.COLORS, false, rounds(1.0, 1.0), r, Game.entries.toSet(), Rating.EASY, hardDay = true, stepUp = up, stepDown = null)
            assertEquals(Suggestion.None, s)
        }
    }

    @Test
    fun aSessionCountsOnlyOnceStartIsTapped() {
        fun engine() = SessionEngine(SessionPlan(app.tandem.core.game.Game.COLORED_SHAPES, repsChallenge = false))
        org.junit.Assert.assertFalse(engine().apply { stop() }.countsAsSession)
        org.junit.Assert.assertFalse(engine().apply { stop(timeUp = true) }.countsAsSession)
        // Feeling worse is worth keeping even then, and so is a session with nothing done in it.
        org.junit.Assert.assertTrue(engine().apply { stop(feltWorse = true) }.countsAsSession)
        org.junit.Assert.assertTrue(engine().apply { begin(); stop() }.countsAsSession)
    }
}
