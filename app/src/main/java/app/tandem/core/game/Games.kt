package app.tandem.core.game

import kotlin.random.Random

/** Games are grouped by what they train, never ranked from easy to hard. */
enum class GameGroup(val title: String, /** What these games ask of you, in plain words. */ val detail: String) {
    SPOTTING("Spotting", "See a cue, do its exercise. Challenges your attention."),
    REMEMBERING("Remembering", "Hold something in mind before you move. Challenges your memory."),
    SWITCHING("Switching and holding back", "Change what you follow, or stop yourself from moving. Challenges flexible thinking and self-control."),
    PLACES("Finding a place", "Go to a spot, then do the exercise there. Challenges you to think about where and what at once."),
}

/**
 * How much a game asks of you. Never shown. Only used to offer a lighter game
 * on a low-energy or foggy day.
 */
enum class Load { LIGHT, MEDIUM, MORE }

enum class Game(
    val title: String,
    val group: GameGroup,
    /** How it is played. */
    val detail: String,
    /** What it challenges. Finishes the sentence "Challenges you to ...". */
    val challenge: String,
    val load: Load,
    /** Ink vs Word needs the screen: the clue is what you see. */
    val canBeVoiceOnly: Boolean = true,
) {
    COLORS(
        "Colors", GameGroup.SPOTTING,
        "Do the exercise that goes with the color. Just a colored circle, with no shape.",
        "match a color to its exercise, with nothing else to go on", Load.LIGHT,
    ),
    COLORED_SHAPES(
        "Colored Shapes", GameGroup.SPOTTING,
        "Do the exercise that goes with the colored shape.",
        "match a color and shape to its exercise", Load.LIGHT,
    ),
    COLORED_LETTERS(
        "Colored Letters", GameGroup.SPOTTING,
        "Do the exercise that goes with the colored letter.",
        "match a letter to its exercise", Load.LIGHT,
    ),
    PATTERNS(
        "Patterns", GameGroup.SPOTTING,
        "Do the exercise that goes with the pattern. No color needed.",
        "match a pattern to its exercise, without color to help", Load.LIGHT,
    ),
    PICTURES(
        "Pictures", GameGroup.SPOTTING,
        "Do the exercise that goes with the picture. Good when letters are hard.",
        "match a picture to its exercise, with nothing to read", Load.LIGHT,
    ),
    REMEMBER_PAIR(
        "Remember the Pair", GameGroup.REMEMBERING,
        "You see one half of a pair. Recall the other half, then do its exercise.",
        "recall what isn't shown before you move", Load.MEDIUM,
    ),
    SEQUENCE(
        "Sequence", GameGroup.REMEMBERING,
        "See a few cues, then do them in order from memory.",
        "keep several cues in mind, in order, while you move", Load.MORE,
    ),
    ONE_BACK(
        "One Back", GameGroup.REMEMBERING,
        "Do the exercise for the cue before this one.",
        "do one cue while remembering the next", Load.MORE,
    ),
    COUNT_RECALL(
        "Count and Recall", GameGroup.REMEMBERING,
        "Keep one move going while numbers or letters go by. Then say them back in order.",
        "hold a list in mind while your body stays busy", Load.MEDIUM,
    ),
    RULE_SWITCH(
        "Rule Switch", GameGroup.SWITCHING,
        "Follow the color or the letter. The words above the circle say which, and the rule flips now and then.",
        "keep track of the rule, and switch when it flips", Load.MEDIUM,
    ),
    GO_HOLD(
        "Go / Hold", GameGroup.SWITCHING,
        "Move on every cue except your hold cue. On that one, stay still.",
        "stop yourself from moving when the hold cue shows", Load.MEDIUM,
    ),
    INK_VS_WORD(
        "Ink vs Word", GameGroup.SWITCHING,
        "A color word sits on a different color. Follow the color you see, not the word.",
        "ignore the word you read and go by the color", Load.MORE,
        canBeVoiceOnly = false,
    ),
    GAME_ROOM(
        "Game Room", GameGroup.PLACES,
        "Roll or walk to a spot in the room, then do the exercise there.",
        "remember where to go and what to do when you get there", Load.MORE,
    ),
    ;

    /** A lighter game to offer on a hard day, or null if this one is already light. */
    fun lighter(): Game? = when (load) {
        Load.LIGHT -> null
        else -> when (this) {
            REMEMBER_PAIR, RULE_SWITCH, INK_VS_WORD, COUNT_RECALL -> COLORED_LETTERS
            else -> COLORED_SHAPES
        }
    }
}

/** What sits inside a colored cue. Just color is only ever someone's own choice. */
enum class CueLook(val title: String, val detail: String) {
    COLOR_AND_SHAPE("Color and shape", "Adds a shape, letter or picture inside the color."),
    JUST_COLOR("Just color", "A plain colored circle."),
}

