package app.tandem.data

import android.content.Context
import app.tandem.core.checkin.CheckIn
import app.tandem.core.log.Activities
import app.tandem.core.log.ActivityRecord
import app.tandem.core.log.LogData
import app.tandem.core.log.LogPart
import app.tandem.core.log.SessionRecord
import app.tandem.core.progress.CheckUpResult
import app.tandem.data.db.LogMapping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart

/**
 * The private log: check-ins and sessions (with their rounds), in the encrypted
 * database, for the profile in use. Nothing is backed up or sent anywhere.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LogRepository(context: Context) {

    private val context = context.applicationContext
    private val _data = MutableStateFlow(LogData())
    val data: StateFlow<LogData> = _data.asStateFlow()

    /** Opens the database (moving any old log file in first), then follows it. Never returns. */
    suspend fun load() {
        val s = StorageProvider.get(context)
        val dao = s.db.log()
        s.profile.flatMapLatest { id ->
            combine(dao.checkIns(id), dao.sessions(id), dao.rounds(id), dao.stops(id)) { c, sessions, rounds, stops ->
                LogMapping.logData(c, sessions, rounds, stops)
            }.combine(s.db.checkUps().observe(id)) { log, rows ->
                log.copy(checkUps = rows.map(LogMapping::checkUp))
            }.combine(s.db.nextDay().observe(id)) { log, rows ->
                log.copy(afterwards = LogMapping.afterwards(rows), afterDays = LogMapping.afterDays(rows).filter { it.answer != null })
            }.combine(s.db.activities().observe(id)) { log, rows ->
                log.copy(activities = rows.map(LogMapping::activity))
            }.onStart { emit(LogData()) } // nobody ever sees the last person's log while the next one loads
        }.flowOn(Dispatchers.Default).collect { _data.value = it }
    }

    /** One check-in per day: replaces any check-in already saved for that date. */
    suspend fun upsertCheckIn(checkIn: CheckIn) {
        val s = StorageProvider.get(context)
        s.db.log().upsertCheckIn(LogMapping.checkInRow(checkIn, s.profileId))
    }

    /** Keeps a finished check-up once, however many times the screen asks. */
    suspend fun addCheckUp(r: CheckUpResult) {
        val s = StorageProvider.get(context)
        if (s.db.checkUps().count(s.profileId, r.savedAtMillis) == 0) s.db.checkUps().insert(LogMapping.checkUpRow(r, s.profileId))
    }

    /** Adds an activity, or changes the one with the same id. Nothing is saved when it has no words. */
    suspend fun saveActivity(a: ActivityRecord) {
        val ok = Activities.clean(a) ?: return
        val s = StorageProvider.get(context)
        s.db.activities().put(LogMapping.activityRow(ok, s.profileId))
    }

    suspend fun deleteActivity(id: Long) {
        val s = StorageProvider.get(context)
        s.db.activities().delete(s.profileId, id)
    }

    /** Clears the picked parts for the person in use. Games, moves and settings stay. */
    suspend fun clear(parts: Set<LogPart>) {
        val s = StorageProvider.get(context)
        s.db.erase().log(s.profileId, parts)
    }

    /** Adds a session, or replaces the one with the same id (savedAtMillis). */
    suspend fun upsertSession(record: SessionRecord) {
        val s = StorageProvider.get(context)
        s.db.log().upsertSession(LogMapping.sessionRows(record, s.profileId))
    }
}
