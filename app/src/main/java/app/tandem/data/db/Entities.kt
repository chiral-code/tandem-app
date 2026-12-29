package app.tandem.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/*
 * The private database. Every row a person makes carries a profileId. The first profile
 * is "me"; a clinician can add more. Enums are stored by name, so
 * a renamed value reads back as "not noted" rather than breaking the app. Rows marked
 * Serializable go into a saved copy: see app.tandem.data.Backup before changing one.
 */

@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Long,
    /** A code or initials, never a full name. */
    val code: String,
    val created: Long,
)

@Entity(
    tableName = "check_in",
    indices = [Index(value = ["profileId", "date", "savedAt"], unique = true)],
)
@Serializable
data class CheckInEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    /** ISO date, for example 2026-12-19. */
    val date: String,
    val energy: String?,
    val fog: String?,
    /** Feeling names, as a JSON list. */
    val feelings: String,
    val savedAt: Long,
)

@Entity(
    tableName = "session",
    indices = [Index(value = ["profileId", "savedAt"], unique = true)],
)
@Serializable
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    /** When the session started; also its id in the app. */
    val savedAt: Long,
    val date: String,
    val game: String,
    /** From the old box course; kept so older sessions still read. */
    val cueLevel: String,
    val roundsDone: Int,
    val roundsPlanned: Int,
    val cuesDone: Int,
    val stoppedEarly: Boolean,
    val feltWorse: Boolean,
    val rating: String?,
    /** Move names, as a JSON list. */
    val moves: String,
    val minutes: Int?,
    val minutesPicked: Int?,
    val beatSec: Int? = null,
    val roundSec: Int? = null,
    val suggestion: String? = null,
    val suggestionTaken: Boolean? = null,
    val heartCeiling: Int? = null,
)

@Entity(tableName = "round", indices = [Index("profileId"), Index("sessionId")])
@Serializable
data class RoundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    /** The session row's id. */
    val sessionId: Long,
    /** 1-based. */
    val number: Int,
    val rating: String?,
    /** Cues shown in the round: done plus skipped. */
    val cues: Int,
    val done: Int,
    val skipped: Int,
    /** 0 to 1, or null when it wasn't asked. */
    val recall: Double? = null,
    val recallLength: Int? = null,
    val peakHeart: Int? = null,
)

/** Something worth a clinician's attention: a session stopped early, "I feel worse", or a rest gate skipped. */
@Entity(tableName = "stop_event", indices = [Index("profileId"), Index("sessionId")])
@Serializable
data class StopEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val sessionId: Long?,
    val kind: String,
    val atMillis: Long,
)

enum class StopKind { STOPPED_EARLY, FELT_WORSE, SKIPPED_GATE }

/** The limits for one profile's sessions. At most one row per profile. */
@Entity(tableName = "program", indices = [Index("profileId")])
@Serializable
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    /** The limits, as text from [app.tandem.data.ProgramStore]. */
    val setup: String,
    val created: Long,
    /** Set behind the clinician PIN, so changing or removing it needs the PIN. */
    @ColumnInfo(defaultValue = "1") val locked: Boolean = true,
)

/** One row for the whole device: which profile is in use, and the clinician PIN as a salted hash. */
@Entity(tableName = "device")
data class DeviceEntity(
    @PrimaryKey val id: Int = 1,
    val activeProfile: Long = 1,
    /** The highest profile id ever given out, so ids are never used twice. */
    val lastProfileId: Long = 1,
    val pinSalt: String? = null,
    val pinHash: String? = null,
    val pinRounds: Int = 0,
    val wrongTries: Int = 0,
    val lockedUntil: Long = 0,
)

/** Each profile's own settings (sound, font, theme, game setup and the rest), serialized by [app.tandem.data.SettingsCodec]. */
@Entity(tableName = "profile_settings")
data class ProfileSettingsEntity(
    @PrimaryKey val profileId: Long,
    val json: String,
    val updated: Long,
)

/** One starting level's "More options" for a profile. Enums are stored by name; unknown names read as that level's default. */
@Entity(tableName = "level_options", primaryKeys = ["profileId", "level"])
@Serializable
data class LevelOptionsEntity(
    val profileId: Long,
    val level: String,
    val stance: String,
    val jumping: Boolean,
    val library: String,
    val equipment: String,
)

/** A game someone saved to play again. [setup] is text from [app.tandem.data.GameSetupCodec]. */
@Entity(tableName = "saved_game", indices = [Index("profileId")])
@Serializable
data class SavedGameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val profileId: Long,
    val name: String,
    val setup: String,
    val created: Long,
    val updated: Long,
)

/** A move someone wrote themselves. [effort] is stored by name. */
@Entity(tableName = "custom_move", indices = [Index("profileId")])
@Serializable
data class CustomMoveEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val profileId: Long,
    val name: String,
    val line: String,
    val seated: Boolean,
    val effort: String,
    val seatedLine: String,
    val created: Long,
)

/** One finished check-up: moving and remembering, alone and then together. */
@Entity(tableName = "check_up", indices = [Index("profileId")])
@Serializable
data class CheckUpEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val date: String,
    val savedAt: Long,
    val moveId: String,
    val movesAlone: Int,
    val movesTogether: Int,
    val recallAlone: Double,
    val recallTogether: Double,
)

/** Something active someone did away from the games, in their own words. [rating] is stored by name. */
@Entity(tableName = "activity", indices = [Index("profileId")])
@Serializable
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val date: String,
    val what: String,
    val minutes: Int?,
    val rating: String?,
    val savedAt: Long,
)

/** How someone felt some days after a session day: usually the next day only. A null [answer] means it was skipped. */
@Entity(tableName = "next_day_check", primaryKeys = ["profileId", "sessionDate", "dayAfter"])
@Serializable
data class NextDayEntity(
    val profileId: Long,
    val sessionDate: String,
    val answer: String?,
    val savedAt: Long,
    @androidx.room.ColumnInfo(defaultValue = "1") val dayAfter: Int = 1,
)
