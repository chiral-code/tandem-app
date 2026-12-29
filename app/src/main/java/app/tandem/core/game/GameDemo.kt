package app.tandem.core.game

/** What the little phone in an example shows. */
sealed interface DemoScreen {
    /** One cue, as the session shows it, with a word or two above it for games that have them. */
    data class Cue(val face: Face, val heading: String? = null) : DemoScreen

    /** Sequence: a few cues to look at first. */
    data class Several(val faces: List<Face>) : DemoScreen

    /** Sequence: the cues are hidden, and ticked off as they are done. */
    data class Hidden(val total: Int, val done: Int) : DemoScreen

    /** Count and Recall: the list has gone by, and now it is asked for. */
    data object Asking : DemoScreen
}

/** What the person in an example does with their body. */
enum class DemoMove { STILL, MARCH, SIDE_STEP, REACH, TRAVEL, REACH_ACROSS }

/** What sits in the bubble beside the person: what they hold in mind, and the exercise it leads to. */
data class DemoThought(
    val faces: List<Face>,
    val leadsTo: DemoMove? = null,
    /** Room kept for a list that is still growing. */
    val places: Int = faces.size,
    /** Said out loud, instead of thought. */
    val spoken: Boolean = false,
)

/** One still moment of an example. Moments fade into each other. */
data class DemoBeat(
    val ms: Int,
    val screen: DemoScreen,
    val move: DemoMove = DemoMove.STILL,
    val thought: DemoThought? = null,
    /** Game Room: the person is at the spot. */
    val atSpot: Boolean = false,
)

/** One step of an example: a line under the picture, and what a screen reader says instead of the picture. */
data class DemoStep(val caption: String, val spoken: String, val beats: List<DemoBeat>, /** The beat that stands for it in a still picture. */ val still: Int = 0) {
    constructor(caption: String, spoken: String, beat: DemoBeat) : this(caption, spoken, listOf(beat))
}

/**
 * One round of a game, acted out: the cue, what you hold in mind, then the exercise. It is an example, so it
 * uses the game's usual choices and three simple exercises, whatever the person has picked for themselves.
 */
data class GameDemo(val game: Game, val steps: List<DemoStep>, /** Game Room: a place to go to. */ val hasSpot: Boolean = false) {

    val beats: List<DemoBeat> = steps.flatMap { it.beats }
    private val starts: List<Int> = beats.runningFold(0) { at, b -> at + b.ms }
    val totalMs: Int = starts.last()

    /** Which beat is on at [ms] into the loop. */
    fun beatAt(ms: Int): Int = (starts.indexOfLast { it <= ms.mod(totalMs) }).coerceAtMost(beats.lastIndex)

    /** How far into its own beat [ms] is. */
    fun intoBeat(ms: Int): Int = ms.mod(totalMs) - starts[beatAt(ms)]

    fun stepOf(beat: Int): Int {
        var left = beat
        steps.forEachIndexed { i, s -> if (left < s.beats.size) return i else left -= s.beats.size }
        return steps.lastIndex
    }

    fun before(beat: Int): Int = (beat - 1).mod(beats.size)

    /** How long the move in [beat] was already going when the beat began, so a move that carries on never restarts. */
    fun movedBefore(beat: Int): Int {
        var at = beat
        var ms = 0
        while (at > 0 && beats[at - 1].move == beats[at].move) ms += beats[--at].ms
        return ms
    }

    /** A moment that shows a step best as a still picture: every fade is over, and the move is at its fullest. */
    fun stillMs(step: Int): Int {
        val beat = steps.take(step).sumOf { it.beats.size } + steps[step].still
        val slow = beats[beat].move == DemoMove.TRAVEL || beats[beat].move == DemoMove.REACH_ACROSS
        return starts[beat] + if (slow) beats[beat].ms / 2 else STILL_AT
    }

    /** Everything the example shows, in words. */
    val spoken: String
        get() = "Example of ${game.title}, in ${steps.size} steps. " + steps.mapIndexed { i, s -> "Step ${i + 1}. ${s.spoken}" }.joinToString(" ")

