package app.tandem.data

import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.CustomMoves
import app.tandem.core.moves.Effort
import app.tandem.core.moves.Move
import app.tandem.core.moves.MoveSource
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.program.CodeText
import app.tandem.core.program.ProgramLimits
import app.tandem.core.session.Beat
import app.tandem.core.session.Pace
import app.tandem.core.session.RoundLength
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * A game someone designed: its name, its setup and any exercises written for it. Nothing about a person.
 * In [setup], "own_0" is the first of [own], and so on, until [on] fits it to a phone.
 */
data class DesignedGame(val name: String, val setup: GameSetup, val own: List<CustomMove> = emptyList()) {

    /** The exercises written for this game, by the id its setup uses. */
    val ownMoves: Map<String, Move> get() = own.indices.associate { i -> ownId(i) to CustomMoves.toMove(own[i]).copy(id = ownId(i)) }

    /** The ones written for it that aren't on this phone yet, each once. */
    fun newMoves(moves: Map<String, Move>): List<CustomMove> =
        own.filter { mine(it, moves) == null }.distinctBy { CustomMoves.toMove(it).copy(id = "") }

    /** Its setup with [moves], the ones this phone has. Any it doesn't have becomes a gentle one. */
    fun on(moves: Map<String, Move>): GameSetup {
        if (moves.isEmpty()) return setup
        return setup.copy(
            moves = setup.moves.mapIndexed { i, id ->
                val written = own.indices.firstOrNull { ownId(it) == id }?.let { mine(own[it], moves)?.id }
                written ?: id.takeIf { it in moves } ?: SlotDefaults.moves[i]
            },
        )
    }

    private fun mine(c: CustomMove, moves: Map<String, Move>): Move? {
        val made = CustomMoves.toMove(c)
        return moves.values.firstOrNull { it.source == MoveSource.CUSTOM && CustomMoves.same(it, made) }
    }

    companion object {
        fun ownId(i: Int): String = "own_$i"
    }
}

/**
 * A designed game as text or a QR picture, made in the app or on the game designer webpage
 * (web/game-designer.html, which writes the same thing in JavaScript; tests check both ways).
 */
object GameCode {
    const val PREFIX = "TANDEMG1"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    /** Library exercises go by name, and every copy of Tandem has them all. */
    private val LIBRARY_ID = Regex("db_[A-Za-z0-9_-]{1,80}")

    @Serializable
    private class Written(val name: String = "", val line: String = "", val seated: Boolean = false, val effort: Effort = Effort.LOWER, val seatedLine: String = "")

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    private class Packed(
        val name: String = "",
        val setup: JsonElement,
        /** Left out when there are none, so most codes stay short. */
        @EncodeDefault(EncodeDefault.Mode.NEVER) val own: List<Written> = emptyList(),
    )

    fun encode(game: DesignedGame): String {
        val setup = shareable(game.setup, game.own.size)
        val own = game.own.map { Written(it.name, it.line, it.seated, it.effort, it.seatedLine) }
        val packed = Packed(SavedGames.cleanName(game.name, setup), json.parseToJsonElement(GameSetupCodec.encode(setup)), own)
        return CodeText.encode(PREFIX, json.encodeToString(Packed.serializer(), packed).toByteArray())
    }

    /** The game, or null when the text isn't a whole, unbroken game code. */
    fun decode(text: String): DesignedGame? = runCatching {
        // A whole link pastes as well as the code at its end.
        val at = text.indexOf(PREFIX, ignoreCase = true)
        val code = if (at < 0) text else text.substring(at).substringBefore('?')
        val packed = json.decodeFromString(Packed.serializer(), String(CodeText.decode(PREFIX, code) ?: return null))
        val read = GameSetupCodec.decode(packed.setup.toString()) ?: return null
        // Only the ones the game uses, tidied as if they were typed here. A blank one is left out.
        val written = packed.own.map { w ->
            fun plain(s: String) = s.map { if (it.isISOControl()) ' ' else it }.joinToString("")
            CustomMoves.clean(CustomMove(0, plain(w.name), plain(w.line), w.seated, w.effort, plain(w.seatedLine)))
        }
        val used = read.moves.take(read.pairs).distinct().filter { id -> written.indices.any { DesignedGame.ownId(it) == id && written[it] != null } }
        val setup = shareable(read.copy(moves = read.moves.map { id -> used.indexOf(id).let { if (it >= 0) DesignedGame.ownId(it) else if (id.startsWith("own_")) "" else id } }), used.size)
        val own = used.map { id -> written[written.indices.first { DesignedGame.ownId(it) == id }]!! }
        DesignedGame(SavedGames.cleanName(packed.name.filter { !it.isISOControl() }, setup), setup, own)
    }.getOrNull()

    /** True when [setup] uses a move someone wrote on this phone, so a gentle one goes along in its place. */
    fun leavesMovesBehind(setup: GameSetup): Boolean = setup.moves.take(setup.pairs).any(CustomMoves::isCustom)

    private fun travels(id: String, own: Int) =
        id in ProgramLimits.SHARED_MOVES || LIBRARY_ID.matches(id) || (0 until own).any { DesignedGame.ownId(it) == id }

    /** Only what every phone has or the code brings, with every number inside its range. */
    private fun shareable(s: GameSetup, own: Int): GameSetup = s.copy(
        gameOptions = s.gameOptions.copy(spots = s.gameOptions.spots.map { it.filter { c -> !c.isISOControl() }.trim().let { n -> app.tandem.core.Letters.first(n, GameOptions.SPOT_NAME_MAX) } }),
        moves = List(s.pairs) { i -> s.moves.getOrNull(i)?.takeIf { travels(it, own) } ?: SlotDefaults.moves[i] },
        paceSec = Pace.clamp(s.paceSec),
        beatSec = Beat.clamp(s.beatSec, s.game),
        roundSec = RoundLength.clamp(s.roundSec),
        // The usual colors stay out, so the code is short and the other person keeps their own.
        colors = s.colors?.let(KeyColor::arranged)?.takeIf { it != KeyColor.entries },
    ).normalized()
}
