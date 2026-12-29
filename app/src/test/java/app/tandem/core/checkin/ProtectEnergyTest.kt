package app.tandem.core.checkin

import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Position
import app.tandem.core.log.CareReport
import app.tandem.core.log.LogData
import app.tandem.core.log.SessionRecord
import app.tandem.core.program.ProgramLimits
import app.tandem.core.session.CuesMove
import app.tandem.core.session.DayAdjuster
import app.tandem.core.session.SessionGoal
import app.tandem.data.GameSetup
import app.tandem.data.Settings
import app.tandem.data.SettingsCodec
import app.tandem.data.db.LogMapping
import app.tandem.data.db.NextDayEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProtectEnergyTest {

    private val today = LocalDate.of(2026, 12, 24)
    private val day = today.toString()
    private fun ago(days: Long) = today.minusDays(days).toString()
    private val on = Settings().withProtect(true, day)

    @Test
    fun offItAsksOnlyAboutYesterdayAsBefore() {
        assertEquals(AfterAsk(ago(1), 1), ProtectEnergy.ask(today, listOf(ago(1)), emptyList(), false))
        assertNull(ProtectEnergy.ask(today, listOf(ago(2)), emptyList(), false))
        assertNull(ProtectEnergy.ask(today, listOf(ago(1)), listOf(AfterAnswer(ago(1), 1, null)), false))
    }

    @Test
    fun onItAsksForThreeDaysOnceADay() {
        for (d in 1..3) {
            val before = (1 until d).map { AfterAnswer(ago(d.toLong()), it, Afterward.FINE) }
            val ask = AfterAsk(ago(d.toLong()), d)
            assertEquals(ask, ProtectEnergy.ask(today, listOf(ago(d.toLong())), before, true))
            // Answered or skipped: not again today.
            assertNull(ProtectEnergy.ask(today, listOf(ago(d.toLong())), before + AfterAnswer(ask.sessionDate, d, null), true))
        }
        assertNull(ProtectEnergy.ask(today, listOf(ago(4)), emptyList(), true))
        assertNull("not about today's own session", ProtectEnergy.ask(today, listOf(day), emptyList(), true))
        assertEquals("the latest session", AfterAsk(ago(2), 2), ProtectEnergy.ask(today, listOf(ago(3), ago(2)), emptyList(), true))
        assertEquals("How did yesterday's session sit with you?", AfterAsk(ago(1), 1).question)
        assertEquals("How have you felt since Tuesday's session?", AfterAsk("2026-12-22", 2).question)
    }

    @Test
    fun sessionsAreShortAndEndOnTime() {
        for (g in Game.entries) for (beat in CuesMove.entries) {
            val s = on.copy(game = g, cuesMove = beat, gameOptions = GameOptions(recallLength = 7))
            val p = s.usualPlan()
            assertTrue(p.protectEnergy)
            assertEquals(2, p.maxMinutes)
            assertFalse(p.repsChallenge)
            assertTrue("$g rests at least a minute", p.minRestSec >= 60)
            if (g == Game.COUNT_RECALL) assertEquals("one whole list a round", p.listLength, p.cuesPerRound)
            else if (beat == CuesMove.WHEN_DONE) assertEquals("$g", 4, p.cuesPerRound)
            // No day, good or hard, makes a round longer or offers more.
            for (e in Energy.entries) for (f in Fog.entries) {
                val a = DayAdjuster.adjust(p, e, f)
                assertTrue("$g $e $f", a.plan.cuesPerRound <= p.cuesPerRound)
                assertEquals(2, a.plan.maxMinutes)
                assertFalse(a.offerMoreChallenge)
            }
        }
        assertEquals("time ends it, so there is no total", "Cue 5", on.usualPlan().cueWords(2, 1))
        assertEquals("Cue 9 of 40", Settings().usualPlan().cueWords(2, 1))
    }

    @Test
    fun theShorterOfAProgramAndTheirOwnTimeWins() {
        assertEquals(2, ProgramLimits(maxSessionMin = 10).limit(on.usualPlan()).maxMinutes)
        assertEquals(5, ProgramLimits(maxSessionMin = 5).limit(on.copy(protectMinutes = 12).usualPlan()).maxMinutes)
        assertEquals(10, ProgramLimits(maxSessionMin = 10).limit(Settings().usualPlan()).maxMinutes)
        assertNull(ProgramLimits.NONE.limit(Settings().usualPlan()).maxMinutes)
    }

    @Test
    fun turningItOffPutsBackWhatItChanged() {
        val mine = Settings(paceSec = 2, beatSec = 3, position = Position.ON_THE_MOVE, repsChallenge = true)
        val s = mine.withProtect(true, day)
        assertEquals(listOf(5, 5, Position.SEATED, false), listOf(s.paceSec, s.beatSec, s.position, s.repsChallenge))
        assertEquals(mine, s.withProtect(false, day))
        // Their own changes while it was on are kept.
        assertEquals(8, s.copy(paceSec = 8).withProtect(false, day).paceSec)
        // A pace that was slower already stays.
        assertEquals(9, Settings(paceSec = 9).withProtect(true, day).paceSec)
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
        assertEquals(15, SettingsCodec.decode(SettingsCodec.encode(s.copy(protectMinutes = 99))).protectMinutes)
        assertEquals("picking a level keeps them seated", Position.SEATED, s.withLevel(app.tandem.core.moves.MoveLevel.BEGINNER).position)
    }

    @Test
    fun aSavedGameNeverSpeedsThemUp() {
        val saved = GameSetup.from(Settings(paceSec = 1, repsChallenge = true))
        val s = saved.applyTo(on)
        assertEquals(5, s.paceSec)
        assertFalse(s.repsChallenge)
        assertEquals("loading it again changes nothing", s, saved.applyTo(s))
        assertEquals(1, saved.applyTo(Settings()).paceSec)
        assertEquals("a quicker pace they chose themselves is theirs", 3, saved.applyTo(on.copy(paceSec = 3)).paceSec)
    }

    @Test
    fun afterAWorseDayItSuggestsLessForTwoWeeks() {
        val worse = listOf(AfterAnswer(ago(5), 3, Afterward.WORSE), AfterAnswer(ago(9), 1, Afterward.FINE))
        assertEquals("You felt worse on December 22. Let's do less for now. Shorter is fine, and so is resting today.", ProtectEnergy.easingNote(worse, today))
        assertTrue(ProtectEnergy.easingNote(listOf(AfterAnswer(ago(1), 1, Afterward.WORSE)), today)!!.startsWith("You felt worse today."))
        assertNull(ProtectEnergy.easingNote(listOf(AfterAnswer(ago(15), 1, Afterward.WORSE)), today))
        assertNull(ProtectEnergy.easingNote(listOf(AfterAnswer(ago(1), 1, Afterward.TIRED)), today))
    }

    @Test
    fun moreIsOnlyMentionedAfterTwoQuietWeeksWithAnAnswer() {
        val fine = listOf(AfterAnswer(ago(3), 1, Afterward.FINE))
        fun more(answers: List<AfterAnswer>, since: LocalDate?) = "one minute at a time" in ProtectEnergy.moreNote(answers, since, today)
        assertTrue(more(fine, today.minusDays(14)))
        assertFalse("too soon", more(fine, today.minusDays(13)))
        assertFalse("nothing heard", more(emptyList(), today.minusDays(60)))
        assertFalse("a skipped answer says nothing", more(listOf(AfterAnswer(ago(3), 1, null)), today.minusDays(60)))
        assertFalse(more(fine + AfterAnswer(ago(6), 2, Afterward.WORSE), today.minusDays(60)))
        assertFalse(more(fine, null))
    }

    @Test
    fun theCareReportSaysHowManyDaysLater() {
        val rows = listOf(
            NextDayEntity(1, ago(4), "FINE", 1, 1), NextDayEntity(1, ago(4), "WORSE", 2, 2),
            NextDayEntity(1, ago(4), "WORSE", 3, 3), NextDayEntity(1, ago(8), "WORSE", 4),
        )
        val afterwards = LogMapping.afterwards(rows)
        assertEquals("the hardest answer stands", Afterward.WORSE, afterwards[ago(4)])
        val data = LogData(
            sessions = listOf(SessionRecord(ago(4), 1, 1, 4, game = "COLORS"), SessionRecord(ago(8), 1, 1, 4, game = "COLORS")),
            afterwards = afterwards, afterDays = LogMapping.afterDays(rows),
        )
        val what = CareReport.build(data, today.minusDays(20), today).askAbout.map { it.what }
        assertEquals(listOf("Worse than usual 2 and 3 days later", "Worse than usual the next day"), what)
        assertEquals("Worse than usual 2 days later", CareReport.worseWords(listOf(2)))
    }

    @Test
    fun aPickedGoalIsNeverCarriedIn() {
        assertNull(ProtectEnergy.plan(Settings().usualPlan().copy(goal = SessionGoal.Minutes(10)), 2).goal)
    }
}
