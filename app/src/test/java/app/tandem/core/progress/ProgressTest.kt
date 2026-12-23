package app.tandem.core.progress

import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.log.LogData
import app.tandem.core.log.SessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class CheckUpTest {

    private fun result(a: Int, b: Int, ra: Double, rb: Double) = CheckUpResult("2026-12-22", "march", a, b, ra, rb)

    @Test
    fun costIsTheAverageDropFromAloneToTogether() {
        assertEquals(20, result(20, 16, 1.0, 0.8).percent)
        assertEquals(10, result(20, 16, 1.0, 1.0).percent)
        assertEquals("doing better together is no cost, not less than none", 0, result(20, 24, 0.5, 1.0).percent)
        assertEquals(100, result(20, 0, 1.0, 0.0).percent)
        assertNull("nothing to compare with", result(0, 10, 1.0, 1.0).percent)
        assertNull(result(10, 10, 0.0, 1.0).percent)
    }

    @Test
    fun theWordsNeverJudge() {
        for (r in listOf(result(20, 16, 1.0, 0.8), result(20, 20, 1.0, 1.0), result(0, 0, 0.0, 0.0))) {
            listOf("bad", "poor", "good", "score", "fail", "worse").forEach { w -> assertTrue(!r.words.lowercase().contains(w)) }
        }
    }

    private fun CheckUpRun.seconds(n: Int) = repeat(n) { secondPassed() }

    @Test
    fun theThreePartsRunInOrderAndTheSameLength() {
        assertEquals(60, CheckUp.PART_SEC)
        val run = CheckUpRun(Random(3))
        assertNull(run.item)
        run.tap()
        run.start()
        repeat(60) { run.tap(); run.tap(); run.secondPassed() }
        assertEquals(CheckUpRun.Step.REST, run.step)
        run.start()
        assertEquals(CheckPart.REMEMBER, run.part)
        run.tap()
        repeat(3) { l ->
            val shown = List(4) { i -> run.item!!.also { run.seconds(if (i < 3) 5 else 4) } }
            run.secondPassed()
            assertEquals(CheckUpRun.Step.RECALL, run.step)
            assertEquals("list $l", shown, run.expected)
            assertEquals("no number twice in a list", 4, shown.toSet().size)
            run.recalled(1.0)
        }
        assertEquals(CheckUpRun.Step.REST, run.step)
        assertNull("not finished, so nothing to keep", run.result("d", "march", 1))
        run.start()
        repeat(3) { repeat(20) { run.tap(); run.secondPassed() }; run.recalled(0.5) }
        assertEquals(CheckUpRun.Step.DONE, run.step)
        val r = run.result("2026-12-22", "march", 9)!!
        assertEquals(120, r.movesAlone)
        assertEquals(60, r.movesTogether)
        assertEquals(1.0, r.recallAlone, 0.0)
        assertEquals(50, r.percent)
    }
}

class TrendsTest {
    private val today = LocalDate.parse("2026-12-22") // a Tuesday

    private fun s(d: String) = SessionRecord(d, 1, 5, 8, savedAtMillis = d.hashCode().toLong())
    private fun c(d: LocalDate, fog: Fog?, e: Energy? = Energy.SOME, at: Long = 1) = CheckIn(d.toString(), e, fog, savedAtMillis = at)

    @Test
    fun weeksStartOnMondayAndIncludeEmptyOnes() {
        val w = Trends.weeks(LogData(sessions = listOf(s("2026-12-21"), s("2026-12-22"), s("2026-12-20"), s("2026-01-01"), s("oops"))), today)
        assertEquals(8, w.size)
        assertEquals(LocalDate.parse("2026-12-21"), w.last().monday)
        assertEquals(2, w.last().sessions)
        assertEquals(1, w[6].sessions)
        assertEquals(0, w[0].sessions)
    }

    @Test
    fun daysWithoutACheckInStayGaps() {
        val d = Trends.twoWeeks(LogData(checkIns = listOf(c(today, Fog.FOGGY), c(today, Fog.CLEAR, at = 5))), today)
        assertEquals(14, d.size)
        assertEquals("the last one of the day", Fog.CLEAR, d.last().fog)
        assertTrue(d.dropLast(1).all { it.fog == null && it.energy == null })
    }

    @Test
    fun aPatternNeedsEnoughDaysAndAClearDifference() {
        // Sessions every fourth day; clear the day after rest, foggy the day after a session.
        val start = LocalDate.parse("2026-11-01")
        fun data(days: Int, clearAfterRest: Boolean) = LogData(
            checkIns = (1..days).map { i ->
                val afterSession = (i - 1) % 2 == 0
                c(start.plusDays(i.toLong()), if (afterSession == clearAfterRest) Fog.FOGGY else Fog.CLEAR)
            },
            sessions = (0..days step 2).map { s(start.plusDays(it.toLong()).toString()) },
        )
        assertEquals(listOf("You were clearer more often on days after a rest day."), Trends.patterns(data(20, true)))
        assertEquals(listOf("You were clearer more often on days after a session."), Trends.patterns(data(20, false)))
        assertTrue("too few days", Trends.patterns(data(6, true)).isEmpty())
        assertTrue(Trends.patterns(LogData()).isEmpty())
        val same = LogData((1..30).map { c(start.plusDays(it.toLong()), Fog.CLEAR) }, (0..30 step 2).map { s(start.plusDays(it.toLong()).toString()) })
        assertTrue("no difference, nothing said", Trends.patterns(same).isEmpty())
    }
}
