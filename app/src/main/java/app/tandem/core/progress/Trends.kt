package app.tandem.core.progress

import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.log.LogData
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** One week of sessions. A record: a week with none is just a week. */
data class WeekCount(val monday: LocalDate, val sessions: Int)

/** One day of the two-week chart. Nulls are days with nothing noted, and stay gaps. */
data class DayPoint(val date: LocalDate, val energy: Energy?, val fog: Fog?)

object Trends {
    const val WEEKS = 8
    const val DAYS = 14

    /** Days needed on each side before a pattern is worth mentioning. */
    const val ENOUGH = 5

    /** How much more often, before it is more than chance on so few days. */
    const val CLEARLY_MORE = 0.25

    fun weeks(data: LogData, today: LocalDate): List<WeekCount> {
        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val dates = data.sessions.mapNotNull { day(it.date) }
        return (WEEKS - 1 downTo 0).map { back ->
            val monday = thisMonday.minusWeeks(back.toLong())
            WeekCount(monday, dates.count { !it.isBefore(monday) && it.isBefore(monday.plusWeeks(1)) })
        }
    }

    fun twoWeeks(data: LogData, today: LocalDate): List<DayPoint> {
        val byDay = lastOfEachDay(data)
        return (DAYS - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            DayPoint(d, byDay[d]?.energy, byDay[d]?.fog)
        }
    }

    /**
     * Kind patterns only, and only with enough days to go on. It says what happened more often,
     * never why, and never that anyone should do something differently.
     */
    fun patterns(data: LogData): List<String> {
        val byDay = lastOfEachDay(data)
        val moved = data.sessions.mapNotNull { day(it.date) }.toSet()
        val first = moved.minOrNull() ?: return emptyList()
        // Before the first session there were no rest days, only days without Tandem.
        val days = byDay.keys.filter { it.isAfter(first) }

        fun share(on: List<LocalDate>, good: (LocalDate) -> Boolean?): Double? {
            val known = on.mapNotNull(good)
            return if (known.size < ENOUGH) null else known.count { it }.toDouble() / known.size
        }
        fun pattern(a: List<LocalDate>, b: List<LocalDate>, words: String, good: (LocalDate) -> Boolean?): String? {
            val x = share(a, good) ?: return null
            val y = share(b, good) ?: return null
            return words.takeIf { x - y >= CLEARLY_MORE }
        }

        val (afterRest, afterMoving) = days.partition { it.minusDays(1) !in moved }
        val clear = { d: LocalDate -> byDay[d]?.fog?.let { it == Fog.CLEAR } }
        val good = { d: LocalDate -> byDay[d]?.energy?.let { it == Energy.GOOD } }
        return listOfNotNull(
            pattern(afterRest, afterMoving, "You were clearer more often on days after a rest day.", clear)
                ?: pattern(afterMoving, afterRest, "You were clearer more often on days after a session.", clear),
            pattern(afterRest, afterMoving, "You had good energy more often on days after a rest day.", good)
                ?: pattern(afterMoving, afterRest, "You had good energy more often on days after a session.", good),
        )
    }

    private fun lastOfEachDay(data: LogData) = data.checkIns
        .mapNotNull { c -> day(c.date)?.let { it to c } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, l) -> l.maxBy { it.savedAtMillis } }

    private fun day(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()
}
