package app.tandem.data

import app.tandem.core.checkin.ProtectEnergy
import app.tandem.core.game.CueLook
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.game.Position
import app.tandem.core.game.Recall
import app.tandem.core.game.Reps
import app.tandem.core.game.pairsFor
import app.tandem.core.moves.LevelDefaults
import app.tandem.core.moves.LevelOptions
import app.tandem.core.moves.MoveAbility
import app.tandem.core.moves.MoveFit
import app.tandem.core.moves.MoveFilter
import app.tandem.core.moves.MoveLevel
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.session.Beat
import app.tandem.core.session.CuesMove
import app.tandem.core.session.Pace
import app.tandem.core.session.RoundLength
import kotlinx.serialization.Serializable

/** What "Protect my energy" changed when it went on, so turning it off can put it back. */
@Serializable
data class BeforeProtect(val paceSec: Int, val beatSec: Int, val position: Position, val repsChallenge: Boolean)

enum class ThemeChoice(val title: String) { LIGHT("Light"), DARK("Dark"), CUSTOM("Custom") }

enum class FontChoice(val title: String) {
    ROUNDED("Inter"), // stored name kept from the old rounded default
    ATKINSON("Atkinson Hyperlegible"),
    OPEN_DYSLEXIC("OpenDyslexic"),
}

enum class TextSize(val title: String, val scale: Float) {
    // Small still keeps the smallest label at 11sp or more, and system font scaling still applies on top.
    SMALL("Small", 0.9f),
    STANDARD("Standard", 1.0f),
    LARGE("Large", 1.2f),
    EXTRA_LARGE("Extra large", 1.4f),
    ;

    companion object {
        /** OpenDyslexic is a very wide font, so it tops out at Large to keep lines from wrapping word by word. */
        fun forFont(font: FontChoice, size: TextSize): TextSize =
            if (font == FontChoice.OPEN_DYSLEXIC && size == EXTRA_LARGE) LARGE else size
    }
}

/** Accent choices for the custom theme. Cue colors never change with it. */
enum class Accent(val title: String) { SAGE("Sage"), TEAL("Teal"), PERIWINKLE("Periwinkle"), LAVENDER("Lavender"), PEACH("Peach"), BUTTER("Butter") }

/** How cues reach you. Voice only keeps the screen still, with Stop always there. */
enum class CueVoice(val title: String, val detail: String) {
    SCREEN("Screen only", "Cues show on the screen"),
    SCREEN_AND_VOICE("Screen and voice", "Cues show and are spoken by an on-device voice"),
    VOICE_ONLY("Voice only", "Cues are spoken; the screen stays still. Good for low vision or screen-heavy days"),
}

/** The character on the home screen. */
enum class Companion(val title: String, val description: String) {
    PUP("Pup", "A friendly pup"),
    SPROUT("Sprout", "A round little sprout in overalls"),
    TRAVELER("Traveler", "A smiling traveler in a blue cloak"),
    NONE("None", "The logo, and no character"),
}

enum class CountBy(val title: String, val detail: String) {
    TAP("Tap the screen", "Best when the phone is in reach"),
    VOICE("Voice: say \"done\"", "Works across the room. Stays on this phone"),
}

