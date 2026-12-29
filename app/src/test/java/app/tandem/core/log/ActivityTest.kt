package app.tandem.core.log

import app.tandem.core.session.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ActivityTest {

    private val today = LocalDate.parse("2026-12-28")
    private fun a(what: String, date: String = "2026-12-28", minutes: Int? = null, rating: Rating? = null, at: Long = 0) = ActivityRecord(at, date, what, minutes, rating, at)

    @Test
    fun wordsAreTidiedAndBlankOnesAreNotKept() {
        assertEquals("Gardening with the hose", Activities.clean(a("  Gardening   with the hose "))?.what)
        assertNull(Activities.clean(a("   ")))
        assertEquals(Activities.WHAT_MAX, Activities.clean(a("a".repeat(200)))?.what?.length)
    }

    @Test
    fun timeGoesUpAndComesBackTheSameWay() {
        val up = generateSequence(Activities.more(null)) { m -> Activities.more(m).takeIf { it != m } }.toList()
        assertEquals(listOf(5, 10), up.take(2))
        assertTrue(listOf(55, 60, 75, 90).all { it in up })
        assertEquals(Activities.MOST_MINUTES, up.last())
        val down = generateSequence(Activities.MOST_MINUTES) { Activities.less(it) }.toList()
        assertEquals(up, down.reversed())
        assertNull(Activities.less(5))
    }

    @Test
    fun timeReadsInWords() {
        assertEquals(
            listOf("Not noted", "45 minutes", "1 hour", "1 hour 15 minutes", "2 hours"),
            listOf(null, 45, 60, 75, 120).map(Activities::minuteWords),
        )
    }

    @Test
    fun theLineLeavesOutWhatWasNotNoted() {
        assertEquals("Today", Activities.line(a("Gardening"), today))
        assertEquals("Yesterday \u00b7 45 minutes \u00b7 About right", Activities.line(a("Gardening", "2026-12-27", 45, Rating.ABOUT_RIGHT), today))
    }

    @Test
    fun recentOnesComeBeforeTheIdeasWithNoRepeats() {
        val ideas = Activities.ideas(listOf(a("gardening", at = 1), a("Feeding the hens", at = 3), a("Gardening", at = 2)))
        assertEquals(listOf("Feeding the hens", "Gardening", "Roll or walk"), ideas.take(3))
        assertEquals(ideas.size, ideas.distinctBy { it.lowercase() }.size)
    }

    @Test
    fun aMonthShowsItsOwnNewestFirst() {
        val all = listOf(a("One", "2026-12-01", at = 1), a("Old", "2026-11-30", at = 2), a("Two", "2026-12-20", at = 3), a("Three", "2026-12-20", at = 4))
        assertEquals(listOf("Three", "Two", "One"), Activities.inMonth(YearMonth.of(2026, 12), all).map { it.what })
    }

    @Test
    fun theReportCarriesThemButNeverCountsThemAsSessions() {
        val log = LogData(activities = listOf(a("Gardening", "2026-12-20", 45, Rating.EASY), a("Swimming", "2026-10-02")))
        val r = CareReport.build(log, ReportRange.THIS_MONTH, today)
        assertEquals(listOf(ReportActivity(LocalDate.parse("2026-12-20"), "Gardening", 45, 1)), r.activities)
        assertEquals(0, r.sessionCount)
        assertEquals(0, r.totalMinutes)
        assertTrue(r.askAbout.isEmpty())
        assertEquals(LocalDate.parse("2026-10-02"), CareReport.build(log, ReportRange.EVERYTHING, today).from)
        assertEquals(0, LogStats.forMonth(YearMonth.of(2026, 12), log).sessionsDone)
        assertFalse(ReportActivity::class.java.declaredFields.any { it.name.contains("name", ignoreCase = true) })
    }
}
