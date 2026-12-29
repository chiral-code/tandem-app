package app.tandem.core.log

import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.progress.TwoThings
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
    ACTIVITIES("Activities you added"),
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
    /** The same answer as a number: 1 easy, 2 about right, 3 too much. */
    val feltStep: Int? = null,
    val beatSec: Int? = null,
    /** "Recall 3 of 4": the average over the rounds that asked. */
    val recall: String? = null,
    /** "Highest heart rate 124, ceiling 110" */
    val heart: String? = null,
    val gatesSkipped: Int = 0,
) {
    /** "Side steps \u00d72" instead of "Side steps (2 reps)", to fit a column. */
    val movesShort: List<String> get() = moves.map { REPS.replace(it, " \u00d7$1") }

    /** Opened and left before the first cue. Nothing happened that a care team would ask about. */
    val neverBegan: Boolean get() = roundsDone == 0 && cuesDone == 0 && !feltWorse

    private companion object {
        val REPS = Regex(" \\((\\d+) reps\\)")
    }
}

/** Something they did away from the games, in their own words. */
data class ReportActivity(val date: LocalDate, val what: String, val minutes: Int?, val feltStep: Int?)

/** One day worth asking about, with everything that happened on it together. */
data class AskDay(val date: LocalDate, val what: String, val games: String, val arrived: String?)

/**
 * What the care-team PDF holds: dates, check-ins, sessions and the activities they added.
 * It never carries the person's name, pronouns or anything else from Settings,
 * because it is built from the log alone.
 */
