package app.tandem.core.session

import app.tandem.core.game.Game

/** What brings the next cue: the person, or a steady beat. */
enum class CuesMove(val title: String, val detail: String) {
    WHEN_DONE("When I tap Done", "Each cue waits for you, however long you take."),
    ON_A_BEAT("On a beat", "A new cue fades in every few seconds. If you miss one, it just passes. Nothing is counted against you."),
}

/**
 * Rhythm: how often a new cue arrives when cues are on a beat. Separate from [Pace], which is the
 * rest after a tap. "+" always means more time, so the bigger number is always the gentler one.
 */
object Beat {
    const val MIN_SEC = 2
    const val MAX_SEC = 8
    const val DEFAULT_SEC = 3

    /** Game Room needs time to roll or walk to a spot. */
    const val GAME_ROOM_MIN_SEC = 6

    fun minFor(game: Game): Int = if (game == Game.GAME_ROOM) GAME_ROOM_MIN_SEC else MIN_SEC

    fun clamp(seconds: Int, game: Game): Int = seconds.coerceIn(minFor(game), MAX_SEC)

    /** How many cues fill a round of [roundSec]. [beatsPerCue] is more than one when a cue has several steps. */
    fun cuesIn(roundSec: Int, beatSec: Int, beatsPerCue: Int): Int =
        (roundSec / (beatSec * beatsPerCue)).coerceAtLeast(if (beatsPerCue > 1) 1 else MIN_CUES)

    private const val MIN_CUES = 3
}

/** How long a round lasts on a beat, in seconds. Tap-paced rounds count cues instead. */
object RoundLength {
    const val MIN_SEC = 20
    const val MAX_SEC = 120
    const val DEFAULT_SEC = 45
    const val STEP_SEC = 5

    fun clamp(seconds: Int): Int = seconds.coerceIn(MIN_SEC, MAX_SEC)
}
