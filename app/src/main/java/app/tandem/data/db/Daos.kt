package app.tandem.data.db

import androidx.room.Dao
import app.tandem.core.log.LogPart
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profile ORDER BY id")
    suspend fun all(): List<ProfileEntity>

    @Query("SELECT * FROM profile ORDER BY id")
    fun observe(): Flow<List<ProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(profile: ProfileEntity)

    @Query("UPDATE profile SET code = :code WHERE id = :id")
    suspend fun rename(id: Long, code: String)
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM device WHERE id = 1")
    suspend fun get(): DeviceEntity?

    @Query("SELECT * FROM device WHERE id = 1")
    fun observe(): Flow<DeviceEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: DeviceEntity)
}

@Dao
interface ProgramDao {
    @Query("SELECT * FROM program WHERE profileId = :profileId ORDER BY id DESC LIMIT 1")
    suspend fun get(profileId: Long): ProgramEntity?

    @Query("SELECT * FROM program WHERE profileId = :profileId ORDER BY id DESC LIMIT 1")
    fun observe(profileId: Long): Flow<ProgramEntity?>

    @Insert
    suspend fun insert(row: ProgramEntity): Long
}

/** Deleting what belongs to one profile, table by table. A new table with a profileId must be added here (a test checks). */
@Dao
abstract class EraseDao {
    @Query("DELETE FROM check_in WHERE profileId = :id") abstract suspend fun checkIns(id: Long)
    @Query("DELETE FROM round WHERE profileId = :id") abstract suspend fun rounds(id: Long)
    @Query("DELETE FROM stop_event WHERE profileId = :id") abstract suspend fun stops(id: Long)
    @Query("DELETE FROM session WHERE profileId = :id") abstract suspend fun sessions(id: Long)
    @Query("DELETE FROM profile_settings WHERE profileId = :id") abstract suspend fun settings(id: Long)
    @Query("DELETE FROM level_options WHERE profileId = :id") abstract suspend fun levelOptions(id: Long)
    @Query("DELETE FROM saved_game WHERE profileId = :id") abstract suspend fun savedGames(id: Long)
    @Query("DELETE FROM custom_move WHERE profileId = :id") abstract suspend fun customMoves(id: Long)
    @Query("DELETE FROM next_day_check WHERE profileId = :id") abstract suspend fun nextDay(id: Long)
    @Query("DELETE FROM check_up WHERE profileId = :id") abstract suspend fun checkUps(id: Long)
    @Query("DELETE FROM activity WHERE profileId = :id") abstract suspend fun activities(id: Long)
    @Query("DELETE FROM program WHERE profileId = :id") abstract suspend fun program(id: Long)
    @Query("DELETE FROM profile WHERE id = :id") abstract suspend fun profile(id: Long)

    /** Only the picked parts of the log. A session's rests, stops and next-day answers go with it. */
    @Transaction
    open suspend fun log(id: Long, parts: Set<LogPart>) {
        if (LogPart.CHECK_INS in parts) checkIns(id)
        if (LogPart.SESSIONS in parts) { rounds(id); stops(id); sessions(id); nextDay(id) }
        if (LogPart.ACTIVITIES in parts) activities(id)
        if (LogPart.CHECK_UPS in parts) checkUps(id)
    }

    /** Everything the person made. Their program and the profile itself stay. */
    @Transaction
    open suspend fun everythingOf(id: Long) {
        checkIns(id); rounds(id); stops(id); sessions(id); settings(id)
        levelOptions(id); savedGames(id); customMoves(id); nextDay(id); checkUps(id); activities(id)
    }
}

/** One profile's rows as plain lists, for a saved copy. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM check_in WHERE profileId = :id ORDER BY savedAt")
    suspend fun checkIns(id: Long): List<CheckInEntity>

    @Query("SELECT * FROM session WHERE profileId = :id ORDER BY savedAt")
    suspend fun sessions(id: Long): List<SessionEntity>

    @Query("SELECT * FROM round WHERE profileId = :id ORDER BY sessionId, number")
    suspend fun rounds(id: Long): List<RoundEntity>

    @Query("SELECT * FROM stop_event WHERE profileId = :id ORDER BY atMillis, id")
    suspend fun stops(id: Long): List<StopEventEntity>

    @Query("SELECT * FROM next_day_check WHERE profileId = :id ORDER BY sessionDate, dayAfter")
    suspend fun nextDays(id: Long): List<NextDayEntity>

    @Query("SELECT * FROM check_up WHERE profileId = :id ORDER BY savedAt")
    suspend fun checkUps(id: Long): List<CheckUpEntity>

    @Query("SELECT * FROM activity WHERE profileId = :id ORDER BY date, savedAt")
    suspend fun activities(id: Long): List<ActivityEntity>

    @Query("SELECT * FROM custom_move WHERE profileId = :id ORDER BY created, id")
    suspend fun customMoves(id: Long): List<CustomMoveEntity>
}

/** One saved session with its rounds and stop events, ready to write together. */
data class SessionRows(
    val session: SessionEntity,
    val rounds: List<RoundEntity>,
    val stops: List<StopEventEntity>,
)

@Dao
abstract class LogDao {

    @Query("SELECT * FROM check_in WHERE profileId = :profileId ORDER BY savedAt")
    abstract fun checkIns(profileId: Long): Flow<List<CheckInEntity>>

    @Query("SELECT * FROM session WHERE profileId = :profileId ORDER BY savedAt")
    abstract fun sessions(profileId: Long): Flow<List<SessionEntity>>

    @Query("SELECT * FROM round WHERE profileId = :profileId ORDER BY sessionId, number")
    abstract fun rounds(profileId: Long): Flow<List<RoundEntity>>

