package app.tandem.core.game

import app.tandem.core.a11y.Contrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** Plays [count] cues of a game, in order, like a round. */
private fun cues(game: Game, options: GameOptions = GameOptions(), pairs: Int = 3, reps: Boolean = false, count: Int = 400, seed: Int = 42): List<GameCue> {
    val gen = GameCueGenerator(Random(seed))
    val out = mutableListOf<GameCue>()
    var prev: GameCue? = null
    for (i in 0 until count) {
        val index = i % 8 + 1
        val cue = gen.next(game, options, pairs, reps, 2, if (index == 1) null else prev, index)
        out += cue
        prev = cue
    }
    return out
}

/** Neighbouring cues inside one round of 8. Each round starts fresh. */
private fun withinRounds(list: List<GameCue>) = list.zipWithNext().filterIndexed { i, _ -> (i + 1) % 8 != 0 }

class GameCueTest {

    @Test
    fun everyGameOnlyUsesKeysInPlay() {
        for (game in Game.entries) for (pairs in 2..4) {
            cues(game, GameOptions(spots = listOf("A", "B", "C", "D")), pairs).forEach { c ->
                // Count and Recall shows numbers or letters instead of keys.
                val inPlay = if (game == Game.COUNT_RECALL) CountItems.of(CountKind.NUMBERS).size else pairs
                assertTrue(c.shown.all { it in 0 until inPlay })
                assertTrue(c.todo.all { it in 0 until pairs })
            }
        }
    }

    @Test
    fun neverTheSameKeyTwiceInARow() {
        for (game in listOf(Game.COLORS, Game.COLORED_SHAPES, Game.COLORED_LETTERS, Game.PATTERNS, Game.PICTURES, Game.REMEMBER_PAIR, Game.ONE_BACK, Game.GAME_ROOM)) {
            withinRounds(cues(game)).forEach { (a, b) -> assertNotEquals(game.name, a.shown.first(), b.shown.first()) }
        }
    }

    @Test
    fun spottingAndPairGamesDoTheKeyShown() {
        for (game in listOf(Game.COLORED_SHAPES, Game.COLORED_LETTERS, Game.PATTERNS, Game.PICTURES, Game.REMEMBER_PAIR, Game.GAME_ROOM)) {
            cues(game).forEach { assertEquals(it.shown, it.todo) }
        }
    }

    @Test
    fun sequenceShowsTheChosenLengthWithNoRepeatsSideBySide() {
        for (length in GameOptions.SEQUENCE_LENGTHS) {
            cues(Game.SEQUENCE, GameOptions(sequenceLength = length), pairs = 2).forEach { c ->
                assertEquals(length, c.shown.size)
                assertEquals(c.shown, c.todo)
                c.shown.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
            }
        }
    }

    @Test
    fun oneBackAsksForTheCueBefore() {
        val list = cues(Game.ONE_BACK)
        list.forEachIndexed { i, c ->
            if (i % 8 == 0) assertTrue("first of a round: nothing yet", c.todo.isEmpty())
            else assertEquals(listOf(list[i - 1].shown.first()), c.todo)
        }
    }

    @Test
    fun ruleSwitchFollowsTheRuleAndFlipsOnTime() {
        val every = 3
        val list = cues(Game.RULE_SWITCH, GameOptions(flipEvery = every))
        list.forEachIndexed { i, c ->
            val (colorSlot, letterSlot) = c.shown
            assertNotEquals("color and letter always disagree", colorSlot, letterSlot)
            val expected = if (c.rule == Rule.COLOR) colorSlot else letterSlot
            assertEquals(listOf(expected), c.todo)
            val index = i % 8 + 1
            if (index > 1) {
                val flips = (index - 1) % every == 0
                assertEquals(flips, c.rule != list[i - 1].rule)
                assertEquals(flips, c.ruleChanged)
            } else {
                assertFalse(c.ruleChanged)
            }
        }
    }

