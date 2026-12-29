package app.tandem.data

import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.program.CodeText
import app.tandem.core.program.ProgramLimits
import app.tandem.core.session.Beat
import app.tandem.core.session.Pace
import app.tandem.core.session.RoundLength
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** A game someone designed: its name and its setup. Nothing about a person. */
data class DesignedGame(val name: String, val setup: GameSetup)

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

    @Serializable
    private class Packed(val name: String = "", val setup: JsonElement)

    fun encode(game: DesignedGame): String {
        val setup = shareable(game.setup)
        val packed = Packed(SavedGames.cleanName(game.name, setup), json.parseToJsonElement(GameSetupCodec.encode(setup)))
        return CodeText.encode(PREFIX, json.encodeToString(Packed.serializer(), packed).toByteArray())
    }

    /** The game, or null when the text isn't a whole, unbroken game code. */
    fun decode(text: String): DesignedGame? = runCatching {
        // A whole link pastes as well as the code at its end.
        val at = text.indexOf(PREFIX, ignoreCase = true)
        val code = if (at < 0) text else text.substring(at).substringBefore('?')
        val packed = json.decodeFromString(Packed.serializer(), String(CodeText.decode(PREFIX, code) ?: return null))
        val setup = shareable(GameSetupCodec.decode(packed.setup.toString()) ?: return null)
        DesignedGame(SavedGames.cleanName(packed.name.filter { !it.isISOControl() }, setup), setup)
    }.getOrNull()

    /** True when [setup] uses a move only this phone knows, so a gentle one goes along in its place. */
    fun leavesMovesBehind(setup: GameSetup): Boolean = setup.moves.take(setup.pairs).any { it !in ProgramLimits.SHARED_MOVES }

    /** Only what every phone has, with every number inside its range. */
    private fun shareable(s: GameSetup): GameSetup = s.copy(
        gameOptions = s.gameOptions.copy(spots = s.gameOptions.spots.map { it.filter { c -> !c.isISOControl() }.trim().let { n -> app.tandem.core.Letters.first(n, GameOptions.SPOT_NAME_MAX) } }),
        moves = List(s.pairs) { i -> s.moves.getOrNull(i)?.takeIf { it in ProgramLimits.SHARED_MOVES } ?: SlotDefaults.moves[i] },
        paceSec = Pace.clamp(s.paceSec),
        beatSec = Beat.clamp(s.beatSec, s.game),
        roundSec = RoundLength.clamp(s.roundSec),
        // The usual colors stay out, so the code is short and the other person keeps their own.
        colors = s.colors?.let(KeyColor::arranged)?.takeIf { it != KeyColor.entries },
    ).normalized()
}