    @Query("SELECT * FROM stop_event WHERE profileId = :profileId ORDER BY atMillis")
    abstract fun stops(profileId: Long): Flow<List<StopEventEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertCheckIn(row: CheckInEntity): Long

    @Query("DELETE FROM check_in WHERE profileId = :profileId AND date = :date")
    abstract suspend fun deleteCheckInsOn(profileId: Long, date: String)

    /** One check-in per day: replaces any saved for that date. */
    @Transaction
    open suspend fun upsertCheckIn(row: CheckInEntity) {
        deleteCheckInsOn(row.profileId, row.date)
        insertCheckIn(row)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertSession(row: SessionEntity): Long

    @Insert
    abstract suspend fun insertRounds(rows: List<RoundEntity>)

    @Insert
    abstract suspend fun insertStops(rows: List<StopEventEntity>)

    @Query("SELECT id FROM session WHERE profileId = :profileId AND savedAt = :savedAt")
    abstract suspend fun sessionId(profileId: Long, savedAt: Long): Long?

    @Query("DELETE FROM session WHERE id = :id")
    abstract suspend fun deleteSession(id: Long)

    @Query("DELETE FROM round WHERE sessionId = :sessionId")
    abstract suspend fun deleteRounds(sessionId: Long)

    @Query("DELETE FROM stop_event WHERE sessionId = :sessionId")
    abstract suspend fun deleteStops(sessionId: Long)

    /** Adds a session, or replaces the one with the same start time, with its rounds and stop events. */
    @Transaction
    open suspend fun upsertSession(rows: SessionRows) {
        val s = rows.session
        sessionId(s.profileId, s.savedAt)?.let { old ->
            deleteRounds(old)
            deleteStops(old)
            deleteSession(old)
        }
        writeSession(rows)
    }

    /** Writes a session unless one with the same start time is already there. Returns false if it was. */
    @Transaction
    open suspend fun insertSessionIfNew(rows: SessionRows): Boolean = writeSession(rows)

    private suspend fun writeSession(rows: SessionRows): Boolean {
        val id = insertSession(rows.session.copy(id = 0))
        if (id == -1L) return false
        if (rows.rounds.isNotEmpty()) insertRounds(rows.rounds.map { it.copy(id = 0, sessionId = id) })
        if (rows.stops.isNotEmpty()) insertStops(rows.stops.map { it.copy(id = 0, sessionId = id) })
        return true
    }

    /** The one-time import from the old log file, all or nothing. Rows already there are left alone. */
    @Transaction
    open suspend fun importAll(checkIns: List<CheckInEntity>, sessions: List<SessionRows>) {
        checkIns.forEach { insertCheckIn(it.copy(id = 0)) }
        sessions.forEach { writeSession(it) }
    }
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM profile_settings WHERE profileId = :profileId")
    fun observe(profileId: Long): Flow<ProfileSettingsEntity?>

    @Query("SELECT * FROM profile_settings WHERE profileId = :profileId")
    suspend fun get(profileId: Long): ProfileSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: ProfileSettingsEntity)
}

@Dao
interface LevelOptionsDao {
    @Query("SELECT * FROM level_options WHERE profileId = :profileId")
    fun observe(profileId: Long): Flow<List<LevelOptionsEntity>>

    @Query("SELECT * FROM level_options WHERE profileId = :profileId")
    suspend fun all(profileId: Long): List<LevelOptionsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(rows: List<LevelOptionsEntity>)
}

@Dao
interface SavedGameDao {
    @Query("SELECT * FROM saved_game WHERE profileId = :profileId ORDER BY created, id")
    fun observe(profileId: Long): Flow<List<SavedGameEntity>>

    @Query("SELECT * FROM saved_game WHERE profileId = :profileId ORDER BY created, id")
    suspend fun all(profileId: Long): List<SavedGameEntity>

    @Query("SELECT * FROM saved_game WHERE profileId = :profileId AND id = :id")
    suspend fun get(profileId: Long, id: Long): SavedGameEntity?

    @Insert
    suspend fun insert(row: SavedGameEntity): Long

    @Update
    suspend fun update(row: SavedGameEntity)

    @Query("DELETE FROM saved_game WHERE profileId = :profileId AND id = :id")
    suspend fun delete(profileId: Long, id: Long)
}

@Dao
interface CustomMoveDao {
    @Query("SELECT * FROM custom_move WHERE profileId = :profileId ORDER BY created, id")
    fun observe(profileId: Long): Flow<List<CustomMoveEntity>>

    @Insert
    suspend fun insert(row: CustomMoveEntity): Long

    @Query("DELETE FROM custom_move WHERE profileId = :profileId AND id = :id")
    suspend fun delete(profileId: Long, id: Long)
}

@Dao
interface CheckUpDao {
    @Query("SELECT * FROM check_up WHERE profileId = :profileId ORDER BY savedAt")
    fun observe(profileId: Long): Flow<List<CheckUpEntity>>

    @Query("SELECT COUNT(*) FROM check_up WHERE profileId = :profileId AND savedAt = :savedAt")
    suspend fun count(profileId: Long, savedAt: Long): Int

    @Insert
    suspend fun insert(row: CheckUpEntity)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity WHERE profileId = :profileId ORDER BY date, savedAt")
    fun observe(profileId: Long): Flow<List<ActivityEntity>>

    /** Adds one, or changes the one with the same id. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: ActivityEntity)

    @Query("DELETE FROM activity WHERE profileId = :profileId AND id = :id")
    suspend fun delete(profileId: Long, id: Long)
}

@Dao
interface NextDayDao {
    @Query("SELECT * FROM next_day_check WHERE profileId = :profileId ORDER BY sessionDate, dayAfter")
    fun observe(profileId: Long): Flow<List<NextDayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: NextDayEntity)
}
