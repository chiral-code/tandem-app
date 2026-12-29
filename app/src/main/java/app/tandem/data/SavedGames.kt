package app.tandem.data

import app.tandem.core.Letters
import app.tandem.core.checkin.ProtectEnergy
import app.tandem.core.game.CueLook
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.game.Recall
import app.tandem.core.game.Reps
import app.tandem.core.game.Slot
import app.tandem.core.game.Slots
import app.tandem.core.game.pairsFor
import app.tandem.core.game.canBeJustColor
import app.tandem.core.session.Beat
import app.tandem.core.session.CuesMove
import app.tandem.core.session.Pace
import app.tandem.core.session.RoundLength
import app.tandem.core.session.SessionGoal
import app.tandem.data.db.SavedGameDao
import app.tandem.data.db.SavedGameEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything that makes up a game someone set up: the game and its options, the pairs
 * with their moves, hints, shuffle, reps challenge, how cues come and the pace.
 *
 * Never the day's check-in: a saved game played on a foggy or low-energy day is still
 * slowed or simplified by the check-in, and never sped up. The same shape will carry
 * programs a clinician sets, which are saved games that can't be changed.
 */
@Serializable
data class GameSetup(
    /** Bumped when the shape changes, so older saves can be read and moved forward. */
    val version: Int = VERSION,
    val game: Game,
    val gameOptions: GameOptions,
    /** One move id per pair in play, in key order. */
    val moves: List<String>,
    val pairHints: Boolean,
    val shufflePairs: Boolean,
    val repsChallenge: Boolean,
    val cueVoice: CueVoice,
    val paceSec: Int,
    /** Added after the first saves, which all had shapes: they read as Color and shape. */
    val cueLook: CueLook = CueLook.COLOR_AND_SHAPE,
    /** Reps per cue for each pair in play. Also added later: earlier saves read as one each. */
    val reps: List<Int> = emptyList(),
    /** Added with cues on a beat: earlier saves wait for a tap, as they always did. */
    val cuesMove: CuesMove = CuesMove.WHEN_DONE,
    val beatSec: Int = Beat.DEFAULT_SEC,
    val roundSec: Int = RoundLength.DEFAULT_SEC,
    /** Null in earlier saves, which then ask as that game does by default. */
    val recall: Boolean? = null,
    /** How many cues the game is. Null in earlier saves and codes, which leave it to the person. */
    val cues: Int? = null,
    /** The color of each pair, in order. Null in earlier saves and codes, which leave each person their own. */
    val colors: List<KeyColor>? = null,
) {
    private val asks: Boolean get() = Recall.alwaysOn(game) || (recall ?: Recall.onByDefault(game))

    val pairs: Int get() = gameOptions.pairs

    /** The pairs as this game shows them. */
    fun slots(): List<Slot> = Slots.build(pairs, colors = KeyColor.arranged(colors))

    /**
     * Puts this setup into [s]. Keys beyond the pairs in play keep the moves they had. While someone
     * is protecting their energy, a game saved earlier never brings back a quicker pace or the reps challenge.
     */
    fun applyTo(s: Settings): Settings = s.copy(
        game = game,
        gameOptions = gameOptions,
        slotMoves = List(Slots.MAX_PAIRS) { i -> moves.getOrNull(i) ?: s.slotMoves.getOrNull(i) ?: Settings().slotMoves[i] },
        pairHints = pairHints,
        shufflePairs = shufflePairs,
        repsChallenge = repsChallenge && (!s.protectEnergy || s.repsChallenge),
        cueVoice = cueVoice,
        paceSec = Pace.clamp(if (s.protectEnergy) maxOf(paceSec, minOf(s.paceSec, ProtectEnergy.PACE_SEC)) else paceSec),
        cueLook = cueLook,
        slotReps = List(Slots.MAX_PAIRS) { i -> if (i < pairs) Reps.clamp(reps.getOrElse(i) { 1 }) else s.slotReps.getOrElse(i) { 1 } },
        cuesMove = cuesMove,
        beatSec = Beat.clamp(if (s.protectEnergy) maxOf(beatSec, minOf(s.beatSec, ProtectEnergy.BEAT_SEC)) else beatSec, game),
        roundSec = RoundLength.clamp(roundSec),
        recallGames = if (asks) s.recallGames + game else s.recallGames - game,
        cues = cues ?: s.cues,
        slotColors = colors?.let(KeyColor::arranged) ?: s.slotColors,
    )

    /**
     * The same setup with every option that doesn't change this game set to its default,
     * so two setups that play the same way compare equal.
     */
    fun normalized(): GameSetup {
        val d = GameOptions()
        val o = gameOptions
        val kept = GameOptions(
            pairs = o.pairs,
            pairKind = if (game == Game.REMEMBER_PAIR) o.pairKind else d.pairKind,
            direction = if (game == Game.REMEMBER_PAIR) o.direction else d.direction,
            sequenceLength = if (game == Game.SEQUENCE) o.sequenceLength else d.sequenceLength,
            flipEvery = if (game == Game.RULE_SWITCH) o.flipEvery else d.flipEvery,
            spots = if (game == Game.GAME_ROOM) o.namedSpots else d.spots,
            back = if (game == Game.ONE_BACK) o.back else d.back,
            countKind = if (game == Game.COUNT_RECALL) o.countKind else d.countKind,
            recallLength = if (game == Game.COUNT_RECALL) o.recallLength else d.recallLength,
        )
        return copy(
            version = VERSION,
            gameOptions = kept,
            moves = moves.take(o.pairs),
            cueLook = if (game.canBeJustColor(o)) cueLook else CueLook.COLOR_AND_SHAPE,
            reps = List(o.pairs) { i -> Reps.clamp(reps.getOrElse(i) { 1 }) },
            beatSec = if (cuesMove == CuesMove.ON_A_BEAT) Beat.clamp(beatSec, game) else Beat.DEFAULT_SEC,
            roundSec = if (cuesMove == CuesMove.ON_A_BEAT) RoundLength.clamp(roundSec) else RoundLength.DEFAULT_SEC,
            recall = asks,
            cues = SessionGoal.cues(cues)?.count,
            colors = colors?.let(KeyColor::arranged),
        )
    }

    private fun sameColors(other: GameSetup) = colors == null || other.colors == null || KeyColor.arranged(colors) == KeyColor.arranged(other.colors)

    /** The same game, however many cues it is played for, so a shorter day never asks to save it again. */
    fun matches(other: GameSetup): Boolean = sameColors(other) && normalized().copy(cues = null, colors = null) == other.normalized().copy(cues = null, colors = null)

    /** The same game and the same number of cues. */
    fun same(other: GameSetup): Boolean = sameColors(other) && normalized().copy(colors = null) == other.normalized().copy(colors = null)

    /** "Colored Shapes, 3 pairs". */
    val defaultName: String get() = if (game == Game.COUNT_RECALL) "${game.title}, ${gameOptions.recallLength} at a time" else "${game.title}, $pairs pairs"

    companion object {
        const val VERSION = 1

        fun from(s: Settings): GameSetup = GameSetup(
            game = s.game,
            gameOptions = s.gameOptions.copy(pairs = s.pairs),
            moves = s.slotMoves.take(s.pairs),
            pairHints = s.pairHints,
            shufflePairs = s.shufflePairs,
            repsChallenge = s.repsChallenge,
            cueVoice = s.cueVoice,
            paceSec = s.paceSec,
            cueLook = s.cueLook,
            reps = s.slotReps.take(s.pairs),
            cuesMove = s.cuesMove,
            beatSec = s.beatSec,
            roundSec = s.roundSec,
            recall = s.asksRecall(s.game),
            cues = s.cues,
            colors = s.slotColors,
        )
    }
}

