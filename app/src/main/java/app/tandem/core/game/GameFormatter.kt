package app.tandem.core.game

/** What to draw. A colored face always carries a shape, pattern, letter or picture too. */
sealed interface Face {
    /**
     * A shape, or a rounded tile when [shape] is null; [label] sits inside (a letter).
     * [patternMark] adds the color's pattern under the letter, for games where the
     * color has to be told apart by itself (Rule Switch mixes colors and letters).
     */
    data class Glyph(val shape: KeyShape?, val color: KeyColor?, val label: String? = null, val patternMark: Boolean = false) : Face

    /** A pattern alone, on a neutral circle. */
    data class PatternOnly(val pattern: KeyPattern) : Face

    /**
     * A color with no shape. It carries its pattern, on a wide pill so it never looks like one of
     * the shapes, unless it is [plain]: just the color, for people who chose that.
     */
    data class Swatch(val color: KeyColor, val plain: Boolean = false) : Face

    /** A picture on its key's color. The key is named by the picture alone. */
    data class Picture(val picture: KeyPicture, val color: KeyColor) : Face

    /** Ink vs Word: a color word written on a different color. [plain] leaves out the color's pattern. */
    data class InkWord(val ink: KeyColor, val word: String, val plain: Boolean = false) : Face
}

data class GameDisplay(
    val faces: List<Face>,
    /** The key in words. Not shown on the cue screen: recalling it is part of the game. */
    val headline: String,
    /** Above the circle, for games that need a word of guidance, such as the rule in play. */
    val heading: String? = null,
    /** A small line over the heading, such as "Go to". */
    val headingLabel: String? = null,
    /** The quiet line under the circle. */
    val line: String = LINE_DONE,
    /** How many times. Shown as a number in the circle when more than once. */
    val reps: Int = 1,
    val spoken: String,
    /** The answer for this cue, spoken when cues are spoken and "Show the exercise" is tapped. */
    val reveal: String,
    /** Nothing to do for this cue but remember it, so there is no exercise to show. */
    val nothingToDo: Boolean = false,
    /** Nothing to tap: the cue moves on by itself after a short while. */
    val movesOnByItself: Boolean = false,
    /** Sequence: look first, then tap to hide the cues and start. */
    val memorizeFirst: Boolean = false,
    /** Read by screen readers in place of the circle: always the key's name. */
    val description: String,
) {
    companion object {
        const val LINE_DONE = "Tap the circle when you're done"
        const val LINE_GOT_IT = "Tap the circle when you've got it"
        const val LINE_HOLD = "Tap when you're done, or hold still on your hold cue"
    }
}

/**
 * One line of the pairs list. [label] is the key in words, for screen readers.
 * [partner] is the other half, for pairs that have to be remembered.
 */
data class PairLine(val face: Face, val label: String, val move: String, val partner: Face? = null)

data class PairsSheet(
    val title: String,
    /** Remember the Pair and Rule Switch: the pairings themselves, before the exercises. */
    val links: List<PairLine> = emptyList(),
    val lines: List<PairLine>,
    val note: String? = null,
)

object GameFormatter {

    /** Sequence: over the cues while you look, and over the empty steps after. */
    const val LOOK_FIRST = "Take your time to look"
    const val LISTEN_FIRST = "Take your time to listen"
    const val NOW_IN_ORDER = "Now do them in order"

    fun timesWord(reps: Int): String = when (reps) {
        1 -> "once"
        2 -> "two times"
        3 -> "three times"
        else -> "$reps times"
    }

    private fun Slot.shapeFace(plain: Boolean = false): Face = if (plain) Face.Swatch(color, plain = true) else Face.Glyph(shape, color)

    /** "Teal circle", or just "Teal" when no shape shows. */
    private fun Slot.shapeWords(plain: Boolean) = if (plain) color.word else coloredShape
    private fun Slot.letterFace() = Face.Glyph(null, color, letter)

