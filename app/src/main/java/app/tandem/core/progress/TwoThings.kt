package app.tandem.core.progress

import kotlin.math.abs
import kotlin.math.max

/**
 * Plain words for a check-up, in two separate answers: what happened when moving and remembering
 * came together, and whether that is getting easier. No score, and nothing called good or bad.
 *
 * The cutoffs are careful starting points, not clinical ones. Small differences are called "about
 * the same", because one number or one move either way is just a day.
 */
object TwoThings {
    /** How many numbers one part asks for. */
    const val ASKED = CheckUp.LISTS * CheckUp.LIST_LENGTH

    /** Fewer check-ups than this say nothing about change. */
    const val ENOUGH = 3

    /** The most that are drawn, newest last. */
    const val SHOWN = 4

    /** The share of moves that may go either way and still be "about the same". */
    private const val MOVES_SAME = 0.10
    private const val MOVES_LITTLE = 0.25

    /** The change across the check-ups that counts, in numbers remembered. */
    private const val NUMBERS_TREND = 1.5

    fun remembered(share: Double): Int = Math.round(share * ASKED).toInt()

    private fun moved(alone: Int, both: Int): String {
        val less = alone - both
        return when {
            abs(less) <= 1 || abs(less) < alone * MOVES_SAME -> SAME
            less < 0 -> "more"
            less <= alone * MOVES_LITTLE -> "a little less"
            else -> "less"
        }
    }

    private fun kept(alone: Int, both: Int): String = when (alone - both) {
        in -1..1 -> SAME
        2 -> "a little less"
        else -> if (both > alone) "more" else "less"
    }

    /** "They moved a little less and remembered about the same." [who] is "They" or "You". */
    fun sentence(r: CheckUpResult, who: String): String {
        val alone = remembered(r.recallAlone)
        if (r.movesAlone == 0 || alone == 0) return "Not enough to compare this time."
        val m = moved(r.movesAlone, r.movesTogether)
        val n = kept(alone, remembered(r.recallTogether))
        return if (m == SAME && n == SAME) "$who moved and remembered about the same." else "$who moved $m and remembered $n."
    }

    /** How the two lines went, and why, so that closer is never mistaken for easier. */
    enum class Lines(val sentence: String, val short: String) {
        CLOSER("The two lines have been getting closer.", "lines getting closer"),
        CLOSER_ALONE_DOWN("The lines are closer because one at a time went down.", "closer because one at a time went down"),
        SAME("The two lines have stayed about as far apart.", "about as far apart"),
        APART("The two lines have been moving apart.", "lines moving apart"),
        APART_ALONE_UP("The lines are further apart because one at a time went up.", "further apart because one at a time went up"),
    }

    /** The change from first to last along a straight line through every value, so one odd day can't decide it. */
    private fun change(v: List<Double>): Double {
        val mid = (v.size - 1) / 2.0
        val slope = v.indices.sumOf { (it - mid) * v[it] } / v.indices.sumOf { (it - mid) * (it - mid) }
        return slope * (v.size - 1)
    }

    fun lines(alone: List<Int>, both: List<Int>, counts: Double): Lines {
        val a = change(alone.map(Int::toDouble))
        val b = change(both.map(Int::toDouble))
        val gap = a - b
        return when {
            abs(gap) < counts -> Lines.SAME
            gap < 0 -> if (a <= -counts && b < counts) Lines.CLOSER_ALONE_DOWN else Lines.CLOSER
            else -> if (a >= counts && b > -counts) Lines.APART_ALONE_UP else Lines.APART
        }
    }

    /** One sentence about [checkUps], oldest first and all with the same move. */
    fun trend(checkUps: List<CheckUpResult>): String {
        if (checkUps.size < ENOUGH) return "Too early to tell. This needs three check-ups with the same move."
        val alone = checkUps.map { it.movesAlone }
        val moves = lines(alone, checkUps.map { it.movesTogether }, max(2.0, alone.average() * MOVES_SAME))
        val numbers = lines(checkUps.map { remembered(it.recallAlone) }, checkUps.map { remembered(it.recallTogether) }, NUMBERS_TREND)
        return if (moves == numbers) moves.sentence else "Moves: ${moves.short}. Numbers: ${numbers.short}."
    }

    private const val SAME = "about the same"
}