/**
 * Whether Just color can be picked for this game. Patterns, Pictures and Rule Switch can't be
 * played on color alone. Colored Shapes and Colored Letters would turn into Colors, which is
 * its own game. Remember the Pair needs the color to be the half you see.
 */
fun Game.canBeJustColor(options: GameOptions): Boolean = when (this) {
    Game.SEQUENCE, Game.ONE_BACK, Game.GO_HOLD, Game.INK_VS_WORD, Game.GAME_ROOM -> true
    Game.REMEMBER_PAIR -> options.direction == PairDirection.BY_COLOR
    else -> false
}

/** Whether this game's cues are plain colors right now. */
fun Game.isJustColor(options: GameOptions, look: CueLook): Boolean =
    this == Game.COLORS || (look == CueLook.JUST_COLOR && canBeJustColor(options))

/**
 * The most pairs this game can have. A game that goes by color, pattern or shape alone stops at
 * as many as are easy to tell apart. The others have letters, pictures, or a color and shape together.
 */
fun Game.maxPairs(options: GameOptions, look: CueLook): Int = when (this) {
    Game.PATTERNS, Game.REMEMBER_PAIR, Game.RULE_SWITCH, Game.INK_VS_WORD -> Slots.MAX_ALONE
    else -> if (isJustColor(options, look)) Slots.MAX_ALONE else Slots.MAX_PAIRS
}

/** The pairs to play with: the number picked, or as many as this game can have. */
fun GameOptions.pairsFor(game: Game, look: CueLook): Int = pairs.coerceIn(Slots.MIN_PAIRS, game.maxPairs(this, look))

/** Remember the Pair: what is paired. */
enum class PairKind(val title: String) {
    COLOR_LETTER("Color and letter"),
    COLOR_SHAPE("Color and shape"),
}

/** Remember the Pair: which half you see. The exercise always goes with the other half. */
enum class PairDirection {
    /** You see the color; the exercise goes with its letter or shape. */
    BY_COLOR,

    /** You see the letter or shape; the exercise goes with its color. */
    BY_OTHER,
}

enum class Rule(val banner: String) {
    COLOR("Follow the color"),
    LETTER("Follow the letter"),
}

/** Dials that only mean something inside one game. Pace and rest are set elsewhere, for everything. */
@kotlinx.serialization.Serializable
data class GameOptions(
    val pairs: Int = 3,
    val pairKind: PairKind = PairKind.COLOR_LETTER,
    val direction: PairDirection = PairDirection.BY_COLOR,
    val sequenceLength: Int = 3,
    val flipEvery: Int = 3,
    /** One Back: how many cues ago. */
    val back: Int = 1,
    /** Count and Recall. */
    val countKind: CountKind = CountKind.NUMBERS,
    val recallLength: Int = 3,
    /** Game Room spots, named by the person. */
    val spots: List<String> = emptyList(),
) {
    /** The spots with a name. Blank ones are still being typed. */
    val namedSpots: List<String> get() = spots.map { it.trim() }.filter { it.isNotEmpty() }

    /** Spots in play: the named ones, or three reaches when fewer than two are named (seated). */
    val spotCount: Int get() = if (namedSpots.size >= SPOTS.first) namedSpots.size.coerceAtMost(SPOTS.last) else 3

    companion object {
        val SEQUENCE_LENGTHS = 2..7
        val RECALL_LENGTHS = 3..7
        val HOW_FAR_BACK = 1..2
        val FLIP_EVERY = 2..4
        val SPOTS = 2..4
        const val SPOT_NAME_MAX = 24
    }
}

/** Reaches used for Game Room when seated: the spots come to you. */
val SEATED_REACHES = listOf("left", "right", "front", "up")

/**
 * One cue. [shown] is what appears; [todo] is which slots' exercises to do, in order.
 * An empty [todo] means there is nothing to do: a hold cue, or the first One Back cue.
 */
data class GameCue(
    val shown: List<Int>,
    val todo: List<Int>,
    val reps: Int = 1,
    /** Go / Hold: stay still. */
    val hold: Boolean = false,
    val rule: Rule? = null,
    val ruleChanged: Boolean = false,
    /** Game Room: which spot. */
    val spot: Int? = null,
    /** What showed just before this cue, for Two Back. */
    val before: Int? = null,
) {
    init {
        require(reps in 1..MAX_REPS) { "reps must be 1..$MAX_REPS" }
        require(shown.isNotEmpty()) { "a cue shows something" }
    }

    /** How many taps or "done"s the cue needs. */
    val needed: Int get() = todo.size * reps

    companion object {
        const val MAX_REPS = 3

        /** About one cue in four is a hold cue, and never two in a row. */
        const val HOLD_SHARE = 0.25
    }
}