    /** The words for a slot as this game shows it. */
    fun keyWords(game: Game, options: GameOptions, s: Slot, look: CueLook = CueLook.COLOR_AND_SHAPE): String = when (game) {
        Game.COLORED_LETTERS, Game.RULE_SWITCH -> s.coloredLetter
        Game.PATTERNS -> s.color.pattern.word.replaceFirstChar { it.uppercase() }
        Game.PICTURES -> s.picture.word
        Game.REMEMBER_PAIR -> when (options.direction) {
            PairDirection.BY_COLOR -> s.color.word
            PairDirection.BY_OTHER -> if (options.pairKind == PairKind.COLOR_LETTER) s.letter else s.shape.word.replaceFirstChar { it.uppercase() }
        }
        Game.INK_VS_WORD -> s.color.word
        Game.COUNT_RECALL -> "the whole list"
        else -> s.shapeWords(game.isJustColor(options, look))
    }

    /**
     * The half of a key its exercise belongs to. In Remember the Pair that is the half
     * you do not see, so every cue needs the recall step.
     */
    fun exerciseKeyWords(game: Game, options: GameOptions, s: Slot, look: CueLook = CueLook.COLOR_AND_SHAPE): String = when (game) {
        Game.REMEMBER_PAIR -> when (options.direction) {
            PairDirection.BY_COLOR -> if (options.pairKind == PairKind.COLOR_LETTER) s.letter else s.shape.word.replaceFirstChar { it.uppercase() }
            PairDirection.BY_OTHER -> s.color.word
        }
        else -> keyWords(game, options, s, look)
    }

    fun keyFace(game: Game, options: GameOptions, s: Slot, plain: Boolean = false): Face = when (game) {
        Game.COLORED_LETTERS -> s.letterFace()
        Game.RULE_SWITCH -> s.letterFace().copy(patternMark = true)
        Game.PATTERNS -> Face.PatternOnly(s.color.pattern)
        Game.PICTURES -> Face.Picture(s.picture, s.color)
        Game.REMEMBER_PAIR -> when (options.direction) {
            PairDirection.BY_COLOR -> Face.Swatch(s.color, plain)
            PairDirection.BY_OTHER -> if (options.pairKind == PairKind.COLOR_LETTER) Face.Glyph(null, null, s.letter) else Face.Glyph(s.shape, null)
        }
        Game.INK_VS_WORD -> Face.Swatch(s.color, plain)
        else -> s.shapeFace(plain)
    }

    /** A picture of the game for its saved tile. Different keys, so a row of tiles is easy to tell apart. */
    fun icon(game: Game, options: GameOptions, look: CueLook): Face {
        val slots = Slots.build(Slots.MAX_PAIRS)
        val s = slots[
            when (game) {
                Game.COLORED_LETTERS, Game.PATTERNS, Game.SEQUENCE -> 1
                Game.ONE_BACK, Game.REMEMBER_PAIR -> 2
                Game.PICTURES, Game.GO_HOLD -> 3
                else -> 0
            },
        ]
        val plain = game.isJustColor(options, look)
        if (game == Game.COUNT_RECALL) return Face.Glyph(null, null, CountItems.of(options.countKind).last().label)
        return if (game == Game.INK_VS_WORD) Face.InkWord(KeyColor.PINK, KeyColor.BLUE.word.uppercase(), plain) else keyFace(game, options, s, plain)
    }

    fun spotName(options: GameOptions, spot: Int, position: Position): String =
        if (position == Position.SEATED) "Reach ${SEATED_REACHES[spot % SEATED_REACHES.size]}"
        else options.namedSpots.getOrNull(spot) ?: "Spot ${spot + 1}"

