package app.tandem.core.session

import app.tandem.core.game.Game
import kotlinx.serialization.Serializable

@Serializable
enum class Rating(val word: String) {
    EASY("Easy"),
    ABOUT_RIGHT("About right"),
    TOO_MUCH("Too much"),
}

/** A setting the app may offer to move by one step. */
enum class Knob { PAIRS, SEQUENCE_LENGTH, RECALL_LENGTH, HOW_FAR_BACK, FLIP_EVERY, BEAT }

/** A suggestion is only ever an offer. The person says yes or skips. */
sealed interface Suggestion {
    data object None : Suggestion

    /** "Try something new?": a game not played yet, never one that asks more. */
    data class TryNewGame(val game: Game) : Suggestion
    data object TryRepsChallenge : Suggestion
    data class LighterGame(val game: Game) : Suggestion
    data object RepsOff : Suggestion

    /** One setting, one step. [up] asks a little more; otherwise it is gentler. */
    data class Step(val knob: Knob, val up: Boolean, val to: Int) : Suggestion
}

/**
 * What to offer after a session, if anything. Where the recall card was answered, it goes by the
 * share remembered over the last two rounds: 85% or better offers one step up, under 65% one step
 * down. Where it wasn't, two sessions of a game that both felt fine offer the step up. "Too much"
 * always offers something gentler, and a hard day never offers more. Nothing here ever changes a
 * setting by itself, and no game is ranked above another.
 */
object ProgressionAdvisor {
    const val STEP_UP_SHARE = 0.85
    const val STEP_DOWN_SHARE = 0.65

    fun suggest(
        game: Game,
        repsChallenge: Boolean,
        rounds: List<RoundResult>,
        rating: Rating?,
        played: Set<Game> = emptySet(),
        /** How the last session of this same game felt. */
        ratingBefore: Rating? = null,
        hardDay: Boolean = false,
        stepUp: Suggestion.Step? = null,
        stepDown: Suggestion.Step? = null,
    ): Suggestion {
        val done = rounds.filter { it.total > 0 }
        if (done.isEmpty()) return Suggestion.None

        if (rating == Rating.TOO_MUCH) return gentler(game, repsChallenge, stepDown)

        val overall = done.sumOf { it.done }.toDouble() / done.sumOf { it.total }
        if (overall < STEP_DOWN_SHARE) return gentler(game, repsChallenge, stepDown)

        val recalled = done.mapNotNull { it.recall }.takeLast(2)
        val share = recalled.takeIf { it.size == 2 }?.average()
        if (share != null && share < STEP_DOWN_SHARE) return gentler(game, repsChallenge, stepDown)
        if (hardDay) return Suggestion.None
        val wentWell = if (recalled.isNotEmpty()) share != null && share >= STEP_UP_SHARE else rating.feltFine && ratingBefore.feltFine
        if (wentWell && stepUp != null) return stepUp

        val lastTwo = done.takeLast(2)
        if (lastTwo.size == 2 && lastTwo.all { it.doneShare >= STEP_UP_SHARE }) {
            newGame(game, played)?.let { return Suggestion.TryNewGame(it) }
            if (!repsChallenge) return Suggestion.TryRepsChallenge
        }
        return Suggestion.None
    }

    /**
     * A game not played yet: same group first, and never one that asks more. Colors is never
     * offered, since telling its cues apart depends on how someone sees color.
     */
    fun newGame(current: Game, played: Set<Game>): Game? {
        val fresh = Game.entries.filter { it != Game.COLORS && it != current && it !in played && it.load <= current.load }
        return fresh.firstOrNull { it.group == current.group } ?: fresh.firstOrNull()
    }

    private val Rating?.feltFine: Boolean get() = this == Rating.EASY || this == Rating.ABOUT_RIGHT

    /** Reps challenge off first, then one step down, then a lighter game, if there is one. */
    fun gentler(game: Game, repsChallenge: Boolean, stepDown: Suggestion.Step? = null): Suggestion = when {
        repsChallenge -> Suggestion.RepsOff
        stepDown != null -> stepDown
        game.lighter() != null -> Suggestion.LighterGame(game.lighter()!!)
        else -> Suggestion.None
    }
}