/**
 * Picks the next cue for a game. Never the same key twice in a row when more
 * than one is in play, so every cue is a real change.
 */
class GameCueGenerator(private val random: Random = Random.Default) {

    fun next(
        game: Game,
        options: GameOptions,
        pairs: Int,
        repsChallenge: Boolean,
        maxReps: Int,
        previous: GameCue?,
        /** 1-based position in the round. */
        indexInRound: Int,
    ): GameCue {
        val n = pairs.coerceIn(Slots.MIN_PAIRS, Slots.MAX_PAIRS)
        val all = (0 until n).toList()
        val cap = maxReps.coerceIn(1, GameCue.MAX_REPS)
        fun reps() = if (repsChallenge && cap > 1) random.nextInt(1, cap + 1) else 1
        fun pick(from: List<Int>, avoid: Int?): Int {
            val choices = if (from.size > 1 && avoid != null) from.filter { it != avoid } else from
            return choices[random.nextInt(choices.size)]
        }
        val last = previous?.shown?.firstOrNull()

        return when (game) {
            Game.COLORS, Game.COLORED_SHAPES, Game.COLORED_LETTERS, Game.PATTERNS, Game.PICTURES, Game.REMEMBER_PAIR -> {
                val s = pick(all, last)
                GameCue(listOf(s), listOf(s), reps())
            }
            Game.SEQUENCE -> {
                val length = options.sequenceLength.coerceIn(GameOptions.SEQUENCE_LENGTHS)
                val seq = mutableListOf<Int>()
                repeat(length) { seq += pick(all, seq.lastOrNull() ?: previous?.shown?.lastOrNull()) }
                GameCue(seq, seq.toList(), 1)
            }
            Game.ONE_BACK -> {
                val s = pick(all, last)
                val back = options.back.coerceIn(GameOptions.HOW_FAR_BACK)
                val before = previous?.shown?.first()?.takeIf { indexInRound > 1 }
                // Two Back looks past the last cue to the one before it.
                val due = if (back == 1) before else previous?.before?.takeIf { indexInRound > 2 }
                if (due == null) GameCue(listOf(s), emptyList(), before = before) else GameCue(listOf(s), listOf(due), reps(), before = before)
            }
            Game.COUNT_RECALL -> {
                // One move is kept going throughout, so every cue is only something to remember.
                GameCue(listOf(pick(CountItems.of(options.countKind).indices.toList(), last)), listOf(0))
            }
            Game.RULE_SWITCH -> {
                val every = options.flipEvery.coerceIn(GameOptions.FLIP_EVERY)
                val prevRule = previous?.rule
                val rule = when {
                    prevRule == null || indexInRound <= 1 -> Rule.entries[random.nextInt(2)]
                    (indexInRound - 1) % every == 0 -> if (prevRule == Rule.COLOR) Rule.LETTER else Rule.COLOR
                    else -> prevRule
                }
                val colorSlot = pick(all, last)
                val letterSlot = pick(all.filter { it != colorSlot }, null)
                val todo = if (rule == Rule.COLOR) colorSlot else letterSlot
                GameCue(
                    shown = listOf(colorSlot, letterSlot),
                    todo = listOf(todo),
                    reps = reps(),
                    rule = rule,
                    ruleChanged = prevRule != null && indexInRound > 1 && rule != prevRule,
                )
            }
            Game.GO_HOLD -> {
                val holdSlot = holdSlot(n)
                val goSlots = all.filter { it != holdSlot }
                val canHold = previous?.hold != true && indexInRound > 1
                if (canHold && random.nextDouble() < GameCue.HOLD_SHARE) {
                    GameCue(listOf(holdSlot), emptyList(), hold = true)
                } else {
                    val s = pick(goSlots, last)
                    GameCue(listOf(s), listOf(s), reps())
                }
            }
            Game.INK_VS_WORD -> {
                // shown = [ink, word]; you follow the ink.
                val ink = pick(all, last)
                val word = pick(all.filter { it != ink }, null)
                GameCue(listOf(ink, word), listOf(ink), reps())
            }
            Game.GAME_ROOM -> {
                val s = pick(all, last)
                val spot = pick((0 until options.spotCount).toList(), previous?.spot)
                GameCue(listOf(s), listOf(s), reps(), spot = spot)
            }
        }
    }

    companion object {
        /** Go / Hold: the last key in play is the hold cue. */
        fun holdSlot(pairs: Int): Int = pairs.coerceIn(Slots.MIN_PAIRS, Slots.MAX_PAIRS) - 1
    }
}
