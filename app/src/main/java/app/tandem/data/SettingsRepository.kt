package app.tandem.data

import android.content.Context
import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.game.Reps
import app.tandem.core.game.Slots
import app.tandem.core.moves.Equipment
import app.tandem.core.moves.LevelDefaults
import app.tandem.core.moves.LevelOptions
import app.tandem.core.moves.LibraryScope
import app.tandem.core.moves.MoveLevel
import app.tandem.core.moves.Stance
import app.tandem.core.session.Beat
import app.tandem.core.session.Pace
import app.tandem.core.session.RoundLength
import app.tandem.core.session.SessionGoal
import app.tandem.data.db.LevelOptionsEntity
import app.tandem.data.db.ProfileSettingsEntity
import app.tandem.data.db.TandemDatabase
import app.tandem.core.program.ProgramLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Settings as text. Unknown keys are skipped and unknown or broken values fall back
 * to their defaults, so settings saved by a newer or older version still read.
 * Level options are not in the text; they have their own table (see [LevelOptionsRows]).
 */
object SettingsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun encode(s: Settings): String = json.encodeToString(Settings.serializer(), s)

    fun decode(text: String): Settings = runCatching { json.decodeFromString(Settings.serializer(), text) }
        .getOrDefault(Settings())
        .sane()

    @Serializable
    private class OldLevelOptions(val levelOptions: Map<MoveLevel, LevelOptions> = emptyMap())

    /** Level options that an earlier version kept inside the settings text, or null if there are none. */
    fun oldLevelOptions(text: String): Map<MoveLevel, LevelOptions>? = runCatching {
        val obj: JsonObject = json.parseToJsonElement(text).jsonObject
        if ("levelOptions" !in obj) null else json.decodeFromString(OldLevelOptions.serializer(), text).levelOptions
    }.getOrNull()

    /** Numbers kept within their ranges, whatever was stored. */
    private fun Settings.sane(): Settings = copy(
        paceSec = Pace.clamp(paceSec),
        beatSec = beatSec.coerceIn(Beat.MIN_SEC, Beat.MAX_SEC),
        roundSec = RoundLength.clamp(roundSec),
        cues = SessionGoal.cues(cues)?.count,
        heartCeiling = heartCeiling?.coerceIn(ProgramLimits.HEART),
        protectMinutes = protectMinutes.coerceIn(app.tandem.core.checkin.ProtectEnergy.MINUTES),
        sessionBrightness = app.tandem.core.session.BrightnessCap.clamp(sessionBrightness),
        gameOptions = gameOptions.copy(
            pairs = gameOptions.pairs.coerceIn(Slots.MIN_PAIRS, Slots.MAX_PAIRS),
            sequenceLength = gameOptions.sequenceLength.coerceIn(GameOptions.SEQUENCE_LENGTHS),
            recallLength = gameOptions.recallLength.coerceIn(GameOptions.RECALL_LENGTHS),
            back = gameOptions.back.coerceIn(GameOptions.HOW_FAR_BACK),
            flipEvery = gameOptions.flipEvery.coerceIn(GameOptions.FLIP_EVERY),
            spots = gameOptions.spots.take(GameOptions.SPOTS.last),
        ),
        // Keys added since these were saved start with a move that suits how the person moves.
        slotMoves = app.tandem.core.moves.MoveFit.startingMoves(moveAbilities).mapIndexed { i, start -> slotMoves.getOrNull(i) ?: start },
        slotReps = Reps.forSlots(slotReps),
        slotColors = KeyColor.arranged(slotColors),
    )
}

/** Level options to and from their table rows. A level with no row, or a broken one, uses its defaults. */
object LevelOptionsRows {

    fun toRows(profileId: Long, options: Map<MoveLevel, LevelOptions>): List<LevelOptionsEntity> =
        options.map { (level, o) ->
            LevelOptionsEntity(profileId, level.name, o.stance.name, o.jumping, o.library.name, o.equipment.name)
        }

    fun fromRows(rows: List<LevelOptionsEntity>): Map<MoveLevel, LevelOptions> {
        val stored = rows.mapNotNull { r ->
            val level = MoveLevel.entries.firstOrNull { it.name == r.level } ?: return@mapNotNull null
            val d = LevelDefaults.forLevel(level)
            level to LevelOptions(
                stance = Stance.entries.firstOrNull { it.name == r.stance } ?: d.stance,
                jumping = r.jumping,
                library = LibraryScope.entries.firstOrNull { it.name == r.library } ?: d.library,
                equipment = Equipment.entries.firstOrNull { it.name == r.equipment } ?: d.equipment,
            )
        }.toMap()
        return LevelDefaults.all + stored
    }

    /** Only the levels whose options differ from [before]. */
    fun changed(before: Map<MoveLevel, LevelOptions>, after: Map<MoveLevel, LevelOptions>): Map<MoveLevel, LevelOptions> =
        after.filter { (level, o) -> before[level] != o }
}

/** One profile's settings, as its program allows them. */
data class InUse(val profileId: Long, val settings: Settings, val program: Program?)

/** The settings of the profile in use, kept in the encrypted database. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepository(context: Context) {

    private val context = context.applicationContext
    private val mutex = Mutex()

    /** The settings and the profile they belong to, inside that profile's program, following any switch. */
    val inUse: Flow<InUse> = flow {
        val s = StorageProvider.get(context)
        val clinic = Clinic(s.db)
        emitAll(
            s.profile.flatMapLatest { id ->
                combine(s.db.settings().observe(id), s.db.levelOptions().observe(id), clinic.observeProgram(id)) { row, levels, program ->
                    val stored = (row?.let { SettingsCodec.decode(it.json) } ?: Settings()).copy(levelOptions = LevelOptionsRows.fromRows(levels))
                    InUse(id, (program?.limits ?: ProgramLimits.NONE).apply(stored), program)
                }
            },
        )
    }.flowOn(Dispatchers.Default) // reading the text never holds up the screen

    suspend fun update(transform: (Settings) -> Settings) = mutex.withLock {
        val s = StorageProvider.get(context)
        val limits = Clinic(s.db).program(s.profileId)?.limits ?: ProgramLimits.NONE
        // Changes start from what the person sees, and what is kept is inside the program too.
        write(s.db, s.profileId) { limits.apply(transform(limits.apply(it))) }
    }

    companion object {
        suspend fun read(db: TandemDatabase, profileId: Long): Settings {
            val base = db.settings().get(profileId)?.let { SettingsCodec.decode(it.json) } ?: Settings()
            return base.copy(levelOptions = LevelOptionsRows.fromRows(db.levelOptions().all(profileId)))
        }

        /** Applies [transform] and writes back only what changed: the settings text, the level rows, or both. */
        suspend fun write(db: TandemDatabase, profileId: Long, transform: (Settings) -> Settings) {
            val current = read(db, profileId)
            val next = transform(current)
            if (next == current) return
            val levels = LevelOptionsRows.changed(current.levelOptions, next.levelOptions)
            if (levels.isNotEmpty()) db.levelOptions().put(LevelOptionsRows.toRows(profileId, levels))
            if (next.copy(levelOptions = current.levelOptions) != current) {
                db.settings().put(ProfileSettingsEntity(profileId, SettingsCodec.encode(next), System.currentTimeMillis()))
            }
        }
    }
}