    @Test
    fun goHoldHoldsOnTheHoldKeyOnlyAndNeverTwiceInARow() {
        for (pairs in 2..4) {
            val list = cues(Game.GO_HOLD, pairs = pairs, count = 2000)
            val hold = GameCueGenerator.holdSlot(pairs)
            list.forEach { c ->
                if (c.hold) {
                    assertEquals(listOf(hold), c.shown)
                    assertTrue(c.todo.isEmpty())
                } else {
                    assertFalse("the hold key never asks you to move", c.shown.first() == hold)
                }
            }
            list.zipWithNext().forEach { (a, b) -> assertFalse(a.hold && b.hold) }
            val share = list.count { it.hold }.toDouble() / list.size
            assertTrue("hold share $share", share in 0.12..0.30)
        }
    }

    @Test
    fun inkVsWordFollowsTheInkAndNeverMatchesTheWord() {
        cues(Game.INK_VS_WORD).forEach { c ->
            val (ink, word) = c.shown
            assertNotEquals(ink, word)
            assertEquals(listOf(ink), c.todo)
        }
    }

    @Test
    fun gameRoomChangesSpotEachCue() {
        val list = cues(Game.GAME_ROOM, GameOptions(spots = listOf("Window", "Couch", "Door")))
        list.forEach { assertTrue(it.spot in 0..2) }
        withinRounds(list).forEach { (a, b) -> assertNotEquals(a.spot, b.spot) }
    }

    @Test
    fun repsStayAtOneWithoutTheChallengeAndWithinTheCapWithIt() {
        cues(Game.COLORED_SHAPES).forEach { assertEquals(1, it.reps) }
        val seen = cues(Game.COLORED_SHAPES, reps = true).map { it.reps }.toSet()
        assertEquals(setOf(1, 2), seen)
    }

    @Test
    fun shufflingMovesShapesAndLettersButColorsStayPut() {
        val plain = Slots.build(4)
        assertEquals(listOf("A", "B", "C", "D"), plain.map { it.letter })
        var moved = false
        for (seed in 1L..20L) {
            val shuffled = Slots.build(4, seed)
            assertEquals(KeyColor.entries.take(4), shuffled.map { it.color })
            assertEquals(plain.map { it.letter }.toSet(), shuffled.map { it.letter }.toSet())
            if (shuffled.map { it.letter } != plain.map { it.letter }) moved = true
        }
        assertTrue(moved)
        assertEquals(Slots.build(3, 9L), Slots.build(3, 9L))
    }

    @Test
    fun everyPairIsOneOfAKindHoweverManyThereAre() {
        for (n in Slots.MIN_PAIRS..Slots.MAX_PAIRS) for (seed in listOf(null, 1L, 2L, 3L, 4L, 5L)) {
            val slots = Slots.build(n, seed)
            for (game in Game.entries.filter { it != Game.COUNT_RECALL }) for (look in CueLook.entries) for (kind in PairKind.entries) for (way in PairDirection.entries) {
                val o = GameOptions(pairs = n, pairKind = kind, direction = way)
                val most = game.maxPairs(o, look)
                assertEquals(minOf(n, most), o.pairsFor(game, look))
                if (n > most) continue
                val plain = game.isJustColor(o, look)
                assertEquals("$game $n $look $seed", n, slots.map { GameFormatter.keyWords(game, o, it, look) }.toSet().size)
                assertEquals("$game $n $look $seed", n, slots.map { GameFormatter.keyFace(game, o, it, plain) }.toSet().size)
            }
        }
    }

    @Test
    fun addingAPairNeverChangesTheOnesBeforeIt() {
        val all = Slots.build(Slots.MAX_PAIRS)
        for (n in Slots.MIN_PAIRS..Slots.MAX_PAIRS) assertEquals(all.take(n), Slots.build(n))
    }