    companion object {
        /** How long one moment takes to fade into the next. As slow as the quickest cue fade, or slower. */
        const val FADE_MS = 450

        /** One full go of a move: one side, then the other. */
        const val MOVE_MS = 1_800

        /** The first side of a move is at its fullest here, and the fade is over. */
        const val STILL_AT = MOVE_MS / 4

        private const val STEP = 2_000

        private val slots = Slots.build(3)
        private val purple = slots[0]
        private val blue = slots[1]
        private val yellow = slots[2]

        private fun Slot.shape(): Face = Face.Glyph(shape, color)
        private fun Slot.lettered(): Face = Face.Glyph(null, color, letter)
        private fun Slot.letterAlone(): Face = Face.Glyph(null, null, letter)
        private fun Slot.plain(): Face = Face.Swatch(color, plain = true)
        private fun digit(n: Int): Face = Face.Glyph(null, null, "$n")

        private fun name(m: DemoMove) = when (m) {
            DemoMove.MARCH -> "marching"
            DemoMove.SIDE_STEP -> "side steps"
            else -> "arm reaches"
        }

        /** The Spotting games all go the same way: see it, recall its exercise, do it. */
        private fun spotting(game: Game, face: Face, caption: String, spoken: String, move: DemoMove): GameDemo {
            val cue = DemoScreen.Cue(face)
            val pair = DemoThought(listOf(face), move)
            return GameDemo(
                game,
                listOf(
                    DemoStep(caption, spoken, DemoBeat(STEP, cue)),
                    DemoStep("You recall its exercise.", "The person recalls the exercise that goes with it: ${name(move)}.", DemoBeat(STEP, cue, thought = pair)),
                    DemoStep("You do it: ${name(move)}.", "They do it: ${name(move)}.", DemoBeat(STEP, cue, move, pair)),
                ),
            )
        }

        fun of(game: Game, position: Position = Position.ON_THE_MOVE): GameDemo = when (game) {
            Game.COLORS -> spotting(game, purple.plain(), "A color shows: purple.", "The phone shows a plain purple circle.", DemoMove.MARCH)
            Game.COLORED_SHAPES -> spotting(game, purple.shape(), "A purple circle shows.", "The phone shows a purple circle.", DemoMove.MARCH)
            Game.COLORED_LETTERS -> spotting(game, blue.lettered(), "A blue B shows.", "The phone shows the letter B on blue.", DemoMove.SIDE_STEP)
            Game.PATTERNS -> spotting(game, Face.PatternOnly(yellow.color.pattern), "A pattern shows: dots.", "The phone shows a pattern of dots, with no color.", DemoMove.REACH)
            Game.PICTURES -> spotting(game, Face.Picture(blue.picture, blue.color), "A picture shows: a boat.", "The phone shows a picture of a boat.", DemoMove.SIDE_STEP)

            Game.REMEMBER_PAIR -> {
                val cue = DemoScreen.Cue(purple.plain())
                GameDemo(
                    game,
                    listOf(
                        DemoStep("You see half of a pair: purple.", "The phone shows half of a pair: the color purple.", DemoBeat(STEP, cue)),
                        DemoStep(
                            "You recall the other half: A.", "The person recalls the other half. Purple goes with the letter A.",
                            DemoBeat(STEP, cue, thought = DemoThought(listOf(purple.plain(), purple.letterAlone()))),
                        ),
                        DemoStep(
                            "You do A's exercise: marching.", "They do the exercise that goes with A: marching.",
                            DemoBeat(STEP, cue, DemoMove.MARCH, DemoThought(listOf(purple.letterAlone()), DemoMove.MARCH)),
                        ),
                    ),
                )
            }

            Game.SEQUENCE -> {
                val order = listOf(purple to DemoMove.MARCH, blue to DemoMove.SIDE_STEP, yellow to DemoMove.REACH)
                val faces = order.map { it.first.shape() }
                val list = DemoThought(faces)
                GameDemo(
                    game,
                    listOf(
                        DemoStep(
                            "A few cues show. Look first.", "The phone shows three cues: purple circle, blue square, yellow triangle. The person just looks.",
                            DemoBeat(1_700, DemoScreen.Several(faces)),
                        ),
                        DemoStep(
                            "They hide. Keep them in mind.", "The cues are hidden. The person keeps all three in mind, in order.",
                            DemoBeat(1_600, DemoScreen.Hidden(3, 0), thought = list),
                        ),
                        DemoStep(
                            "You do them in order.", "They do the exercises in order: marching, then side steps, then arm reaches.",
                            order.mapIndexed { i, (slot, move) -> DemoBeat(900, DemoScreen.Hidden(3, i), move, DemoThought(listOf(slot.shape()), move)) },
                        ),
                    ),
                )
            }

            Game.ONE_BACK -> {
                val held = DemoThought(listOf(purple.shape()))
                GameDemo(
                    game,
                    listOf(
                        DemoStep(
                            "A purple circle. Just remember it.", "The phone shows a purple circle. The person stays still and remembers it.",
                            DemoBeat(STEP, DemoScreen.Cue(purple.shape()), thought = held),
                        ),
                        DemoStep(
                            "Next, a blue square shows.", "The phone now shows a blue square. The person still has the purple circle in mind.",
                            DemoBeat(1_600, DemoScreen.Cue(blue.shape()), thought = held),
                        ),
                        DemoStep(
                            "You do the one before: the circle.", "They do the exercise for the cue before, the purple circle: marching. The blue square will be next.",
                            DemoBeat(2_400, DemoScreen.Cue(blue.shape()), DemoMove.MARCH, DemoThought(listOf(purple.shape()), DemoMove.MARCH)),
                        ),
                    ),
                )
            }

            Game.COUNT_RECALL -> {
                val (a, b, c) = listOf(digit(4), digit(7), digit(2))
                GameDemo(
                    game,
                    listOf(
                        DemoStep(
                            "Start one move. Keep it going.", "The person starts marching and keeps going. The phone shows the number 4.",
                            DemoBeat(1_600, DemoScreen.Cue(a), DemoMove.MARCH, DemoThought(listOf(a), places = 3)),
                        ),
                        DemoStep(
                            "Numbers go by. Remember them.", "The numbers 7 and 2 go by. The person keeps marching and remembers all three.",
                            listOf(
                                DemoBeat(1_200, DemoScreen.Cue(b), DemoMove.MARCH, DemoThought(listOf(a, b), places = 3)),
                                DemoBeat(1_200, DemoScreen.Cue(c), DemoMove.MARCH, DemoThought(listOf(a, b, c))),
                            ),
                            still = 1,
                        ),
                        DemoStep(
                            "Say them back: 4, 7, 2.", "The phone asks for the list. They say it back in order: 4, 7, 2.",
                            DemoBeat(STEP, DemoScreen.Asking, thought = DemoThought(listOf(a, b, c), spoken = true)),
                        ),
                    ),
                )
            }

            Game.RULE_SWITCH -> {
                // Purple carries B here, so the color and the letter lead to different exercises.
                val face = Face.Glyph(null, purple.color, blue.letter, patternMark = true)
                GameDemo(
                    game,
                    listOf(
                        DemoStep(
                            "Rule: color. Purple means march.", "The rule is: follow the color. The phone shows the letter B on purple. Purple means marching, so the person marches.",
                            DemoBeat(STEP, DemoScreen.Cue(face, "Color"), DemoMove.MARCH, DemoThought(listOf(purple.plain()), DemoMove.MARCH)),
                        ),
                        DemoStep(
                            "The rule flips to the letter.", "The rule flips to: follow the letter.",
                            DemoBeat(1_700, DemoScreen.Cue(face, "Letter")),
                        ),
                        DemoStep(
                            "Rule: letter. B means side step.", "Now the letter counts. B means side steps, so they do side steps.",
                            DemoBeat(2_300, DemoScreen.Cue(face, "Letter"), DemoMove.SIDE_STEP, DemoThought(listOf(blue.letterAlone()), DemoMove.SIDE_STEP)),
                        ),
                    ),
                )
            }

            Game.GO_HOLD -> GameDemo(
                game,
                listOf(
                    DemoStep(
                        "A cue shows. You do its exercise.", "The phone shows a purple circle. The person does its exercise: marching.",
                        DemoBeat(STEP, DemoScreen.Cue(purple.shape()), DemoMove.MARCH, DemoThought(listOf(purple.shape()), DemoMove.MARCH)),
                    ),
                    DemoStep(
                        "Then your hold cue shows.", "The phone shows a yellow triangle. That is the hold cue.",
                        DemoBeat(1_700, DemoScreen.Cue(yellow.shape())),
                    ),
                    DemoStep(
                        "On that one, you stay still.", "On the hold cue, the person stays still.",
                        DemoBeat(2_300, DemoScreen.Cue(yellow.shape()), thought = DemoThought(listOf(yellow.shape()), DemoMove.STILL)),
                    ),
                ),
            )

            Game.INK_VS_WORD -> {
                val cue = DemoScreen.Cue(Face.InkWord(purple.color, blue.color.word.uppercase(), plain = true))
                val pair = DemoThought(listOf(purple.plain()), DemoMove.MARCH)
                GameDemo(
                    game,
                    listOf(
                        DemoStep("It says blue, but it looks purple.", "The phone shows the word blue, written on a purple circle.", DemoBeat(STEP, cue)),
                        DemoStep("Go by the color you see.", "The person goes by the color, purple, and not the word.", DemoBeat(STEP, cue, thought = pair)),
                        DemoStep("Purple's exercise is marching.", "They do purple's exercise: marching.", DemoBeat(STEP, cue, DemoMove.MARCH, pair)),
                    ),
                )
            }

            Game.GAME_ROOM -> {
                val seated = position == Position.SEATED
                val cue = DemoScreen.Cue(purple.shape(), if (seated) "Left" else "Table")
                val pair = DemoThought(listOf(purple.shape()), DemoMove.MARCH)
                GameDemo(
                    game,
                    listOf(
                        if (seated) DemoStep("A reach and a cue show.", "The phone shows a reach, left, and a cue, a purple circle.", DemoBeat(1_800, cue))
                        else DemoStep("A place and a cue show.", "The phone shows a place, the table, and a cue, a purple circle.", DemoBeat(1_800, cue)),
                        if (seated) DemoStep("You reach that way.", "The person reaches left, in their seat.", DemoBeat(1_900, cue, DemoMove.REACH_ACROSS))
                        else DemoStep("You roll or walk there.", "The person goes to the table.", DemoBeat(1_900, cue, DemoMove.TRAVEL, atSpot = true)),
                        DemoStep(
                            if (seated) "Then you do the cue's exercise." else "You do the cue's exercise there.",
                            if (seated) "Then they do the purple circle's exercise: marching." else "There, they do the purple circle's exercise: marching.",
                            DemoBeat(2_300, cue, DemoMove.MARCH, pair, atSpot = !seated),
                        ),
                    ),
                    hasSpot = !seated,
                )
            }
        }
    }
}