@Serializable
data class Settings(
    val onboarded: Boolean = false,
    /** The privacy page has been shown once (at setup, or after an update for people set up before it). */
    val privacySeen: Boolean = false,
    val theme: ThemeChoice = ThemeChoice.DARK,
    val customAccent: Accent = Accent.LAVENDER,
    val customDark: Boolean = true,
    val font: FontChoice = FontChoice.ROUNDED,
    val textSize: TextSize = TextSize.STANDARD,
    /** Sound is off to start. Two separate switches. */
    val chime: Boolean = false,
    val affirmation: Boolean = false,
    val moveLevel: MoveLevel = MoveLevel.GENTLE,
    val game: Game = Game.COLORED_SHAPES,
    val gameOptions: GameOptions = GameOptions(),
    /** The exercise for each key, by slot. Always four, so changing the number of pairs keeps your picks. */
    val slotMoves: List<String> = SlotDefaults.moves,
    /** How many of each key's exercise to do per cue, by slot. Always four, like the exercises. */
    val slotReps: List<Int> = Reps.forSlots(emptyList()),
    /** The color of each pair, in order. Every color once; past six pairs they come round again. */
    val slotColors: List<KeyColor> = KeyColor.entries,
    /** Pairs shown before each round, and "Show the exercise" during it. */
    val pairHints: Boolean = true,
    /** New pairings each session ("Today, purple is C"). */
    val shufflePairs: Boolean = false,
    val repsChallenge: Boolean = false,
    val cueVoice: CueVoice = CueVoice.SCREEN,
    /** What sits inside a colored cue, for the games that can be played either way. */
    val cueLook: CueLook = CueLook.COLOR_AND_SHAPE,
    /** Okabe-Ito hues that stay apart for common color blindness. Shapes and patterns show either way, unless someone picks Just color. */
    val colorBlindPalette: Boolean = false,
    val position: Position = Position.ON_THE_MOVE,
    val countBy: CountBy = CountBy.TAP,
    /** Rest between cues, in seconds. One setting for every level and mode. */
    val paceSec: Int = Pace.DEFAULT_SEC,
    /** What brings the next cue: a tap, or a steady beat. */
    val cuesMove: CuesMove = CuesMove.WHEN_DONE,
    /** Seconds from cue to cue on a beat. */
    val beatSec: Int = Beat.DEFAULT_SEC,
    /** How long a round lasts on a beat. */
    val roundSec: Int = RoundLength.DEFAULT_SEC,
    /**
     * How many cues a session is: the last number picked under "How much today?", or the one a game came
     * with. Null is no set amount. A time picked for today goes first, and is not kept here.
     */
    val cues: Int? = null,
    /** A soft, low tick with each cue on a beat. Off to start. */
    val beatTick: Boolean = false,
    /** Games that ask "what were they, in order?" */
    val recallGames: Set<Game> = Game.entries.filter(Recall::onByDefault).toSet(),
    val name: String = "",
    val pronouns: String = "",
    /**
     * The character on Home, in place of the logo. Only ever someone's own choice. The name is new on
     * purpose: an earlier version saved a character for everyone, and that must not count as a choice.
     * (Spelled out: inside Settings, Companion would mean its own companion object.)
     */
    val homeCompanion: app.tandem.data.Companion = app.tandem.data.Companion.NONE,
    /** "More options" for each starting level. Kept in its own table, not in the settings text. */
    @kotlinx.serialization.Transient
    val levelOptions: Map<MoveLevel, LevelOptions> = LevelDefaults.all,
    /** "How do you move best?" Empty means not answered yet, which shows every move. */
    val moveAbilities: Set<MoveAbility> = emptySet(),
    /** Offer to save a game setup that isn't saved yet, on the way to the check-in. */
    val askToSaveGames: Boolean = true,
    /** The session screen is never brighter than this, in percent. 100 follows the phone. */
    val sessionBrightness: Int = app.tandem.core.session.BrightnessCap.NONE,
    /** Show a plain card behind the cue circle. */
    val cueAsCard: Boolean = false,
    /** Rest down to this heart rate, when a sensor is connected. Null is off, and there is never a suggested number. */
    val heartCeiling: Int? = null,
    /** "Protect my energy": very short sessions, and never an offer of more. Only ever someone's own choice. */
    val protectEnergy: Boolean = false,
    val protectMinutes: Int = ProtectEnergy.START_MINUTES,
    /** The day it went on, as text. */
    val protectSince: String? = null,
    val beforeProtect: BeforeProtect? = null,
) {
    /** The pairs in play. A game that can't have as many as were picked uses its most, and the pick is kept. */
    val pairs: Int get() = gameOptions.pairsFor(game, cueLook)

    /** The session as set up, before the day's check-in fits it to the day. */
    fun usualPlan(): app.tandem.core.session.SessionPlan = app.tandem.core.session.SessionPlan(
        game = game,
        repsChallenge = repsChallenge && game != Game.COUNT_RECALL && cuesMove == CuesMove.WHEN_DONE,
        pauseBetweenCuesSec = paceSec,
        pairs = pairs,
        beatSec = if (cuesMove == CuesMove.ON_A_BEAT) Beat.clamp(beatSec, game) else null,
        roundSec = roundSec,
        listLength = when (game) {
            Game.SEQUENCE -> gameOptions.sequenceLength
            Game.COUNT_RECALL -> gameOptions.recallLength
            else -> 0
        },
        recall = asksRecall(game),
        heartCeiling = heartCeiling,
    ).sized().let { if (protectEnergy) ProtectEnergy.plan(it, protectMinutes) else it }

    /**
     * Turns "Protect my energy" on or off. On starts someone seated, slower and without the reps
     * challenge, all of which can still be changed. Off puts back whatever they haven't changed since.
     */
    fun withProtect(on: Boolean, today: String): Settings {
        if (on == protectEnergy) return this
        if (on) return copy(
            protectEnergy = true, protectSince = today,
            beforeProtect = BeforeProtect(paceSec, beatSec, position, repsChallenge),
            paceSec = maxOf(paceSec, ProtectEnergy.PACE_SEC), beatSec = maxOf(beatSec, ProtectEnergy.BEAT_SEC),
            position = Position.SEATED, repsChallenge = false,
        )
        val b = beforeProtect ?: return copy(protectEnergy = false, protectSince = null)
        return copy(
            protectEnergy = false, protectSince = null, beforeProtect = null,
            paceSec = if (paceSec == maxOf(b.paceSec, ProtectEnergy.PACE_SEC)) b.paceSec else paceSec,
            beatSec = if (beatSec == maxOf(b.beatSec, ProtectEnergy.BEAT_SEC)) b.beatSec else beatSec,
            position = if (position == Position.SEATED) b.position else position,
            repsChallenge = repsChallenge || b.repsChallenge,
        )
    }

    /** While protecting, someone who is seated stays seated until they choose otherwise themselves. */
    private val staysSeated: Boolean get() = protectEnergy && position == Position.SEATED

    fun asksRecall(g: Game): Boolean = Recall.alwaysOn(g) || g in recallGames

    /** The options for the level in use. */
    val options: LevelOptions get() = levelOptions[moveLevel] ?: LevelDefaults.forLevel(moveLevel)

    /** Switch level; the position follows that level's seated choice, and jumps become steps if jumping is off. */
    fun withLevel(level: MoveLevel): Settings {
        val o = levelOptions[level] ?: LevelDefaults.forLevel(level)
        val seatedOnly = staysSeated || MoveFit.position(moveAbilities) == Position.SEATED
        return copy(
            moveLevel = level,
            position = if (seatedOnly) Position.SEATED else o.position,
            slotMoves = slotMoves.map { MoveFilter.forOptions(it, o) },
        )
    }

    /** Change one level's options. If it is the level in use, its position and key exercises follow. */
    fun withOptions(level: MoveLevel, o: LevelOptions): Settings {
        val next = copy(levelOptions = levelOptions + (level to o))
        return if (level == moveLevel) next.withLevel(level) else next
    }

    /**
     * Change how someone moves best. Keys still on the starting moves for the old answer move to
     * the starting moves for the new one; keys someone picked themselves are kept.
     */
    fun withAbilities(abilities: Set<MoveAbility>): Settings {
        val keepPicks = slotMoves != MoveFit.startingMoves(moveAbilities) && slotMoves != SlotDefaults.moves
        val moves = if (keepPicks) slotMoves else MoveFit.startingMoves(abilities).map { MoveFilter.forOptions(it, options) }
        val pos = if (staysSeated) Position.SEATED else MoveFit.position(abilities) ?: options.position
        return copy(moveAbilities = abilities, slotMoves = moves, position = pos)
    }
}