    @Test
    fun gamesThatGoByColorOrPatternAloneStopWhereCuesStayEasyToTellApart() {
        val o = GameOptions(pairs = 20)
        fun most(g: Game, look: CueLook = CueLook.COLOR_AND_SHAPE) = o.pairsFor(g, look)
        for (g in listOf(Game.COLORS, Game.PATTERNS, Game.REMEMBER_PAIR, Game.RULE_SWITCH, Game.INK_VS_WORD)) assertEquals(g.title, 6, most(g))
        for (g in listOf(Game.COLORED_SHAPES, Game.COLORED_LETTERS, Game.PICTURES, Game.SEQUENCE, Game.ONE_BACK, Game.GO_HOLD, Game.GAME_ROOM)) assertEquals(g.title, 20, most(g))
        assertEquals(6, most(Game.SEQUENCE, CueLook.JUST_COLOR))
    }

    @Test
    fun everyLightGameHasNothingLighterAndEveryOtherOffersALightOne() {
        for (g in Game.entries) {
            val lighter = g.lighter()
            if (g.load == Load.LIGHT) assertEquals(null, lighter) else assertEquals(Load.LIGHT, lighter!!.load)
        }
    }

    @Test
    fun placesAroundTheHomeIsNotAGameYet() {
        assertEquals(13, Game.entries.size)
        assertEquals(listOf(Game.GAME_ROOM), Game.entries.filter { it.group == GameGroup.PLACES })
    }
}

class GameFormatterTest {

    private val names = listOf("Marching in place", "Side steps", "Heel raises", "Toe taps")
    private val spots = GameOptions(spots = listOf("Window", "Couch", "Door"))

    private fun allDisplays(position: Position = Position.ON_THE_MOVE): List<Pair<Game, GameDisplay>> =
        Game.entries.flatMap { g ->
            listOf(spots, spots.copy(direction = PairDirection.BY_OTHER), spots.copy(pairKind = PairKind.COLOR_SHAPE)).flatMap { o ->
                (2..4).flatMap { pairs ->
                    val slots = Slots.build(pairs)
                    cues(g, o, pairs, reps = true, count = 60).map { g to GameFormatter.display(it, g, o, slots, names, position) }
                }
            }
        }

    @Test
    fun everyCueHasWordsAndSomethingToSee() {
        allDisplays().forEach { (g, d) ->
            assertTrue(g.name, d.faces.isNotEmpty())
            assertTrue(g.name, d.headline.isNotBlank())
            assertTrue(g.name, d.line.isNotBlank())
            assertTrue(g.name, d.spoken.isNotBlank())
            assertTrue(g.name, d.reveal.isNotBlank())
            assertTrue(g.name, d.description.isNotBlank())
        }
    }

    @Test
    fun screenReadersAlwaysHearTheKeysColor() {
        // The name is not written on the cue screen, so it has to be in what is read out.
        allDisplays().forEach { (g, d) ->
            val colors = d.faces.mapNotNull {
                when (it) {
                    is Face.Glyph -> it.color
                    is Face.Swatch -> it.color
                    is Face.InkWord -> it.ink
                    else -> null
                }
            }
            val words = d.description
            colors.forEach { c ->
                assertTrue("$g: ${c.word}", words.contains(c.word))
            }
        }
    }

    @Test
    fun theAnswerIsOnlyInShowTheExercise() {
        // The exercise is for you to recall: it is never in the cue's own words.
        // Except in Count and Recall, where the move is no secret: the list is what to remember.
        allDisplays().filter { (g, _) -> g != Game.COUNT_RECALL }.forEach { (g, d) ->
            val onScreen = listOfNotNull(d.headline, d.headingLabel, d.heading, d.line, d.spoken, d.description).joinToString(" ")
            names.forEach { assertFalse("$g shows $it", onScreen.contains(it)) }
        }
    }

