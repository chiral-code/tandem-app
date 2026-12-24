package app.tandem.core.game

import kotlin.random.Random

/** One stop on the cue tour: what it shows, and a caption for the recording. */
data class TourStep(val section: String, val caption: String, val display: GameDisplay)

/**
 * Every color, shape, letter, pattern and picture, then a cue from each game,
 * in a fixed order, for screen recordings that go through a flash checker.
 */
object CueTour {

    private fun still(faces: List<Face>, words: String): GameDisplay = GameDisplay(
        faces = faces,
        headline = words,
        spoken = words,
        reveal = words,
        description = words,
    )

    fun steps(seed: Long = 7L): List<TourStep> {
        val slots = Slots.build(Slots.MAX_PAIRS)
        val steps = mutableListOf<TourStep>()
        KeyColor.entries.forEach { c ->
            steps += TourStep("Colors", c.withPattern, still(listOf(Face.Swatch(c)), c.withPattern))
        }
        slots.forEach { s ->
            steps += TourStep("Shapes", s.coloredShape, still(listOf(Face.Glyph(s.shape, s.color)), s.coloredShape))
        }
        slots.forEach { s ->
            steps += TourStep("Letters", s.coloredLetter, still(listOf(Face.Glyph(null, s.color, s.letter)), s.coloredLetter))
        }
        KeyPattern.entries.forEach { p ->
            steps += TourStep("Patterns", p.phrase, still(listOf(Face.PatternOnly(p)), p.phrase))
        }
        slots.forEach { s ->
            steps += TourStep("Pictures", s.picture.word, still(listOf(Face.Picture(s.picture, s.color)), s.picture.word))
        }
        val generator = GameCueGenerator(Random(seed))
        val names = listOf("March", "Side steps", "Heel raises", "Toe taps")
        val options = GameOptions(pairs = Slots.MAX_PAIRS, spots = listOf("Window", "Couch", "Door"))
        Game.entries.forEach { game ->
            var previous: GameCue? = null
            // Two cues per game, so each game's own change from cue to cue is recorded too.
            (1..2).forEach { i ->
                val cue = generator.next(game, options, game.maxPairs(options, CueLook.COLOR_AND_SHAPE), repsChallenge = true, maxReps = 2, previous, indexInRound = i + 1)
                previous = cue
                val d = GameFormatter.display(cue, game, options, slots, names, Position.ON_THE_MOVE)
                steps += TourStep("Games", "${game.title}: ${d.headline}", d)
            }
        }
        return steps
    }
}
