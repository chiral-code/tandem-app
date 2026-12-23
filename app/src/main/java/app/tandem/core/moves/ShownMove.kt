package app.tandem.core.moves

import app.tandem.core.game.Position
import app.tandem.core.game.Reps

/** One move as "Show the exercise" shows it, in the version the person is doing. */
data class ShownMove(
    val name: String,
    /** Say "seated" after the name: the seated version of a move that is also done standing. */
    val seated: Boolean,
    /** How to do it, in words. Shown when there is no drawing, and always read out. */
    val how: String,
    /** Asset path of the drawing for this version, or null. Never the standing drawing for a seated move. */
    val art: String?,
    /** How many to do each time the cue comes up. */
    val reps: Int = 1,
) {
    /** "Marching in place, seated, 10 reps" */
    val spoken: String get() = listOfNotNull(name, "seated".takeIf { seated }, Reps.words(reps).takeIf { reps > 1 }).joinToString(", ")

    companion object {
        val HOLD = ShownMove("Hold still", seated = false, how = "This is your hold cue. Stay still.", art = null)

        fun of(move: Move, position: Position): ShownMove {
            val sitting = position == Position.SEATED
            return ShownMove(
                name = move.name,
                seated = sitting && move.position.contains("standing", ignoreCase = true),
                how = if (sitting) move.seatedOption else move.line,
                art = if (sitting) move.seatedArt else move.art,
            )
        }
    }
}