    @Test
    fun repsAreSaidInWords() {
        val slots = Slots.build(3)
        val d = GameFormatter.display(GameCue(listOf(2), listOf(2), reps = 2), Game.COLORED_SHAPES, GameOptions(), slots, names, Position.ON_THE_MOVE)
        assertEquals("Yellow triangle 2", d.headline)
        assertEquals(2, d.reps)
        assertTrue(d.description.endsWith("two times"))
        assertTrue(d.spoken.endsWith("two times"))
        assertTrue(d.reveal.contains("Heel raises, two times"))
    }

    @Test
    fun eachExerciseHasItsOwnRepsAndANumberOnTheCueStandsIn() {
        val slots = Slots.build(3)
        fun reveal(cue: GameCue, g: Game = Game.COLORED_SHAPES) =
            GameFormatter.display(cue, g, GameOptions(), slots, names, Position.ON_THE_MOVE, ownReps = listOf(10, 1, 15)).reveal
        assertTrue(reveal(GameCue(listOf(0), listOf(0))).endsWith("Marching in place, 10 reps"))
        assertTrue(reveal(GameCue(listOf(1), listOf(1))).endsWith("Side steps"))
        assertTrue(reveal(GameCue(listOf(0), listOf(0), reps = 2)).endsWith("Marching in place, two times"))
        assertTrue(reveal(GameCue(listOf(0, 2), listOf(0, 2)), Game.SEQUENCE).endsWith("Marching in place, 10 reps, then Heel raises, 15 reps"))
        // Own reps are one tap at the end, however many there are.
        assertEquals(1, GameCue(listOf(0), listOf(0)).needed)
    }

    @Test
    fun repsStayBetweenOneAndFifteen() {
        assertEquals(1, Reps.clamp(0))
        assertEquals(15, Reps.clamp(16))
        assertEquals(listOf(5, 15, 1, 1), Reps.forSlots(listOf(5, 99, -2)).take(4))
        assertEquals("1 rep", Reps.words(1))
        assertEquals("15 reps", Reps.words(15))
    }

    @Test
    fun rememberedPairsCarryBothHalves() {
        val sheet = GameFormatter.pairs(Game.REMEMBER_PAIR, GameOptions(), Slots.build(3), names, Position.ON_THE_MOVE)
        assertTrue(sheet.links.all { it.partner is Face.Swatch })
    }

    @Test
    fun seatedWordingNeverSaysWalk() {
        allDisplays(Position.SEATED).forEach { (g, d) ->
            assertFalse(g.name, listOfNotNull(d.headingLabel, d.heading, d.line).joinToString(" ").contains("walk", ignoreCase = true))
            assertFalse(g.name, d.headline.contains("walk", ignoreCase = true))
        }
        val room = GameFormatter.display(GameCue(listOf(0), listOf(0), spot = 1), Game.GAME_ROOM, spots, Slots.build(3), names, Position.ON_THE_MOVE)
        assertEquals("Go to" to "Couch", room.headingLabel to room.heading)
        val seated = GameFormatter.display(GameCue(listOf(0), listOf(0), spot = 1), Game.GAME_ROOM, spots, Slots.build(3), names, Position.SEATED)
        assertEquals("In your seat" to "Reach right", seated.headingLabel to seated.heading)
    }

    @Test
    fun holdCuesLookLikeAnyOtherCue() {
        val slots = Slots.build(3)
        val hold = GameFormatter.display(GameCue(listOf(2), emptyList(), hold = true), Game.GO_HOLD, GameOptions(), slots, names, Position.ON_THE_MOVE)
        val go = GameFormatter.display(GameCue(listOf(1), listOf(1)), Game.GO_HOLD, GameOptions(), slots, names, Position.ON_THE_MOVE)
        assertEquals(go.line, hold.line)
        assertEquals(go.heading, hold.heading)
        assertEquals(go.reps, hold.reps)
        assertTrue(hold.movesOnByItself)
        assertFalse(go.movesOnByItself)
    }

