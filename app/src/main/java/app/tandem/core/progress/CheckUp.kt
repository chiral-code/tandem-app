package app.tandem.core.progress

import app.tandem.core.game.CountItems
import app.tandem.core.game.CountKind
import kotlin.random.Random

/** The three parts of a check-up, one minute each, in this order. */
enum class CheckPart(val title: String, val detail: String) {
    MOVE("Moving only", "Do your move at a pace that feels right. Tap the circle each time you finish one."),
    REMEMBER("Remembering only", "Sit and rest. Four numbers go by, then you say which they were. Three times."),
    BOTH("Both together", "Your move and the numbers at the same time. Tap each time you finish one, and keep the numbers in mind."),
}

/** One finished check-up. Moves are per minute; the shares are 0 to 1. */
data class CheckUpResult(
    val date: String,
    val moveId: String,
    val movesAlone: Int,
    val movesTogether: Int,
    val recallAlone: Double,
    val recallTogether: Double,
    val savedAtMillis: Long = 0L,
) {
    /**
     * Dual-task cost, 0 to 1: how much moving and remembering dropped from alone to together, on
     * average. Null when one of them had nothing to compare with. Doing better together counts as
     * no cost, never as less than none.
     */
    val cost: Double?
        get() {
            val parts = listOfNotNull(
                drop(movesAlone.toDouble(), movesTogether.toDouble()),
                drop(recallAlone, recallTogether),
            )
            return if (parts.size == 2) parts.average().coerceIn(0.0, 1.0) else null
        }

    private fun drop(alone: Double, together: Double): Double? = if (alone <= 0) null else (alone - together) / alone

    val percent: Int? get() = cost?.let { Math.round(it * 100).toInt() }

    /** Plain words, with no good or bad in them. */
    val words: String
        get() = when (val p = percent) {
            null -> "Not enough to compare this time"
            0 -> "Doing both was as easy as one at a time"
            else -> "Doing both took about $p% off"
        }
}

object CheckUp {
    const val LISTS = 3
    const val LIST_LENGTH = 4
    const val ITEM_SEC = 5

    /** Every part lasts the same, so moves per minute can be compared without any sums. */
    const val PART_SEC = LISTS * LIST_LENGTH * ITEM_SEC
    const val MONTH_DAYS = 28L

    val items = CountItems.of(CountKind.NUMBERS)

    /** Numbers for one part: whole lists, and never the same number twice in one list. */
    fun lists(random: Random = Random.Default): List<List<Int>> =
        List(LISTS) { items.indices.shuffled(random).take(LIST_LENGTH) }
}

/**
 * Runs the three parts. No clocks: the screen says when time has passed. Nothing is kept unless
 * all three parts are finished.
 */
class CheckUpRun(private val random: Random = Random.Default) {
    enum class Step { READY, GOING, RECALL, REST, DONE }

    var part: CheckPart = CheckPart.MOVE
        private set
    var step: Step = Step.READY
        private set
    private var lists = CheckUp.lists(random)
    private var list = 0
    private var seconds = 0
    private val moves = mutableMapOf<CheckPart, Int>()
    private val shares = mutableMapOf<CheckPart, MutableList<Double>>()

    /** The number showing now, or null when this part has none. */
    val item: Int? get() = if (step != Step.GOING || part == CheckPart.MOVE) null else lists[list][(seconds % LIST_SEC) / CheckUp.ITEM_SEC]

    /** Changes whenever a new number appears, even the same one twice. */
    val itemCount: Int get() = seconds / CheckUp.ITEM_SEC

    val expected: List<Int> get() = lists[list]

    fun start() {
        if (step == Step.READY || step == Step.REST) {
            if (step == Step.REST) part = CheckPart.entries[part.ordinal + 1]
            lists = CheckUp.lists(random)
            list = 0
            seconds = 0
            step = Step.GOING
        }
    }

    fun tap() {
        if (step == Step.GOING && part != CheckPart.REMEMBER) moves[part] = (moves[part] ?: 0) + 1
    }

    fun secondPassed() {
        if (step != Step.GOING) return
        seconds++
        if (part == CheckPart.MOVE) {
            if (seconds >= CheckUp.PART_SEC) finishPart()
        } else if (seconds % LIST_SEC == 0) {
            step = Step.RECALL
        }
    }

    /** [share] is 0 to 1. "Show me" counts as whatever was picked before it, which may be nothing. */
    fun recalled(share: Double) {
        if (step != Step.RECALL) return
        shares.getOrPut(part) { mutableListOf() } += share
        if (list + 1 < CheckUp.LISTS) {
            list++
            step = Step.GOING
        } else finishPart()
    }

    private fun finishPart() {
        step = if (part == CheckPart.BOTH) Step.DONE else Step.REST
    }

    fun result(date: String, moveId: String, now: Long): CheckUpResult? = if (step != Step.DONE) null else CheckUpResult(
        date, moveId,
        movesAlone = moves[CheckPart.MOVE] ?: 0,
        movesTogether = moves[CheckPart.BOTH] ?: 0,
        recallAlone = shares[CheckPart.REMEMBER]?.average() ?: 0.0,
        recallTogether = shares[CheckPart.BOTH]?.average() ?: 0.0,
        savedAtMillis = now,
    )

    private companion object {
        const val LIST_SEC = CheckUp.LIST_LENGTH * CheckUp.ITEM_SEC
    }
}
