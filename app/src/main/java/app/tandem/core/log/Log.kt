package app.tandem.core.log

import app.tandem.core.checkin.AfterAnswer
import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.session.Rating
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth

@Serializable
data class SessionRecord(
    val date: String,
    val roundsDone: Int,
    val roundsPlanned: Int,
    val cuesDone: Int,
    /** Kept so older logs still read. Sessions now record their game. */
    val cueLevel: String = "",
    val game: String = "",
    val stoppedEarly: Boolean = false,
    val feltWorse: Boolean = false,
    val rating: Rating? = null,
    val savedAtMillis: Long = 0L,
    /** Names of the moves the session used. Empty for sessions saved before this was kept. */
    val moves: List<String> = emptyList(),
    /** How long the session took, in whole minutes, when known. */
    val minutes: Int? = null,
    /** The length picked on Home ("How long today?"), if any. */
    val minutesPicked: Int? = null,
    /** Seconds from cue to cue when they came on a beat, or null when each waited for a tap. */
    val beatSec: Int? = null,
    /** How long each round lasted on a beat. */
    val roundSec: Int? = null,
    /** An idea offered at the end, in the words shown, and whether it was taken. Null when none was. */
    val suggestion: String? = null,
    val suggestionTaken: Boolean? = null,
    /** The heart-rate ceiling that was set, when a sensor was giving readings. */
    val heartCeiling: Int? = null,
    /** Rests ended while still above the ceiling. A record for the care team, never commented on. */
    val gatesSkipped: Int = 0,
    /** Each round played, in order, including a part-done last round. Empty for older sessions. */
    val rounds: List<RoundLine> = emptyList(),
)

/** One round of a session: cues done and let go. A record, never a score. */
@Serializable
data class RoundLine(
    val done: Int,
    val skipped: Int,
    val rating: Rating? = null,
    /** The share remembered in order, 0 to 1, and out of how many. Null when it wasn't asked, or "Show me" was used. */
    val recall: Double? = null,
    val recallLength: Int? = null,
    /** The highest heart rate in the round, when a sensor was giving readings. */
    val peakHeart: Int? = null,
)

/** Everything kept on the device. */
@Serializable
data class LogData(
    val checkIns: List<CheckIn> = emptyList(),
    val sessions: List<SessionRecord> = emptyList(),
    /** Finished check-ups, oldest first. Not part of the old log file's text. */
    @kotlinx.serialization.Transient
    val checkUps: List<CheckUpResult> = emptyList(),
    /** How each session sat, by its date: the hardest of the answers given in the days after. Skipped ones are left out. */
    @kotlinx.serialization.Transient
    val afterwards: Map<String, Afterward> = emptyMap(),
    /** Every one of those answers with its day, when the days after were asked about too. */
    @kotlinx.serialization.Transient
    val afterDays: List<AfterAnswer> = emptyList(),
    /** What they added themselves, such as gardening. */
    @kotlinx.serialization.Transient
    val activities: List<ActivityRecord> = emptyList(),
)

/** The parts of the log someone can clear by themselves. */
enum class LogPart(val title: String, private val one: String, private val many: String) {
    CHECK_INS("Check-ins", "check-in", "check-ins"),
    /** With their rests, stops, and the answers about the days after. */
    SESSIONS("Sessions", "session", "sessions"),
    ACTIVITIES("Activities", "activity", "activities"),
    CHECK_UPS("Check-ups", "check-up", "check-ups"),
    ;

    fun count(log: LogData): Int = when (this) {
        CHECK_INS -> log.checkIns.size
        SESSIONS -> log.sessions.size
        ACTIVITIES -> log.activities.size
        CHECK_UPS -> log.checkUps.size
    }

    companion object {
        fun inside(log: LogData): List<LogPart> = entries.filter { it.count(log) > 0 }

        /** "12 check-ins, 1 session and 2 activities" */
        fun words(parts: Collection<LogPart>, log: LogData): String {
            val each = entries.filter { it in parts }.map { p -> p.count(log).let { "$it ${if (it == 1) p.one else p.many}" } }
            return if (each.size < 2) each.joinToString() else each.dropLast(1).joinToString(", ") + " and " + each.last()
        }
    }
}

/** Plain counts for a month. A record, never a score. */
data class MonthStats(
    val checkInDays: Int,
    val sessionsDone: Int,
    val energy: Map<Energy, Int>,
    val fog: Map<Fog, Int>,
    /** The last check-in of each day, for the calendar. */
    val byDay: Map<Int, CheckIn>,
) {
    val lowEnergyDays: Int get() = energy[Energy.LOW] ?: 0
    val foggyDays: Int get() = fog[Fog.FOGGY] ?: 0
}

object LogStats {

    fun forMonth(month: YearMonth, data: LogData): MonthStats {
        val inMonth = data.checkIns
            .mapNotNull { c -> parse(c.date)?.let { it to c } }
            .filter { (d, _) -> YearMonth.from(d) == month }
        val byDay = inMonth
            .groupBy({ it.first.dayOfMonth }, { it.second })
            .mapValues { (_, list) -> list.maxBy { it.savedAtMillis } }

        val energy = Energy.entries.associateWith { e -> byDay.values.count { it.energy == e } }
        val fog = Fog.entries.associateWith { f -> byDay.values.count { it.fog == f } }
        val sessions = data.sessions.count { s ->
            parse(s.date)?.let { YearMonth.from(it) == month } == true
        }
        return MonthStats(byDay.size, sessions, energy, fog, byDay)
    }

    private fun parse(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()
}
