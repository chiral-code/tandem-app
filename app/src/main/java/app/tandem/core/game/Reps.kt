package app.tandem.core.game

/**
 * How many times to do an exercise each time its cue comes up. Each exercise has its own number,
 * picked by the person. One tap or "done" finishes the cue, however many reps it is.
 */
object Reps {
    const val MIN = 1
    const val MAX = 15

    fun clamp(reps: Int): Int = reps.coerceIn(MIN, MAX)

    /** "1 rep", "10 reps" */
    fun words(reps: Int): String = if (reps == 1) "1 rep" else "$reps reps"

    /** One number per key, always four, whatever was stored. */
    fun forSlots(stored: List<Int>): List<Int> = List(Slots.MAX_PAIRS) { clamp(stored.getOrElse(it) { MIN }) }
}