    @Test
    fun inkVsWordNeverSpeaksTheAnswer() {
        val slots = Slots.build(3)
        val d = GameFormatter.display(GameCue(listOf(0, 1), listOf(0)), Game.INK_VS_WORD, GameOptions(), slots, names, Position.ON_THE_MOVE)
        assertFalse(d.spoken.contains("Purple"))
        assertFalse(Game.INK_VS_WORD.canBeVoiceOnly)
        assertTrue(Game.entries.filter { it != Game.INK_VS_WORD }.all { it.canBeVoiceOnly })
    }

    @Test
    fun rememberThePairShowsOnlyOneHalf() {
        val slots = Slots.build(3)
        val byColor = GameFormatter.display(GameCue(listOf(1), listOf(1)), Game.REMEMBER_PAIR, GameOptions(), slots, names, Position.ON_THE_MOVE)
        assertEquals("Blue", byColor.headline)
        assertFalse("the letter stays for you to recall", Regex("\\bB\\b") in byColor.description || Regex("\\bB\\b") in byColor.spoken)
        val byLetter = GameFormatter.display(
            GameCue(listOf(1), listOf(1)), Game.REMEMBER_PAIR, GameOptions(direction = PairDirection.BY_OTHER), slots, names, Position.ON_THE_MOVE,
        )
        assertEquals("B", byLetter.headline)
        assertTrue(byLetter.faces.single() is Face.Glyph && (byLetter.faces.single() as Face.Glyph).color == null)
    }

    @Test
    fun rememberThePairListsExercisesByTheHalfYouDoNotSee() {
        val slots = Slots.build(3)
        for (kind in PairKind.entries) for (direction in PairDirection.entries) {
            val o = GameOptions(pairKind = kind, direction = direction)
            val sheet = GameFormatter.pairs(Game.REMEMBER_PAIR, o, slots, names, Position.ON_THE_MOVE)
            slots.forEach { s ->
                val shown = GameFormatter.keyWords(Game.REMEMBER_PAIR, o, s)
                val owner = GameFormatter.exerciseKeyWords(Game.REMEMBER_PAIR, o, s)
                assertNotEquals("$kind $direction", shown, owner)
                assertNotEquals("$kind $direction", shown, sheet.lines[s.index].label.substringBefore(","))
                assertEquals("$kind $direction", owner, sheet.lines[s.index].label.substringBefore(","))
            }
        }
    }

    private val justColor = CueLook.JUST_COLOR

    @Test
    fun onlyColorsAndPeopleWhoChoseItGetPlainColor() {
        val o = GameOptions()
        for (g in Game.entries) assertEquals(g.name, g == Game.COLORS, g.isJustColor(o, CueLook.COLOR_AND_SHAPE))
        // These can't be played on color alone, or would turn into Colors.
        listOf(Game.PATTERNS, Game.PICTURES, Game.RULE_SWITCH, Game.COLORED_SHAPES, Game.COLORED_LETTERS).forEach {
            assertFalse(it.name, it.isJustColor(o, justColor))
        }
        listOf(Game.SEQUENCE, Game.ONE_BACK, Game.GO_HOLD, Game.INK_VS_WORD, Game.GAME_ROOM, Game.REMEMBER_PAIR).forEach {
            assertTrue(it.name, it.isJustColor(o, justColor))
        }
        // Here the letter is what shows, so there is no color to make plain.
        assertFalse(Game.REMEMBER_PAIR.isJustColor(o.copy(direction = PairDirection.BY_OTHER), justColor))
    }

