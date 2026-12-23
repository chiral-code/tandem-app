package app.tandem.core.session

/**
 * Pace is the rest after you finish one cue, before the next one fades in.
 * It is one setting for everything, separate from the starting level.
 * It is not how fast cues arrive on a beat: that is [Beat].
 * "+" always means more time for you, so the bigger button is always the gentler one.
 * At 0 there is no rest: each cue fades straight into the next.
 */
object Pace {
    const val MIN_SEC = 0
    const val MAX_SEC = 8
    const val DEFAULT_SEC = 4

    /** How long the words between cues stay fully in view, at least, so the light never dips and returns within a second. */
    private const val WORDS_MS = 1_100

    /** At 0 the end of a round still gets this long, so the rest or the recall card doesn't arrive as a cut. */
    private const val ROUND_END_MS = 2_000

    /** From a finished cue to the next one fading in, when there is a pause at all. */
    fun pauseMs(seconds: Int): Int =
        if (seconds <= 0) ROUND_END_MS else maxOf(seconds * 1000, CueFade.forPace(seconds) + WORDS_MS)

    fun words(seconds: Int): String = if (seconds == 1) "1 second" else "$seconds seconds"

    fun clamp(seconds: Int): Int = seconds.coerceIn(MIN_SEC, MAX_SEC)

    /** "+": one second more rest. */
    fun more(seconds: Int): Int = clamp(seconds + 1)

    /** "−": one second less rest. */
    fun less(seconds: Int): Int = clamp(seconds - 1)

    fun canAddMore(seconds: Int): Boolean = seconds < MAX_SEC
    fun canTakeLess(seconds: Int): Boolean = seconds > MIN_SEC
}
