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

    private fun of12(a: Int, b: Int, ra: Int, rb: Int) = result(a, b, ra / 12.0, rb / 12.0)

    @Test
    fun theSentenceSaysWhichPartSlipped() {
        fun they(a: Int, b: Int, ra: Int, rb: Int) = TwoThings.sentence(of12(a, b, ra, rb), "They")
        assertEquals("They moved a little less and remembered about the same.", they(42, 37, 10, 9))
        assertEquals("They moved less and remembered about the same.", they(40, 24, 10, 10))
        assertEquals("They moved about the same and remembered less.", they(40, 40, 10, 6))
        assertEquals("They moved a little less and remembered a little less.", they(40, 32, 10, 8))
        assertEquals("They moved and remembered about the same.", they(40, 38, 10, 11))
        assertEquals("They moved more and remembered more.", they(20, 26, 6, 9))
        assertEquals("one move is never a change, however few there are", "They moved and remembered about the same.", they(4, 3, 10, 10))
        assertEquals("Not enough to compare this time.", they(0, 10, 10, 10))
        assertEquals("Not enough to compare this time.", they(10, 10, 0, 10))
        assertEquals("You moved and remembered about the same.", TwoThings.sentence(of12(9, 9, 12, 12), "You"))
    }

    private fun trend(alone: List<Int>, both: List<Int>, ra: List<Int>, rb: List<Int>) = TwoThings.trend(alone.indices.map { of12(alone[it], both[it], ra[it], rb[it]) })
    private val ten = listOf(10, 10, 10, 10)

    @Test
    fun theLinesSayWhyTheyMoved() {
        assertEquals(TwoThings.Lines.CLOSER.sentence, trend(listOf(38, 39, 41, 42), listOf(27, 30, 34, 37), ten, listOf(7, 8, 8, 9)))
        assertEquals(TwoThings.Lines.SAME.sentence, trend(listOf(38, 39, 38, 39), listOf(30, 30, 31, 31), ten, listOf(8, 8, 7, 8)))
        assertEquals(TwoThings.Lines.APART.sentence, trend(listOf(42, 41, 41, 40), listOf(37, 34, 31, 28), ten, listOf(9, 8, 8, 6)))
        assertEquals("closer is not always easier", TwoThings.Lines.CLOSER_ALONE_DOWN.sentence, trend(listOf(42, 39, 36, 33), listOf(30, 30, 29, 30), listOf(10, 9, 9, 8), listOf(7, 7, 7, 7)))
        assertEquals("apart is not always harder", TwoThings.Lines.APART_ALONE_UP.sentence, trend(listOf(30, 33, 36, 40), listOf(28, 28, 29, 28), listOf(8, 9, 10, 11), listOf(7, 7, 7, 7)))
        assertEquals("Moves: lines getting closer. Numbers: about as far apart.", trend(listOf(38, 39, 41, 42), listOf(27, 30, 34, 37), ten, listOf(8, 8, 8, 8)))
        assertTrue(trend(listOf(38, 42), listOf(27, 37), listOf(10, 10), listOf(7, 9)).startsWith("Too early to tell."))
    }

    @Test
    fun theWordsNeverJudge() {
        val all = TwoThings.Lines.entries.flatMap { listOf(it.sentence, it.short) } +
            listOf(of12(20, 16, 12, 10), of12(20, 20, 12, 12), of12(0, 0, 0, 0), of12(20, 2, 12, 1)).map { TwoThings.sentence(it, "You") }
        for (words in all) listOf("bad", "poor", "good", "score", "fail", "worse", "better", "improve", "decline", "lose", "lost").forEach { w -> assertTrue("$words: $w", !Regex("\\b$w").containsMatchIn(words.lowercase())) }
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
        assertEquals(0.5, r.recallTogether, 0.0)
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
