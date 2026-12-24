package app.tandem.core.log

import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.session.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CareReportTest {

    private val today = LocalDate.parse("2026-12-21")

    private val data = LogData(
        checkIns = listOf(
            CheckIn("2026-09-30", Energy.GOOD, Fog.CLEAR, savedAtMillis = 1),
            CheckIn("2026-12-02", Energy.LOW, Fog.FOGGY, listOf(Feeling.TIRED, Feeling.SORE), savedAtMillis = 2),
            // Two on one day: the later one is the day's answer, as on the calendar.
            CheckIn("2026-12-05", Energy.SOME, null, savedAtMillis = 3),
            CheckIn("2026-12-05", Energy.GOOD, Fog.A_BIT, listOf(Feeling.CALM), savedAtMillis = 4),
            CheckIn("2026-11-10", null, null, savedAtMillis = 5), // skipped: nothing to report
        ),
        sessions = listOf(
            SessionRecord(
                date = "2026-12-05", roundsDone = 3, roundsPlanned = 5, cuesDone = 20,
                game = Game.entries.first().name, stoppedEarly = true, feltWorse = true, rating = Rating.TOO_MUCH,
                savedAtMillis = 10, moves = listOf("Side steps", "Marching in place"), minutes = 7, minutesPicked = 10,
            ),
            SessionRecord(date = "2026-10-01", roundsDone = 5, roundsPlanned = 5, cuesDone = 40, savedAtMillis = 11),
        ),
    )

    @Test
    fun thisMonthKeepsOnlyThisMonth() {
        val r = CareReport.build(data, ReportRange.THIS_MONTH, today)
        assertEquals(LocalDate.parse("2026-12-01"), r.from)
        assertEquals(listOf("2026-12-02", "2026-12-05"), r.days.map { it.date.toString() })
        assertEquals(1, r.sessionCount)
    }

    @Test
    fun theLatestCheckInOfADayWins() {
        val day = CareReport.build(data, ReportRange.THIS_MONTH, today).days.last()
        assertEquals(Energy.GOOD, day.energy)
        assertEquals(Fog.A_BIT, day.fog)
        assertEquals(listOf(Feeling.CALM), day.feelings)
    }

    @Test
    fun sessionsCarryMovesMinutesAndHowTheyFelt() {
        val s = CareReport.build(data, ReportRange.THIS_MONTH, today).sessions.single()
        assertEquals(Game.entries.first().title, s.game)
        assertEquals(listOf("Side steps", "Marching in place"), s.moves)
        assertEquals(7, s.minutes)
        assertEquals(10, s.minutesPicked)
        assertTrue(s.endedEarly && s.feltWorse)
        assertEquals("Too much", s.felt)
        assertEquals(3, s.feltStep)
        assertEquals(listOf("Side steps \u00d72", "Marching in place"), s.copy(moves = listOf("Side steps (2 reps)", "Marching in place")).movesShort)
    }

    @Test
    fun rangesWidenAsExpected() {
        val three = CareReport.build(data, ReportRange.LAST_3_MONTHS, today)
        assertEquals(LocalDate.parse("2026-10-01"), three.from)
        assertEquals(2, three.sessionCount)
        val all = CareReport.build(data, ReportRange.EVERYTHING, today)
        assertEquals(LocalDate.parse("2026-09-30"), all.from)
        assertEquals(3, all.days.size) // the empty November check-in is left out
        assertEquals(1, all.energyCount(Energy.LOW))
        assertEquals(1, all.feelingCount(Feeling.SORE))
        assertEquals(7, all.totalMinutes)
    }

    private fun month(data: LogData) = CareReport.build(data, ReportRange.THIS_MONTH, today, mapOf("side" to "Side steps"))

    @Test
    fun aDayToAskAboutHoldsEverythingFromThatDay() {
        val r = month(data.copy(afterwards = mapOf("2026-12-05" to Afterward.WORSE)))
        val ask = r.askAbout.single()
        assertEquals("Felt worse and stopped the session. Worse than usual the next day", ask.what)
        assertEquals(Game.entries.first().title, ask.games)
        assertEquals("Good energy, a bit foggy", ask.arrived)
        assertEquals("check-ins left out", null, r.copy(parts = ReportPart.entries.toSet() - ReportPart.CHECK_INS).askAbout.single().arrived)
        assertTrue("sessions left out, so nothing about them is left", r.copy(parts = ReportPart.entries.toSet() - ReportPart.SESSIONS).askAbout.isEmpty())
    }

    @Test
    fun onlyRealReasonsMakeADayToAskAbout() {
        val base = data.sessions.first().copy(stoppedEarly = false, feltWorse = false, rating = Rating.EASY)
        fun ask(s: SessionRecord) = month(LogData(sessions = listOf(s))).askAbout
        assertTrue(ask(base).isEmpty())
        assertTrue("left before the first cue", ask(base.copy(stoppedEarly = true, roundsDone = 0, cuesDone = 0)).isEmpty())
        assertEquals("Stopped early", ask(base.copy(stoppedEarly = true)).single().what)
        assertEquals("Felt worse after the session", ask(base.copy(feltWorse = true, roundsDone = 0, cuesDone = 0)).single().what)
        val over = month(LogData(sessions = listOf(base.copy(gatesSkipped = 2))))
        assertEquals("Started moving again above their heart-rate ceiling 2 times", over.askAbout.single().what)
        assertTrue("heart rate left out", over.copy(parts = ReportPart.entries.toSet() - ReportPart.HEART).askAbout.isEmpty())
    }

    @Test
    fun checkUpsAreComparedOnlyWithTheSameMove() {
        fun c(d: String, move: String, at: Long) = CheckUpResult(d, move, 40, 32, 1.0, 0.75, at)
        val log = LogData(checkUps = listOf(c("2026-08-01", "side", 1), c("2026-09-01", "side", 2), c("2026-10-01", "side", 3), c("2026-11-01", "march", 4), c("2026-11-20", "side", 5), c("2026-12-02", "march", 6), c("2026-12-20", "side", 7), c("2026-12-30", "side", 8)))
        val r = month(log)
        assertEquals("2026-12-20", r.latestCheckUp?.date)
        assertEquals("Side steps", r.checkUpMoveShown)
        assertEquals("moves left out", null, r.copy(parts = ReportPart.entries.toSet() - ReportPart.MOVES).checkUpMoveShown)
        assertEquals("the last four, from before this month too, and none after today", listOf("2026-09-01", "2026-10-01", "2026-11-20", "2026-12-20"), r.sameMove.map { it.date })
        assertEquals(1, r.otherMoves)
        val none = month(LogData(checkUps = listOf(c("2026-08-01", "side", 1))))
        assertTrue("none this month, so nothing from before it", none.latestCheckUp == null && none.sameMove.isEmpty())
        assertEquals(LocalDate.parse("2026-08-01"), CareReport.build(log, ReportRange.EVERYTHING, today).from)
    }

    @Test
    fun theReportHoldsNoPersonalDetails() {
        // Built from the log alone: there is no field for a name or pronouns to land in.
        val fields = CareReport::class.java.declaredFields.map { it.name } +
            ReportDay::class.java.declaredFields.map { it.name } +
            ReportSession::class.java.declaredFields.map { it.name }
        listOf("name", "pronoun", "email", "phone", "birth").forEach { word ->
            assertFalse("unexpected field like $word", fields.any { it.contains(word, ignoreCase = true) })
        }
    }
}