data class CareReport(
    val from: LocalDate,
    val to: LocalDate,
    val days: List<ReportDay>,
    val sessions: List<ReportSession>,
    val activities: List<ReportActivity> = emptyList(),
    /** The newest check-up in these dates, and what its move is called. */
    val latestCheckUp: CheckUpResult? = null,
    val checkUpMove: String? = null,
    /** The last few with that same move, oldest first. These may be from before [from]. */
    val sameMove: List<CheckUpResult> = emptyList(),
    /** Check-ups in these dates that used another move, so they can't be compared. */
    val otherMoves: Int = 0,
    /** Session days answered with "Worse than usual" the day after. */
    val worseNextDay: List<LocalDate> = emptyList(),
    /** How many days after each of those sessions they felt worse, when the days after were asked about too. */
    val worseDays: Map<LocalDate, List<Int>> = emptyMap(),
    /** From a program, or null when none plans it. */
    val plannedPerWeek: Int? = null,
    /** The profile's code on a device with several, never a name. */
    val profileCode: String? = null,
    val parts: Set<ReportPart> = ReportPart.entries.toSet(),
) {
    val weeks: Double get() = (java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1) / 7.0

    /**
     * Days to ask about, newest first: felt worse, stopped early, worse the next day, or a rest
     * ended above the ceiling. All of it comes from sessions, so leaving sessions out leaves this out.
     */
    val askAbout: List<AskDay> get() {
        if (ReportPart.SESSIONS !in parts) return emptyList()
        val dates = sessions.filter { !it.neverBegan && (it.feltWorse || it.endedEarly || gates(it) > 0) }.map { it.date } + worseNextDay
        return dates.distinct().sortedDescending().map { d ->
            val that = sessions.filter { it.date == d && !it.neverBegan }
            val what = that.flatMap { s ->
                listOfNotNull(
                    when {
                        s.feltWorse && s.endedEarly -> "Felt worse and stopped the session"
                        s.feltWorse -> "Felt worse after the session"
                        s.endedEarly -> "Stopped early"
                        else -> null
                    },
                    gates(s).takeIf { it > 0 }?.let { "Started moving again above their heart-rate ceiling" + if (it > 1) " $it times" else "" },
                )
            } + listOfNotNull(worseWords(worseDays[d].orEmpty()).takeIf { d in worseNextDay })
            AskDay(d, what.joinToString(". "), that.map { it.game }.distinct().joinToString(", "), arrived(d))
        }
    }

    /** What the check-up's move is called, unless moves are left out. */
    val checkUpMoveShown: String? get() = checkUpMove.takeIf { ReportPart.MOVES in parts }

    private fun gates(s: ReportSession) = if (ReportPart.HEART in parts) s.gatesSkipped else 0

    /** "Low energy, foggy", or null when nothing was noted or check-ins are left out. */
    fun arrived(d: LocalDate): String? {
        val day = days.firstOrNull { it.date == d }.takeIf { ReportPart.CHECK_INS in parts } ?: return null
        val fog = day.fog?.let { if (it == Fog.A_BIT) "a bit foggy" else it.word.lowercase() }
        return listOfNotNull(day.energy?.let { "${it.word} energy" }, fog).joinToString(", ").ifEmpty { null }?.replaceFirstChar(Char::uppercase)
    }

    val sessionCount: Int get() = sessions.size
    val totalMinutes: Int get() = sessions.sumOf { it.minutes ?: 0 }
    fun energyCount(e: Energy): Int = days.count { it.energy == e }
    fun fogCount(f: Fog): Int = days.count { it.fog == f }
    fun feelingCount(f: Feeling): Int = days.count { f in it.feelings }

    companion object {

        /** [moveNames] is what each move is called, by id. */
        fun build(data: LogData, range: ReportRange, today: LocalDate, moveNames: Map<String, String> = emptyMap()): CareReport {
            val from = when (range) {
                ReportRange.THIS_MONTH -> YearMonth.from(today).atDay(1)
                ReportRange.LAST_3_MONTHS -> YearMonth.from(today).minusMonths(2).atDay(1)
                ReportRange.EVERYTHING -> earliest(data) ?: today
            }
            return build(data, from, today, moveNames)
        }

        fun build(data: LogData, from: LocalDate, to: LocalDate, moveNames: Map<String, String> = emptyMap()): CareReport {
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
                        feltStep = s.rating?.let { it.ordinal + 1 },
                        beatSec = s.beatSec,
                        recall = recallWords(s.rounds),
                        heart = s.rounds.mapNotNull { it.peakHeart }.maxOrNull()?.let { p -> "Highest heart rate $p" + (s.heartCeiling?.let { ", ceiling $it" } ?: "") },
                        gatesSkipped = s.gatesSkipped,
                    )
                }
            val checkUps = data.checkUps.sortedBy { it.savedAtMillis }.filter { c -> parse(c.date)?.let { !it.isAfter(to) } == true }
            val here = checkUps.filter { c -> parse(c.date)?.let(::inRange) == true }
            val latest = here.lastOrNull()
            return CareReport(
                from, to, days, sessions,
                activities = data.activities.sortedWith(compareBy({ it.date }, { it.savedAtMillis }))
                    .mapNotNull { a -> parse(a.date)?.takeIf(::inRange)?.let { ReportActivity(it, a.what, a.minutes, a.rating?.let { r -> r.ordinal + 1 }) } },
                latestCheckUp = latest,
                checkUpMove = latest?.let { moveNames[it.moveId] },
                sameMove = checkUps.filter { it.moveId == latest?.moveId }.takeLast(TwoThings.SHOWN),
                otherMoves = here.count { it.moveId != latest?.moveId },
                worseNextDay = data.afterwards.filterValues { it == Afterward.WORSE }.keys.mapNotNull(::parse).filter(::inRange).sorted(),
                worseDays = data.afterDays.filter { it.answer == Afterward.WORSE }
                    .mapNotNull { a -> parse(a.sessionDate)?.let { it to a.dayAfter } }
                    .groupBy({ it.first }, { it.second }).mapValues { it.value.sorted() },
            )
        }

        /** "Worse than usual the next day", or "2 and 3 days later". */
        fun worseWords(days: List<Int>): String = "Worse than usual " + when {
            days.isEmpty() || days == listOf(1) -> "the next day"
            days.size == 1 -> "${days.single()} days later"
            else -> days.dropLast(1).joinToString(", ") + " and ${days.last()} days later"
        }

        /** "Recall 3 of 4", rounded to whole answers. Null when nothing was asked. */
        fun recallWords(rounds: List<RoundLine>): String? {
            val asked = rounds.filter { it.recall != null && it.recallLength != null }
            if (asked.isEmpty()) return null
            val length = asked.maxOf { it.recallLength!! }
            return "Recall ${Math.round(asked.map { it.recall!! }.average() * length)} of $length"
        }

        private fun earliest(data: LogData): LocalDate? =
            (data.checkIns.map { it.date } + data.sessions.map { it.date } + data.checkUps.map { it.date } + data.activities.map { it.date }).mapNotNull(::parse).minOrNull()

        private fun parse(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()
    }
}