    @Test
    fun plainCuesAreNamedByTheirColorAndNeverMentionAShapeOrPattern() {
        val shapes = KeyShape.entries.map { it.word } + KeyPattern.entries.map { "${it.word} pattern" }
        for (g in Game.entries.filter { it.isJustColor(GameOptions(), justColor) }) for (pairs in 2..4) {
            val slots = Slots.build(pairs)
            cues(g, spots, pairs, reps = true, count = 40).forEach { cue ->
                val d = GameFormatter.display(cue, g, spots, slots, names, Position.ON_THE_MOVE, look = justColor)
                val color = slots[cue.shown.first()].color
                assertTrue(g.name, d.description.contains(color.word))
                // The guidance may say "Which letter goes with it?"; the cue's own words may not name a shape.
                val said = listOf(d.headline, d.spoken, d.description, d.reveal).joinToString(" ")
                shapes.forEach { assertFalse("$g says $it: $said", said.contains(it)) }
                d.faces.forEach { f -> assertTrue(g.name, (f as? Face.Swatch)?.plain == true || (f as? Face.InkWord)?.plain == true) }
            }
            val sheet = GameFormatter.pairs(g, spots, slots, names, Position.ON_THE_MOVE, justColor)
            assertEquals(pairs, sheet.lines.size)
        }
    }

    @Test
    fun colorsIsNeverSuggested() {
        for (g in Game.entries) assertNotEquals(g.name, Game.COLORS, app.tandem.core.session.ProgressionAdvisor.newGame(g, emptySet()))
        assertTrue(Game.entries.none { it.lighter() == Game.COLORS })
    }

    @Test
    fun everyGameAndGroupSaysWhatItChallenges() {
        assertTrue(GameGroup.entries.all { it.detail.contains("Challenges") })
        val lines = Game.entries.map { it.challenge }
        assertEquals(Game.entries.size, lines.toSet().size)
        // Each finishes "Challenges you to ...", and none ranks a game or promises a result.
        for (g in Game.entries) {
            assertTrue(g.name, g.challenge.first().isLowerCase() && !g.challenge.endsWith("."))
            listOf("easy", "hard ", "harder", "level", "improve", "cure", "treat").forEach { assertFalse("${g.name}: $it", g.challenge.contains(it)) }
        }
        assertFalse("there is no banner any more", Game.RULE_SWITCH.detail.contains("banner"))
    }

    @Test
    fun everyGameHasAPictureForItsTile() {
        for (g in Game.entries) GameFormatter.icon(g, GameOptions(), CueLook.COLOR_AND_SHAPE)
        assertEquals(Face.Swatch(KeyColor.PURPLE, plain = true), GameFormatter.icon(Game.COLORS, GameOptions(), CueLook.COLOR_AND_SHAPE))
    }

    @Test
    fun ruleSwitchSaysWhenTheRuleIsNew() {
        val slots = Slots.build(3)
        fun show(changed: Boolean) = GameFormatter.display(
            GameCue(listOf(0, 1), listOf(0), rule = Rule.COLOR, ruleChanged = changed), Game.RULE_SWITCH, GameOptions(), slots, names, Position.ON_THE_MOVE,
        )
        assertEquals("New rule", show(true).headingLabel)
        assertEquals("Same rule", show(false).headingLabel)
        val first = GameFormatter.display(
            GameCue(listOf(0, 1), listOf(0), rule = Rule.COLOR), Game.RULE_SWITCH, GameOptions(), slots, names, Position.ON_THE_MOVE, firstCue = true,
        )
        assertEquals("Your rule", first.headingLabel)
        assertEquals(Rule.COLOR.banner, show(true).heading)
    }

    @Test
    fun oneBackHasNothingToShowOnItsFirstCue() {
        val first = GameFormatter.display(GameCue(listOf(0), emptyList()), Game.ONE_BACK, GameOptions(), Slots.build(3), names, Position.ON_THE_MOVE)
        assertTrue(first.nothingToDo)
        assertEquals(GameDisplay.LINE_GOT_IT, first.line)
    }

