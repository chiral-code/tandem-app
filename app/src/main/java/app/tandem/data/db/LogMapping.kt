package app.tandem.data.db

import app.tandem.core.checkin.AfterAnswer
import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.log.ActivityRecord
import app.tandem.core.log.LogData
import app.tandem.core.log.RoundLine
import app.tandem.core.log.SessionRecord
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.session.Rating
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Between the app's log records and database rows. Plain functions, so they are unit tested. */
object LogMapping {

    private val json = Json { ignoreUnknownKeys = true }
    private val strings = ListSerializer(String.serializer())

    private fun list(text: String): List<String> = runCatching { json.decodeFromString(strings, text) }.getOrDefault(emptyList())
    private fun text(list: List<String>): String = json.encodeToString(strings, list)

    private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } }

    fun checkInRow(c: CheckIn, profileId: Long) = CheckInEntity(
        profileId = profileId,
        date = c.date,
        energy = c.energy?.name,
        fog = c.fog?.name,
        feelings = text(c.feelings.map { it.name }),
        savedAt = c.savedAtMillis,
    )

    fun checkIn(row: CheckInEntity) = CheckIn(
        date = row.date,
        energy = enumOrNull<Energy>(row.energy),
        fog = enumOrNull<Fog>(row.fog),
        feelings = list(row.feelings).mapNotNull { enumOrNull<Feeling>(it) },
        savedAtMillis = row.savedAt,
    )

    fun sessionRows(r: SessionRecord, profileId: Long): SessionRows {
        val session = SessionEntity(
            profileId = profileId,
            savedAt = r.savedAtMillis,
            date = r.date,
            game = r.game,
            cueLevel = r.cueLevel,
            roundsDone = r.roundsDone,
            roundsPlanned = r.roundsPlanned,
            cuesDone = r.cuesDone,
            stoppedEarly = r.stoppedEarly,
            feltWorse = r.feltWorse,
            rating = r.rating?.name,
            moves = text(r.moves),
            minutes = r.minutes,
            minutesPicked = r.minutesPicked,
            beatSec = r.beatSec,
            roundSec = r.roundSec,
            suggestion = r.suggestion,
            suggestionTaken = r.suggestionTaken,
            heartCeiling = r.heartCeiling,
        )
        val rounds = r.rounds.mapIndexed { i, line ->
            RoundEntity(
                profileId = profileId,
                sessionId = 0,
                number = i + 1,
                rating = line.rating?.name,
                cues = line.done + line.skipped,
                done = line.done,
                skipped = line.skipped,
                recall = line.recall,
                recallLength = line.recallLength,
                peakHeart = line.peakHeart,
            )
        }
        val stops = buildList {
            if (r.stoppedEarly) add(StopKind.STOPPED_EARLY)
            if (r.feltWorse) add(StopKind.FELT_WORSE)
            repeat(r.gatesSkipped) { add(StopKind.SKIPPED_GATE) }
        }.map { StopEventEntity(profileId = profileId, sessionId = 0, kind = it.name, atMillis = r.savedAtMillis) }
        return SessionRows(session, rounds, stops)
    }

    fun session(row: SessionEntity, rounds: List<RoundEntity>, gatesSkipped: Int = 0) = SessionRecord(
        date = row.date,
        roundsDone = row.roundsDone,
        roundsPlanned = row.roundsPlanned,
        cuesDone = row.cuesDone,
        cueLevel = row.cueLevel,
        game = row.game,
        stoppedEarly = row.stoppedEarly,
        feltWorse = row.feltWorse,
        rating = enumOrNull<Rating>(row.rating),
        savedAtMillis = row.savedAt,
        moves = list(row.moves),
        minutes = row.minutes,
        minutesPicked = row.minutesPicked,
        beatSec = row.beatSec,
        roundSec = row.roundSec,
        suggestion = row.suggestion,
        suggestionTaken = row.suggestionTaken,
        heartCeiling = row.heartCeiling,
        gatesSkipped = gatesSkipped,
        rounds = rounds.sortedBy { it.number }.map { RoundLine(it.done, it.skipped, enumOrNull<Rating>(it.rating), it.recall, it.recallLength, it.peakHeart) },
    )

    fun checkUpRow(r: CheckUpResult, profileId: Long) =
        CheckUpEntity(0, profileId, r.date, r.savedAtMillis, r.moveId, r.movesAlone, r.movesTogether, r.recallAlone, r.recallTogether)

    fun checkUp(row: CheckUpEntity) =
        CheckUpResult(row.date, row.moveId, row.movesAlone, row.movesTogether, row.recallAlone, row.recallTogether, row.savedAt)

    fun activityRow(a: ActivityRecord, profileId: Long) = ActivityEntity(a.id, profileId, a.date, a.what, a.minutes, a.rating?.name, a.savedAtMillis)

    fun activity(row: ActivityEntity) = ActivityRecord(row.id, row.date, row.what, row.minutes, enumOrNull<Rating>(row.rating), row.savedAt)

    fun afterDays(rows: List<NextDayEntity>): List<AfterAnswer> = rows.map { AfterAnswer(it.sessionDate, it.dayAfter, enumOrNull<Afterward>(it.answer)) }

    /** The hardest answer for each session day. They are listed from fine to worse. */
    fun afterwards(rows: List<NextDayEntity>): Map<String, Afterward> =
        afterDays(rows).filter { it.answer != null }.groupBy { it.sessionDate }.mapValues { (_, a) -> a.maxOf { it.answer!! } }

    fun logData(checkIns: List<CheckInEntity>, sessions: List<SessionEntity>, rounds: List<RoundEntity>, stops: List<StopEventEntity> = emptyList()): LogData {
        val skipped = stops.filter { it.kind == StopKind.SKIPPED_GATE.name }.groupingBy { it.sessionId }.eachCount()
        val bySession = rounds.groupBy { it.sessionId }
        return LogData(
            checkIns = checkIns.map(::checkIn),
            sessions = sessions.map { session(it, bySession[it.id].orEmpty(), skipped[it.id] ?: 0) },
        )
    }
}
