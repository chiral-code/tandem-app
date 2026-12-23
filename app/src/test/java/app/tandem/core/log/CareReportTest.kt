package app.tandem.core.log

import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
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
        assertEquals(1, all.feltWorseCount)
        assertEquals(7, all.totalMinutes)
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