/** A setup as text. Null when the text can't be read; numbers are kept within range. */
object GameSetupCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    fun encode(setup: GameSetup): String = json.encodeToString(GameSetup.serializer(), setup)

    fun decode(text: String): GameSetup? = runCatching { json.decodeFromString(GameSetup.serializer(), text) }
        .getOrNull()
        ?.let { s ->
            val o = s.gameOptions
            val pairs = o.pairsFor(s.game, s.cueLook)
            s.copy(
                gameOptions = o.copy(
                    pairs = pairs,
                    sequenceLength = o.sequenceLength.coerceIn(GameOptions.SEQUENCE_LENGTHS),
                    recallLength = o.recallLength.coerceIn(GameOptions.RECALL_LENGTHS),
                    back = o.back.coerceIn(GameOptions.HOW_FAR_BACK),
                    flipEvery = o.flipEvery.coerceIn(GameOptions.FLIP_EVERY),
                    spots = o.spots.take(GameOptions.SPOTS.last),
                ),
                moves = List(pairs) { i -> s.moves.getOrNull(i) ?: Settings().slotMoves[i] },
                paceSec = Pace.clamp(s.paceSec),
            )
        }
}

data class SavedGame(
    val id: Long,
    val name: String,
    val setup: GameSetup,
    val createdMillis: Long,
    val updatedMillis: Long,
)

/** Saved games for one profile. */
class SavedGames(private val dao: SavedGameDao, private val profileId: Long, private val now: () -> Long = System::currentTimeMillis) {

    /** Oldest first, so the list doesn't reorder itself. Rows that can't be read are left out. */
    val games: Flow<List<SavedGame>> = dao.observe(profileId).map { rows -> rows.mapNotNull(::fromRow) }.flowOn(Dispatchers.Default)

    suspend fun all(): List<SavedGame> = dao.all(profileId).mapNotNull(::fromRow)

    suspend fun matching(setup: GameSetup): SavedGame? = all().firstOrNull { it.setup.same(setup) }

    suspend fun save(name: String, setup: GameSetup): Long {
        val t = now()
        return dao.insert(SavedGameEntity(0, profileId, cleanName(name, setup), GameSetupCodec.encode(setup.normalized()), t, t))
    }

    suspend fun rename(id: Long, name: String) {
        val row = dao.get(profileId, id) ?: return
        val setup = GameSetupCodec.decode(row.setup) ?: return
        dao.update(row.copy(name = cleanName(name, setup), updated = now()))
    }

    suspend fun delete(id: Long) = dao.delete(profileId, id)

    private fun fromRow(r: SavedGameEntity): SavedGame? =
        GameSetupCodec.decode(r.setup)?.let { SavedGame(r.id, r.name, it, r.created, r.updated) }

    companion object {
        const val NAME_MAX = 40

        /** Trimmed and kept short; a blank name becomes the game and its pairs. */
        fun cleanName(name: String, setup: GameSetup): String =
            clip(name.trim().replace(Regex("\\s+"), " ")).trim().ifBlank { setup.defaultName }

        /** The first [NAME_MAX] letters, never half of an emoji. */
        fun clip(name: String): String = Letters.first(name, NAME_MAX)
    }
}

/** True when this setup is new: not saved yet, and asking is on. */
fun shouldAskToSave(settings: Settings, saved: List<SavedGame>): Boolean {
    if (!settings.askToSaveGames) return false
    val setup = GameSetup.from(settings)
    return saved.none { it.setup.matches(setup) }
}
