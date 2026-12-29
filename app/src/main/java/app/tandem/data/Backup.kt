package app.tandem.data

import androidx.room.withTransaction
import app.tandem.core.moves.CustomMoves
import app.tandem.data.db.ActivityEntity
import app.tandem.data.db.CheckInEntity
import app.tandem.data.db.CheckUpEntity
import app.tandem.data.db.CustomMoveEntity
import app.tandem.data.db.LevelOptionsEntity
import app.tandem.data.db.NextDayEntity
import app.tandem.data.db.ProfileSettingsEntity
import app.tandem.data.db.ProgramEntity
import app.tandem.data.db.RoundEntity
import app.tandem.data.db.SavedGameEntity
import app.tandem.data.db.SessionEntity
import app.tandem.data.db.StopEventEntity
import app.tandem.data.db.TandemDatabase
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything one person recorded and set up, as it goes into a saved copy. Never anyone else's
 * profile, and never the clinician PIN. A column added to a table later needs a default, so copies
 * saved before it still read (a test keeps an old copy to check).
 */
@Serializable
data class Backup(
    val format: Int = FORMAT,
    val savedAt: Long,
    /** The settings text, from [SettingsCodec]. */
    val settings: String? = null,
    val levelOptions: List<LevelOptionsEntity> = emptyList(),
    val savedGames: List<SavedGameEntity> = emptyList(),
    val customMoves: List<CustomMoveEntity> = emptyList(),
    val checkIns: List<CheckInEntity> = emptyList(),
    val sessions: List<SessionEntity> = emptyList(),
    val rounds: List<RoundEntity> = emptyList(),
    val stops: List<StopEventEntity> = emptyList(),
    val nextDays: List<NextDayEntity> = emptyList(),
    val checkUps: List<CheckUpEntity> = emptyList(),
    val activities: List<ActivityEntity> = emptyList(),
    val program: ProgramEntity? = null,
) {
    /** "14 sessions, 10 check-ins and 1 saved game", or null when there is nothing but settings. */
    val words: String? get() {
        fun n(count: Int, one: String, many: String) = if (count == 0) null else "$count ${if (count == 1) one else many}"
        val parts = listOfNotNull(
            n(sessions.size, "session", "sessions"),
            n(activities.size, "activity", "activities"),
            n(checkIns.size, "check-in", "check-ins"),
            n(checkUps.size, "check-up", "check-ups"),
            n(savedGames.size, "saved game", "saved games"),
            n(customMoves.size, "move of your own", "moves of your own"),
        )
        return if (parts.size < 2) parts.firstOrNull() else parts.dropLast(1).joinToString(", ") + " and " + parts.last()
    }

    companion object {
        /** Goes up only when older versions of the app could not make sense of a copy. */
        const val FORMAT = 1
    }
}

object BackupCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun encode(b: Backup): ByteArray = json.encodeToString(Backup.serializer(), b).toByteArray()

    /** Null when it can't be read at all. */
    fun decode(bytes: ByteArray): Backup? = runCatching { json.decodeFromString(Backup.serializer(), bytes.decodeToString()) }.getOrNull()
}

/** One profile's rows out of the database, and back in. */
class Backups(private val db: TandemDatabase) {

    suspend fun read(profileId: Long, now: Long = System.currentTimeMillis()): Backup = db.withTransaction {
        val d = db.backup()
        Backup(
            savedAt = now,
            settings = db.settings().get(profileId)?.json,
            levelOptions = db.levelOptions().all(profileId),
            savedGames = db.savedGames().all(profileId),
            customMoves = d.customMoves(profileId),
            checkIns = d.checkIns(profileId),
            sessions = d.sessions(profileId),
            rounds = d.rounds(profileId),
            stops = d.stops(profileId),
            nextDays = d.nextDays(profileId),
            checkUps = d.checkUps(profileId),
            activities = d.activities(profileId),
            program = db.programs().get(profileId),
        )
    }

    /** Whether a program set behind the PIN is in place here. One is never replaced by a copy. */
    suspend fun hasLockedProgram(profileId: Long): Boolean = db.programs().get(profileId)?.locked == true

    /**
     * Puts a copy in place of everything this profile has, all or nothing. Row numbers are given out
     * again, so nobody else's rows can be touched, and whatever pointed at the old numbers follows.
     */
    suspend fun bringBack(profileId: Long, b: Backup) = db.withTransaction {
        val d = db.backup()
        db.erase().everythingOf(profileId)

        val moveIds = b.customMoves.associate { m ->
            CustomMoves.idFor(m.id) to CustomMoves.idFor(db.customMoves().insert(m.copy(id = 0, profileId = profileId)))
        }
        fun moved(id: String) = moveIds[id] ?: id

        val settings = b.settings?.let(SettingsCodec::decode) ?: Settings()
        val fitted = settings.copy(slotMoves = settings.slotMoves.map(::moved))
        db.settings().put(ProfileSettingsEntity(profileId, SettingsCodec.encode(fitted), System.currentTimeMillis()))
        db.levelOptions().put(b.levelOptions.map { it.copy(profileId = profileId) })

        b.savedGames.forEach { g ->
            val setup = GameSetupCodec.decode(g.setup)?.let { s -> GameSetupCodec.encode(s.copy(moves = s.moves.map(::moved))) } ?: g.setup
            db.savedGames().insert(g.copy(id = 0, profileId = profileId, setup = setup))
        }

        b.checkIns.forEach { db.log().insertCheckIn(it.copy(id = 0, profileId = profileId)) }
        val sessionIds = b.sessions.associate { it.id to db.log().insertSession(it.copy(id = 0, profileId = profileId)) }.filterValues { it > 0 }
        db.log().insertRounds(b.rounds.mapNotNull { r -> sessionIds[r.sessionId]?.let { r.copy(id = 0, profileId = profileId, sessionId = it) } })
        db.log().insertStops(b.stops.map { it.copy(id = 0, profileId = profileId, sessionId = it.sessionId?.let(sessionIds::get)) })
        b.nextDays.forEach { db.nextDay().put(it.copy(profileId = profileId)) }
        b.checkUps.forEach { db.checkUps().insert(it.copy(id = 0, profileId = profileId, moveId = moved(it.moveId))) }
        b.activities.forEach { db.activities().put(it.copy(id = 0, profileId = profileId)) }

        if (!hasLockedProgram(profileId)) {
            db.erase().program(profileId)
            b.program?.takeIf { ProgramStore.decode(it.setup) != null }?.let { db.programs().insert(it.copy(id = 0, profileId = profileId)) }
        }
        Unit
    }
}