    /**
     * @param moveNames the exercise for each slot, already in its seated form when seated.
     */
    fun display(
        cue: GameCue,
        game: Game,
        options: GameOptions,
        slots: List<Slot>,
        moveNames: List<String>,
        position: Position,
        /** The first cue of a round, when there is no earlier rule to be the same as. */
        firstCue: Boolean = false,
        look: CueLook = CueLook.COLOR_AND_SHAPE,
        /** Each exercise's own reps, by slot. A number on the cue stands in for them. */
        ownReps: List<Int> = emptyList(),
    ): GameDisplay {
        val plain = game.isJustColor(options, look)
        val seated = position == Position.SEATED
        val reps = cue.reps
        val repsSpoken = if (reps > 1) ", ${timesWord(reps)}" else ""
        fun move(i: Int) = moveNames.getOrElse(i) { "its move" }
        fun own(i: Int) = ownReps.getOrElse(i) { 1 }.let { if (reps == 1 && it > 1) ", ${Reps.words(it)}" else "" }
        fun answer() = cue.todo.joinToString(", then ") { move(it) + own(it) } + if (reps > 1) ", ${timesWord(reps)}" else ""
        // Count and Recall shows numbers or letters, which are not keys.
        val first by lazy { slots[cue.shown.first()] }

        return when (game) {
            Game.COLORS, Game.COLORED_SHAPES, Game.COLORED_LETTERS, Game.PICTURES, Game.PATTERNS, Game.GO_HOLD -> {
                val words = keyWords(game, options, first, look)
                GameDisplay(
                    faces = listOf(keyFace(game, options, first, plain)),
                    headline = words + if (reps > 1) " $reps" else "",
                    line = if (game == Game.GO_HOLD) GameDisplay.LINE_HOLD else GameDisplay.LINE_DONE,
                    reps = reps,
                    spoken = words + repsSpoken,
                    reveal = if (cue.hold) "$words is your hold cue: stay still" else "$words: ${answer()}",
                    movesOnByItself = cue.hold,
                    description = describe(game, options, first, plain) + repsSpoken,
                )
            }
            Game.REMEMBER_PAIR -> {
                val words = keyWords(game, options, first)
                val other = when (options.direction) {
                    PairDirection.BY_COLOR -> if (options.pairKind == PairKind.COLOR_LETTER) "letter" else "shape"
                    PairDirection.BY_OTHER -> "color"
                }
                val partner = when (options.direction) {
                    PairDirection.BY_COLOR -> if (options.pairKind == PairKind.COLOR_LETTER) first.letter else first.shape.word
                    PairDirection.BY_OTHER -> first.color.word
                }
                GameDisplay(
                    faces = listOf(keyFace(game, options, first, plain)),
                    headline = words + if (reps > 1) " $reps" else "",
                    heading = "Which $other goes with it?",
                    reps = reps,
                    spoken = words + repsSpoken,
                    reveal = "$words goes with $partner: ${answer()}",
                    description = describe(game, options, first, plain) + repsSpoken,
                )
            }
            Game.SEQUENCE -> {
                val items = cue.shown.map { slots[it] }
                val words = items.joinToString(", ") { it.shapeWords(plain) }
                GameDisplay(
                    faces = items.map { it.shapeFace(plain) },
                    headline = words,
                    heading = LOOK_FIRST,
                    spoken = items.joinToString(", then ") { it.shapeWords(plain) },
                    reveal = "${items.joinToString(", then ") { it.shapeWords(plain) }}: ${answer()}",
                    memorizeFirst = true,
                    description = items.joinToString(", then ") { describe(game, options, it, plain) },
                )
            }
            Game.ONE_BACK -> {
                val words = first.shapeWords(plain)
                val nothingYet = cue.todo.isEmpty()
                GameDisplay(
                    faces = listOf(first.shapeFace(plain)),
                    headline = words + if (reps > 1) " $reps" else "",
                    heading = if (nothingYet) "Just remember this one" else if (options.back == 2) "Do the one from two before" else "Do the one before",
                    line = if (nothingYet) GameDisplay.LINE_GOT_IT else GameDisplay.LINE_DONE,
                    nothingToDo = nothingYet,
                    reps = reps,
                    spoken = words + repsSpoken,
                    reveal = if (nothingYet) "Nothing to do yet: just remember $words" else {
                        "${if (options.back == 2) "Two before was" else "The one before was"} ${slots[cue.todo.first()].shapeWords(plain)}: ${answer()}"
                    },
                    description = describe(game, options, first, plain) + repsSpoken,
                )
            }
            Game.COUNT_RECALL -> {
                val item = CountItems.of(options.countKind)[cue.shown.first()]
                GameDisplay(
                    faces = listOf(Face.Glyph(null, null, item.label)),
                    headline = item.word,
                    heading = move(0),
                    headingLabel = "Keep going",
                    line = GameDisplay.LINE_GOT_IT,
                    spoken = item.word,
                    reveal = "Keep going with ${move(0)}. The list comes at the end",
                    description = item.word,
                )
            }
            Game.RULE_SWITCH -> {
                val colorSlot = slots[cue.shown[0]]
                val letterSlot = slots[cue.shown[1]]
                val rule = cue.rule ?: Rule.COLOR
                val words = "${colorSlot.color.word} ${letterSlot.letter}"
                GameDisplay(
                    faces = listOf(Face.Glyph(null, colorSlot.color, letterSlot.letter, patternMark = true)),
                    headline = words + if (reps > 1) " $reps" else "",
                    heading = rule.banner,
                    headingLabel = if (firstCue) "Your rule" else if (cue.ruleChanged) "New rule" else "Same rule",
                    reps = reps,
                    spoken = (if (cue.ruleChanged || cue.rule != null) "${rule.banner}. " else "") + words + repsSpoken,
                    reveal = "${rule.banner}: ${if (rule == Rule.COLOR) colorSlot.color.word else letterSlot.letter}, ${answer()}",
                    description = "Letter ${letterSlot.letter} on ${colorSlot.color.withPattern}" + repsSpoken,
                )
            }
            Game.INK_VS_WORD -> {
                val ink = slots[cue.shown[0]]
                val word = slots[cue.shown[1]]
                GameDisplay(
                    faces = listOf(Face.InkWord(ink.color, word.color.word.uppercase(), plain)),
                    headline = "Follow the color you see",
                    heading = "Follow the color, not the word",
                    reps = reps,
                    spoken = "Follow the color you see" + repsSpoken,
                    reveal = "The color is ${ink.color.word}: ${answer()}",
                    description = "The word ${word.color.word} on ${if (plain) ink.color.word else ink.color.withPattern}" + repsSpoken,
                )
            }
            Game.GAME_ROOM -> {
                val spot = spotName(options, cue.spot ?: 0, position)
                val words = first.shapeWords(plain)
                GameDisplay(
                    faces = listOf(first.shapeFace(plain)),
                    headline = "$spot · $words" + if (reps > 1) " $reps" else "",
                    heading = spot,
                    headingLabel = if (seated) "In your seat" else "Go to",
                    reps = reps,
                    spoken = "$spot. $words$repsSpoken",
                    reveal = "$spot, $words: ${answer()}",
                    description = "$spot, ${describe(game, options, first, plain)}$repsSpoken",
                )
            }
        }
    }

