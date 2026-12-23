package app.tandem.data

import app.tandem.core.game.Game
import app.tandem.core.game.GameCueGenerator
import app.tandem.core.game.GameOptions
import app.tandem.core.game.PairDirection
import app.tandem.core.game.PairKind
import app.tandem.core.game.Recall
import app.tandem.core.game.Reps
import app.tandem.core.game.Slots
import app.tandem.core.game.canBeJustColor
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.program.CodeText
import app.tandem.core.program.ProgramLimits
import app.tandem.core.session.Beat
import app.tandem.core.session.CuesMove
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
        val packed = json.decodeFromString(Packed.serializer(), String(CodeText.decode(PREFIX, text) ?: return null))
        val setup = shareable(GameSetupCodec.decode(packed.setup.toString()) ?: return null)
        DesignedGame(SavedGames.cleanName(packed.name.filter { !it.isISOControl() }, setup), setup)
    }.getOrNull()

    /** True when [setup] uses a move only this phone knows, so a gentle one goes along in its place. */
    fun leavesMovesBehind(setup: GameSetup): Boolean = setup.moves.take(setup.pairs).any { it !in ProgramLimits.SHARED_MOVES }

    /** Only what every phone has, with every number inside its range. */
    private fun shareable(s: GameSetup): GameSetup = s.copy(
        gameOptions = s.gameOptions.copy(spots = s.gameOptions.spots.map { it.filter { c -> !c.isISOControl() }.trim().take(GameOptions.SPOT_NAME_MAX) }),
        moves = List(s.pairs) { i -> s.moves.getOrNull(i)?.takeIf { it in ProgramLimits.SHARED_MOVES } ?: SlotDefaults.moves[i] },
        paceSec = Pace.clamp(s.paceSec),
        beatSec = Beat.clamp(s.beatSec, s.game),
        roundSec = RoundLength.clamp(s.roundSec),
    ).normalized()
}

/** Everything a setup holds, one plain line each, to read before saving it. */
fun GameSetup.inWords(moveName: (String) -> String?): List<String> {
    val o = gameOptions
    val oneMove = game == Game.COUNT_RECALL
    val onABeat = cuesMove == CuesMove.ON_A_BEAT
    val own = when (game) {
        Game.REMEMBER_PAIR -> {
            val other = if (o.pairKind == PairKind.COLOR_LETTER) "letter" else "shape"
            "${o.pairKind.title}. You see the ${if (o.direction == PairDirection.BY_COLOR) "color" else other}"
        }
        Game.SEQUENCE -> "${o.sequenceLength} cues at a time"
        Game.ONE_BACK -> if (o.back == 1) "One cue back" else "Two cues back"
        Game.COUNT_RECALL -> "${o.countKind.title}, ${o.recallLength} at a time"
        Game.RULE_SWITCH -> "The rule flips every ${o.flipEvery} cues"
        Game.GAME_ROOM -> if (o.namedSpots.isEmpty()) null else "Spots: ${o.namedSpots.joinToString(", ")}"
        else -> null
    }
    return listOfNotNull(
        game.title,
        own,
        "Just color".takeIf { cueLook == app.tandem.core.game.CueLook.JUST_COLOR && game.canBeJustColor(o) },
        if (oneMove) "One move, kept going: ${moveName(moves.first()) ?: "a gentle move"}"
        else "$pairs pairs: " + moves.take(pairs).mapIndexed { i, m ->
            val n = Reps.clamp(reps.getOrElse(i) { 1 })
            // In Go / Hold the last key is the one to stay still on.
            if (game == Game.GO_HOLD && i == GameCueGenerator.holdSlot(pairs)) "Hold still"
            else (moveName(m) ?: "a gentle move") + if (n > 1 && !onABeat) " (${Reps.words(n)})" else ""
        }.joinToString(", "),
        cueVoice.title,
        if (onABeat) "On a beat, every ${Beat.clamp(beatSec, game)} seconds, in rounds of $roundSec seconds" else "${Pace.words(paceSec)} of rest between cues",
        "Recall card".takeIf { (recall ?: Recall.onByDefault(game)) && !Recall.alwaysOn(game) },
        "Pair hints".takeIf { pairHints },
        "Shuffled pairs".takeIf { shufflePairs },
        "Reps challenge".takeIf { repsChallenge && !onABeat && !oneMove },
    )
}