    @Test
    fun pairsListCoversEveryKey() {
        // Count and Recall keeps one move going, so it has one line however many pairs there are.
        assertEquals(1, GameFormatter.pairs(Game.COUNT_RECALL, spots, Slots.build(3), names, Position.ON_THE_MOVE).lines.size)
        for (game in Game.entries - Game.COUNT_RECALL) for (pairs in 2..4) {
            val sheet = GameFormatter.pairs(game, spots, Slots.build(pairs), names, Position.ON_THE_MOVE)
            assertEquals(pairs, sheet.lines.size)
            assertTrue(sheet.lines.all { it.label.isNotBlank() && it.move.isNotBlank() })
        }
        val goHold = GameFormatter.pairs(Game.GO_HOLD, GameOptions(), Slots.build(3), names, Position.ON_THE_MOVE)
        assertEquals("Hold still", goHold.lines.last().move)
    }
}

/** Machado et al. 2009 color-blindness simulation, full severity, on linear RGB. */
private object ColorBlind {
    val protan = arrayOf(doubleArrayOf(0.152286, 1.052583, -0.204868), doubleArrayOf(0.114503, 0.786281, 0.099216), doubleArrayOf(-0.003882, -0.048116, 1.051998))
    val deutan = arrayOf(doubleArrayOf(0.367322, 0.860646, -0.227968), doubleArrayOf(0.280085, 0.672501, 0.047413), doubleArrayOf(-0.011820, 0.042940, 0.968881))
    val tritan = arrayOf(doubleArrayOf(1.255528, -0.076749, -0.178779), doubleArrayOf(-0.078411, 0.930809, 0.147602), doubleArrayOf(0.004733, 0.691367, 0.303900))

    private fun lin(c: Int): Double {
        val v = c / 255.0
        return if (v <= 0.04045) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    }

    private fun simulate(argb: Long, m: Array<DoubleArray>?): DoubleArray {
        val rgb = doubleArrayOf(lin(((argb shr 16) and 0xFF).toInt()), lin(((argb shr 8) and 0xFF).toInt()), lin((argb and 0xFF).toInt()))
        if (m == null) return rgb
        return DoubleArray(3) { i -> (m[i][0] * rgb[0] + m[i][1] * rgb[1] + m[i][2] * rgb[2]).coerceIn(0.0, 1.0) }
    }

    private fun lab(v: DoubleArray): DoubleArray {
        val x = (0.4124 * v[0] + 0.3576 * v[1] + 0.1805 * v[2]) / 0.95047
        val y = 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2]
        val z = (0.0193 * v[0] + 0.1192 * v[1] + 0.9505 * v[2]) / 1.08883
        fun f(t: Double) = if (t > 0.008856) Math.cbrt(t) else 7.787 * t + 16.0 / 116
        return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
    }

    fun difference(a: Long, b: Long, m: Array<DoubleArray>?): Double {
        val la = lab(simulate(a, m))
        val lb = lab(simulate(b, m))
        return Math.sqrt((0..2).sumOf { (la[it] - lb[it]) * (la[it] - lb[it]) })
    }
}

class KeyPaletteTest {

    private val stage = 0xFF232B38

    @Test
    fun standardColorsHaveMatchedBrightness() {
        val lum = KeyColor.entries.map { Contrast.luminance(it.argb) }
        assertTrue("brightness spread ${lum.max() - lum.min()}", lum.max() - lum.min() < 0.10)
    }

    @Test
    fun colorBlindPaletteStaysApartForCommonTypes() {
        for ((name, m) in listOf("protan" to ColorBlind.protan, "deutan" to ColorBlind.deutan, "tritan" to ColorBlind.tritan)) {
            for (i in KeyColor.entries.indices) for (j in i + 1 until KeyColor.entries.size) {
                val a = KeyColor.entries[i]
                val b = KeyColor.entries[j]
                val d = ColorBlind.difference(a.colorBlindArgb, b.colorBlindArgb, m)
                assertTrue("$name ${a.word}/${b.word} only $d apart", d >= 15.0)
            }
        }
    }