    private fun describe(game: Game, options: GameOptions, s: Slot, plain: Boolean): String = when (game) {
        Game.COLORED_LETTERS -> "${s.color.word} letter ${s.letter}"
        Game.PATTERNS -> "Pattern: ${s.color.pattern.word}"
        Game.PICTURES -> "Picture: ${s.picture.word}"
        Game.REMEMBER_PAIR -> when (options.direction) {
            PairDirection.BY_COLOR -> "Color: ${if (plain) s.color.word else s.color.withPattern}"
            PairDirection.BY_OTHER -> if (options.pairKind == PairKind.COLOR_LETTER) "Letter ${s.letter}" else "Shape: ${s.shape.word}"
        }
        else -> if (plain) s.color.word else "${s.color.word} ${s.shape.word}, ${s.color.pattern.word} pattern"
    }

    /** The pairs list shown before each round, in setup, and behind "Show my pairs". */
    fun pairs(
        game: Game,
        options: GameOptions,
        slots: List<Slot>,
        moveNames: List<String>,
        position: Position,
        look: CueLook = CueLook.COLOR_AND_SHAPE,
    ): PairsSheet {
        val plain = game.isJustColor(options, look)
        fun move(i: Int) = moveNames.getOrElse(i) { "Pick a move" }
        return when (game) {
            Game.REMEMBER_PAIR -> {
                val letters = options.pairKind == PairKind.COLOR_LETTER
                val links = slots.map { s ->
                    val half = if (letters) s.letter else s.shape.word.replaceFirstChar { it.uppercase() }
                    PairLine(
                        if (letters) Face.Glyph(null, null, s.letter) else Face.Glyph(s.shape, null),
                        "$half goes with ${s.color.word}",
                        "",
                        partner = Face.Swatch(s.color, plain),
                    )
                }
                // Exercises go with the half you do not see.
                val lines = slots.map { s ->
                    when (options.direction) {
                        PairDirection.BY_OTHER -> PairLine(Face.Swatch(s.color), s.color.withPattern, move(s.index))
                        PairDirection.BY_COLOR -> PairLine(
                            if (letters) Face.Glyph(null, null, s.letter) else Face.Glyph(s.shape, null),
                            if (letters) s.letter else s.shape.word.replaceFirstChar { it.uppercase() },
                            move(s.index),
                        )
                    }
                }
                PairsSheet("Today's pairs", links, lines)
            }
            Game.COUNT_RECALL -> PairsSheet(
                "Your move",
                lines = listOf(
                    PairLine(
                        Face.Glyph(null, null, CountItems.of(options.countKind).last().label),
                        when (options.countKind) {
                            CountKind.NUMBERS -> "Every number"
                            CountKind.LETTERS -> "Every letter"
                            CountKind.BOTH -> "Every number and letter"
                        },
                        move(0),
                    ),
                ),
                note = "Keep this one move going the whole time. After every ${options.recallLength}, you'll be asked what they were.",
            )
            Game.RULE_SWITCH -> PairsSheet(
                "Your pairs",
                lines = slots.map { s -> PairLine(Face.Glyph(null, s.color, s.letter, patternMark = true), "${s.color.word} or ${s.letter}", move(s.index)) },
                note = "Follow the color: use the color's exercise. Follow the letter: use the letter's.",
            )
            Game.GO_HOLD -> {
                val hold = GameCueGenerator.holdSlot(slots.size)
                PairsSheet(
                    "Your pairs",
                    lines = slots.map { s ->
                        PairLine(s.shapeFace(plain), s.shapeWords(plain), if (s.index == hold) "Hold still" else move(s.index))
                    },
                )
            }
            Game.GAME_ROOM -> PairsSheet(
                "Your pairs",
                lines = slots.map { s -> PairLine(s.shapeFace(plain), s.shapeWords(plain), move(s.index)) },
                note = (if (position == Position.SEATED) "Reaches: " else "Spots: ") +
                    (0 until options.spotCount).joinToString(", ") { spotName(options, it, position) },
            )
            Game.INK_VS_WORD -> PairsSheet(
                "Your pairs",
                lines = slots.map { s -> PairLine(Face.Swatch(s.color, plain), if (plain) s.color.word else s.color.withPattern, move(s.index)) },
                note = "Follow the color you see, not the word written on it.",
            )
            else -> PairsSheet(
                "Your pairs",
                lines = slots.map { s -> PairLine(keyFace(game, options, s, plain), keyWords(game, options, s, look), move(s.index)) },
            )
        }
    }
}
