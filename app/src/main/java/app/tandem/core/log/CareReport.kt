package app.tandem.core.log

import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import app.tandem.core.progress.CheckUpResult
import java.time.LocalDate
import java.time.YearMonth

/** Which stretch of the log to share. */
enum class ReportRange(val title: String) {
    THIS_MONTH("This month"),
    LAST_3_MONTHS("The last 3 months"),
    EVERYTHING("Everything"),
}

/** What someone may leave out before sharing. */
enum class ReportPart(val title: String) {
    CHECK_INS("Energy, brain fog and feeling words"),
    SESSIONS("Sessions"),
    MOVES("Which moves"),
    HEART("Heart rate"),
    CHECK_UPS("Check-ups"),
}

/** One day's check-in, as the care team sees it. */
data class ReportDay(
    val date: LocalDate,
    val energy: Energy?,
    val fog: Fog?,
    val feelings: List<Feeling>,
)

/** One session, as the care team sees it. */
data class ReportSession(
    val date: LocalDate,
    val game: String,
    val minutes: Int?,
    val minutesPicked: Int?,
    val roundsDone: Int,
    val roundsPlanned: Int,
    val cuesDone: Int,
    val moves: List<String>,
    val endedEarly: Boolean,
    val feltWorse: Boolean,
    val felt: String?,
    val beatSec: Int? = null,
    /** "Recall 3 of 4": the average over the rounds that asked. */
    val recall: String? = null,
    /** "Highest heart rate 124, ceiling 110" */
    val heart: String? = null,
    val gatesSkipped: Int = 0,
) {
    /** How cues came and what was remembered, on one line, or null for a plain tap-paced session. */
    val how: String? get() = listOfNotNull(beatSec?.let { "On a beat, $it s" }, recall).joinToString(" \u00b7 ").ifEmpty { null }
}

/**
 * What the care-team PDF holds: dates, check-ins and sessions only.
 * It never carries the person's name, pronouns or anything else from Settings,
 * because it is built from the log alone.
 */
data class CareReport(
    val from: LocalDate,
    val to: LocalDate,
    val days: List<ReportDay>,
    val sessions: List<ReportSession>,
    val checkUps: List<CheckUpResult> = emptyList(),
    /** Session days answered with "Worse than usual" the day after. */
    val worseNextDay: List<LocalDate> = emptyList(),
    /** From a program, or null when none plans it. */
    val plannedPerWeek: Int? = null,
    /** The profile's code on a device with several, never a name. */
    val profileCode: String? = null,
    val parts: Set<ReportPart> = ReportPart.entries.toSet(),
) {
    val weeks: Double get() = (java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1) / 7.0

    /**
     * What a clinician should see first, newest first: felt worse, ended early, worse the next
     * day, and rests ended above the ceiling. Empty when there was nothing.
     */
    val first: List<String> get() {
        val day = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.getDefault())
        val seen = if (ReportPart.SESSIONS !in parts) emptyList() else sessions.flatMap { s ->
            listOfNotNull(
                (s.date to "Said they felt worse (${s.game})").takeIf { s.feltWorse },
                (s.date to "Ended early (${s.game})").takeIf { s.endedEarly && !s.feltWorse },
                (s.date to "Ended a rest above the heart-rate ceiling, ${s.gatesSkipped} ${if (s.gatesSkipped == 1) "time" else "times"}").takeIf { s.gatesSkipped > 0 && ReportPart.HEART in parts },
            )
        } + worseNextDay.map { it to "Worse than usual the day after" }
        return seen.sortedByDescending { it.first }.map { (d, t) -> "${d.format(day)}: $t" }
    }

    val sessionCount: Int get() = sessions.size
    val totalMinutes: Int get() = sessions.sumOf { it.minutes ?: 0 }
    val feltWorseCount: Int get() = sessions.count { it.feltWorse }
    fun energyCount(e: Energy): Int = days.count { it.energy == e }
    fun fogCount(f: Fog): Int = days.count { it.fog == f }
    fun feelingCount(f: Feeling): Int = days.count { f in it.feelings }

    companion object {

        fun build(data: LogData, range: ReportRange, today: LocalDate): CareReport {
            val from = when (range) {
                ReportRange.THIS_MONTH -> YearMonth.from(today).atDay(1)
                ReportRange.LAST_3_MONTHS -> YearMonth.from(today).minusMonths(2).atDay(1)
                ReportRange.EVERYTHING -> earliest(data) ?: today
            }
            return build(data, from, today)
        }

        fun build(data: LogData, from: LocalDate, to: LocalDate): CareReport {
            fun inRange(d: LocalDate) = !d.isBefore(from) && !d.isAfter(to)

            // The last check-in of each day, the same one the calendar shows.
            val days = data.checkIns
                .mapNotNull { c -> parse(c.date)?.let { it to c } }
                .filter { (d, _) -> inRange(d) }
                .groupBy({ it.first }, { it.second })
                .map { (d, list) ->
                    val c = list.maxBy { it.savedAtMillis }
                    ReportDay(d, c.energy, c.fog, c.feelings)
                }
                .filter { it.energy != null || it.fog != null || it.feelings.isNotEmpty() }
                .sortedBy { it.date }

            val sessions = data.sessions
                .mapNotNull { s -> parse(s.date)?.let { it to s } }
                .filter { (d, _) -> inRange(d) }
                .sortedWith(compareBy({ it.first }, { it.second.savedAtMillis }))
                .map { (d, s) ->
                    ReportSession(
                        date = d,
                        game = Game.entries.firstOrNull { it.name == s.game }?.title ?: s.game.ifBlank { "Not recorded" },
                        minutes = s.minutes,
                        minutesPicked = s.minutesPicked,
                        roundsDone = s.roundsDone,
                        roundsPlanned = s.roundsPlanned,
                        cuesDone = s.cuesDone,
                        moves = s.moves,
                        endedEarly = s.stoppedEarly,
                        feltWorse = s.feltWorse,
                        felt = s.rating?.word,
                        beatSec = s.beatSec,
                        recall = recallWords(s.rounds),
                        heart = s.rounds.mapNotNull { it.peakHeart }.maxOrNull()?.let { p -> "Highest heart rate $p" + (s.heartCeiling?.let { ", ceiling $it" } ?: "") },
                        gatesSkipped = s.gatesSkipped,
                    )
                }
            return CareReport(
                from, to, days, sessions,
                checkUps = data.checkUps.filter { c -> parse(c.date)?.let(::inRange) == true },
                worseNextDay = data.afterwards.filterValues { it == Afterward.WORSE }.keys.mapNotNull(::parse).filter(::inRange).sorted(),
            )
        }

        /** "Recall 3 of 4", rounded to whole answers. Null when nothing was asked. */
        fun recallWords(rounds: List<RoundLine>): String? {
            val asked = rounds.filter { it.recall != null && it.recallLength != null }
            if (asked.isEmpty()) return null
            val length = asked.maxOf { it.recallLength!! }
            return "Recall ${Math.round(asked.map { it.recall!! }.average() * length)} of $length"
        }

        private fun earliest(data: LogData): LocalDate? =
            (data.checkIns.map { it.date } + data.sessions.map { it.date }).mapNotNull(::parse).minOrNull()

        private fun parse(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()
    }
}