    @Test
    fun standardColorsLeanOnPatternsForColorBlindness() {
        // Matched brightness means some pairs look alike to red-green color blindness.
        // That is why every color always carries its own pattern and word.
        assertEquals(KeyColor.entries.size, KeyColor.entries.map { it.pattern }.toSet().size)
        val worst = KeyColor.entries.flatMap { a -> KeyColor.entries.filter { it != a }.map { b -> ColorBlind.difference(a.argb, b.argb, ColorBlind.deutan) } }.min()
        assertTrue(worst < 15.0)
    }

    @Test
    fun keysStandOutFromTheStageInBothPalettes() {
        for (c in KeyColor.entries) for (cb in listOf(false, true)) {
            assertTrue("${c.word} cb=$cb", Contrast.ratio(c.argb(cb), stage) >= Contrast.AA_LARGE)
        }
    }

    @Test
    fun shadesReadOnTheirColorInBothPalettes() {
        // Shapes, patterns, pictures and large letters need 3:1.
        for (c in KeyColor.entries) for (cb in listOf(false, true)) {
            assertTrue("${c.word} cb=$cb", Contrast.ratio(c.shade(cb), c.argb(cb)) >= Contrast.AA_LARGE)
        }
    }

    @Test
    fun darkInkReadsOnEveryKeyColorInBothPalettes() {
        // How to do a move, in words on its key's color, when it has no drawing.
        for (c in KeyColor.entries) for (cb in listOf(false, true)) {
            assertTrue("${c.word} cb=$cb", Contrast.ratio(0xFF16202C, c.argb(cb)) >= Contrast.AA_TEXT)
        }
    }

    @Test
    fun edgeOnDarkStandsOutFromEveryDarkBackgroundAndShade() {
        val edge = 0xFFB0AAA0
        val shades = KeyColor.entries.flatMap { listOf(it.shade, it.colorBlindShade) }
        for (dark in listOf(stage, 0xFF24282C, 0xFF1B1E22) + shades) {
            assertTrue("%x".format(dark), Contrast.ratio(edge, dark) >= Contrast.AA_LARGE)
        }
    }

    @Test
    fun colorBlindYellowIsNoBrighterThanTheBlue() {
        val blue = Contrast.luminance(KeyColor.BLUE.colorBlindArgb)
        val yellow = Contrast.luminance(KeyColor.YELLOW.colorBlindArgb)
        assertEquals(blue, yellow, 0.03)
    }

    @Test
    fun picturesAreNamedByThePictureAlone() {
        val slots = Slots.build(4)
        assertEquals(listOf("Apple", "Boat", "Crown", "Duck"), slots.map { GameFormatter.keyWords(Game.PICTURES, GameOptions(), it) })
        assertEquals(listOf("plus", "waves", "dots", "petals"), slots.map { it.color.pattern.word })
    }

    @Test
    fun ruleSwitchKeepsAPatternSoTheColorIsNeverAlone() {
        val slots = Slots.build(4)
        val cue = GameCue(shown = listOf(0, 1), todo = listOf(0), rule = Rule.COLOR)
        val face = GameFormatter.display(cue, Game.RULE_SWITCH, GameOptions(), slots, List(4) { "Move" }, Position.SEATED).faces.single()
        assertTrue((face as Face.Glyph).patternMark)
    }

    @Test
    fun noSaturatedRed() {
        for (c in KeyColor.entries) for (argb in listOf(c.argb, c.colorBlindArgb)) {
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            assertFalse("${c.word} is too red", r > 200 && g < 100 && b < 100)
        }
    }

    @Test
    fun namesShapesLettersAndPicturesAreAllDistinct() {
        val slots = Slots.build(4)
        listOf(slots.map { it.color.word }, slots.map { it.shape }, slots.map { it.letter }, slots.map { it.picture }).forEach {
            assertEquals(4, it.toSet().size)
        }
        assertTrue(abs(KeyColor.entries.size - KeyShape.entries.size) == 0)
    }
}
