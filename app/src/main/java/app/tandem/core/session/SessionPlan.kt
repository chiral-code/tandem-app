package app.tandem.core.session

import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.checkin.ProtectEnergy
import app.tandem.core.game.Game
import app.tandem.core.game.Slots

/** The knobs for one session. */
data class SessionPlan(
    val game: Game,
    val repsChallenge: Boolean,
    val rounds: Int = 5,
    val cuesPerRound: Int = CUES_PER_ROUND,
    /** Quiet pause after a cue is done, before the next one fades in. Not used on a beat. */
    val pauseBetweenCuesSec: Int = Pace.DEFAULT_SEC,
    /** The Ready button unlocks after this much rest. */
    val minRestSec: Int = 60,
    /** How many keys are in play: 2, 3 or 4. */
    val pairs: Int = 3,
    val maxReps: Int = 2,
    /** "How much today?": a number of cues, which is the whole session, or a time, which is only a gentle note. */
    val goal: SessionGoal? = null,
    /** Seconds from one cue to the next when cues come on a beat, or null when each waits for a tap. */
    val beatSec: Int? = null,
    /** How long a round lasts on a beat. */
    val roundSec: Int = RoundLength.DEFAULT_SEC,
    /** How many things to hold in mind, for Sequence and Count and Recall. Zero for the other games. */
    val listLength: Int = 0,
    /** Ask "what were they, in order?" */
    val recall: Boolean = false,
    /** How much gentler than usual the day asked for. Zero on a usual day. */
    val gentleness: Int = 0,
    /** A program's session cap. The session ends after the round in which it is reached. */
    val maxMinutes: Int? = null,
    /** Rest down to this heart rate, when a sensor is connected. */
    val heartCeiling: Int? = null,
    /** The minimum rest was made longer by a program or a hard day, so nothing opens it sooner. */
    val restLongerOnPurpose: Boolean = false,
    /** "Protect my energy": the session ends at its time, after the cue in hand, and more is never offered. */
    val protectEnergy: Boolean = false,
    /** A program's limit on how many times someone plays between rests. */
    val mostRounds: Int? = null,
    /** With a picked number of cues: how many come before each rest, adding up to that number. */
    val stretches: List<Int>? = null,
) {
    init {
        require(pairs in Slots.MIN_PAIRS..Slots.MAX_PAIRS) { "pairs must be ${Slots.MIN_PAIRS}..${Slots.MAX_PAIRS}" }
    }

    val onABeat: Boolean get() = beatSec != null

    private val usualCues: Int get() = if (protectEnergy) ProtectEnergy.CUES_PER_ROUND else CUES_PER_ROUND

    /** How many cues come before the rest that ends this [round]. */
    fun cuesIn(round: Int): Int = stretches?.getOrNull(round - 1) ?: cuesPerRound

    /** Every cue of the session, however many rests there are. */
    val totalCues: Int get() = stretches?.sum() ?: (rounds * cuesPerRound)

    /** Time, not a number of cues, is what this session goes by. */
    private val byTime: Boolean get() = protectEnergy || goal is SessionGoal.Minutes

    /** "Cue 9 of 10", counted through the whole session, or only "Cue 9" when it goes by time. */
    fun cueWords(round: Int, index: Int): String {
        val number = (1 until round).sumOf(::cuesIn) + index
        return if (byTime) "Cue $number" else "Cue $number of $totalCues"
    }

    /** What is ahead, shown with the pairs: "10 cues", or the time. */
    val lengthWords: String
        get() = when {
            protectEnergy -> maxMinutes?.let(ProtectEnergy::minuteWords).orEmpty()
            goal is SessionGoal.Minutes -> goal.words
            else -> SessionGoal.Cues(totalCues).words
        }

    /**
     * Fits the session to what was picked under "How much today?". A number of cues is the whole
     * session: exactly that many, then it ends. A longer one is shared out evenly between rests, and a
     * few cues left over join the others. They get a rest of their own on a beat, on a harder day or in
     * a program, so nobody goes longer without one than was set.
     */
    fun picked(goal: SessionGoal?): SessionPlan {
        if (protectEnergy) return copy(goal = null)
        if (goal !is SessionGoal.Cues) return copy(goal = goal)
        val each = cuesPerRound
        val count = minOf(goal.count, (mostRounds ?: Int.MAX_VALUE / each) * each)
        val roundedUp = (count + each - 1) / each
        val shared = if (game == Game.COUNT_RECALL) {
            // Lists stay whole, except the last when the number runs out.
            List(roundedUp) { minOf(each, count - it * each) }
        } else {
            val parts = if (onABeat || restLongerOnPurpose) roundedUp else ((count + each / 2) / each).coerceAtLeast(1)
            List(parts) { count / parts + if (it < count % parts) 1 else 0 }
        }
        return copy(goal = goal, rounds = shared.size, stretches = shared)
    }

    /** Count and Recall asks after every list, not only at the end of a round. */
    val recallEvery: Int get() = if (game == Game.COUNT_RECALL) listLength else 0

    /** On a beat a sequence shows its cues for a beat each, then gives a beat for each step. */
    private val beatsPerCue: Int get() = if (game == Game.SEQUENCE) 2 * listLength.coerceAtLeast(1) else 1

    /** Fills in how many cues a round holds: by time on a beat, and always whole lists in Count and Recall. */
    fun sized(mostCues: Int = CUES_PER_ROUND): SessionPlan {
        val tapCues = minOf(mostCues, usualCues)
        val cues = beatSec?.let { Beat.cuesIn(roundSec, it, beatsPerCue) } ?: tapCues
        if (game != Game.COUNT_RECALL) return copy(cuesPerRound = cues)
        val list = listLength.coerceAtLeast(1)
        val lists = when {
            protectEnergy -> 1
            onABeat -> (cues / list).coerceAtLeast(1)
            tapCues < CUES_PER_ROUND -> LISTS_PER_ROUND - 1
            else -> LISTS_PER_ROUND
        }
        return copy(cuesPerRound = lists * list)
    }

    companion object {
        const val CUES_PER_ROUND = 8
        const val LISTS_PER_ROUND = 3
    }
}

/** One line on the "Adjusted for today" screen. */
data class Adjustment(val knob: String, val today: String)

data class AdjustedPlan(
    val plan: SessionPlan,
    val changes: List<Adjustment>,
    /** On a clear, good-energy day the app may offer, never apply, a little more. */
    val offerMoreChallenge: Boolean,
    /** On a hard day the app may offer, never apply, a lighter game. */
    val lighterGame: Game? = null,
)

/**
 * Fits the session to the day. Low energy or fog only ever makes a session
 * gentler. It never switches the game; it may offer a lighter one.
 * Nothing here is a score and nothing is held against anyone.
 */
object DayAdjuster {
    /** The longest list on a foggy or low-energy day. */
    const val SHORT_LIST = 3

    fun adjust(usual: SessionPlan, energy: Energy?, fog: Fog?): AdjustedPlan {
        val gentleness = (energy?.gentleness ?: 0) + (fog?.gentleness ?: 0)
        var plan = usual.copy(gentleness = gentleness)
        val changes = mutableListOf<Adjustment>()

        /** Never a quicker beat than usual, and no slower than the slowest there is. */
        fun beatAtLeast(sec: Int): Int? = plan.beatSec?.let { maxOf(it, minOf(sec, Beat.MAX_SEC)) }

        if (gentleness >= 1) {
            plan = plan.copy(
                pauseBetweenCuesSec = maxOf(plan.pauseBetweenCuesSec, usual.pauseBetweenCuesSec + 1),
                minRestSec = maxOf(plan.minRestSec, usual.minRestSec + 15),
                restLongerOnPurpose = true,
                beatSec = beatAtLeast((usual.beatSec ?: 0) + 1),
            )
        }
        if (gentleness >= 2) {
            plan = plan.copy(
                pauseBetweenCuesSec = maxOf(plan.pauseBetweenCuesSec, 5),
                pairs = minOf(plan.pairs, 2),
                rounds = minOf(plan.rounds, 4),
                minRestSec = maxOf(plan.minRestSec, 90),
                repsChallenge = false,
                beatSec = beatAtLeast(5),
                listLength = minOf(plan.listLength, SHORT_LIST),
            )
        }
        if (gentleness >= 3) {
            plan = plan.copy(
                pauseBetweenCuesSec = maxOf(plan.pauseBetweenCuesSec, 6),
                rounds = minOf(plan.rounds, 3),
                cuesPerRound = minOf(plan.cuesPerRound, 6),
                beatSec = beatAtLeast(6),
                roundSec = minOf(plan.roundSec, 30),
            )
        }
        // A slower beat or a shorter list holds a different number of cues.
        if (plan.onABeat || plan.game == Game.COUNT_RECALL) {
            plan = plan.sized(mostCues = if (gentleness >= 3) 6 else SessionPlan.CUES_PER_ROUND)
        }

        if (!plan.onABeat && plan.pauseBetweenCuesSec != usual.pauseBetweenCuesSec) {
            changes += Adjustment("Pace", "${plan.pauseBetweenCuesSec} s rest between cues, more than usual")
        }
        if (plan.beatSec != usual.beatSec) {
            changes += Adjustment("Beat", "A cue every ${plan.beatSec} s, slower than usual")
        }
        if (plan.pairs != usual.pairs && plan.game != Game.COUNT_RECALL) {
            changes += Adjustment("Pairs in play", "${plan.pairs}, fewer")
        }
        if (plan.listLength != usual.listLength) {
            changes += Adjustment("Cues to remember", "${plan.listLength} at a time, fewer")
        }
        if (plan.totalCues < usual.totalCues && !plan.protectEnergy) {
            changes += Adjustment("Cues", "Up to ${plan.totalCues}, or the number you picked")
        }
        if (plan.onABeat) {
            if (plan.roundSec != usual.roundSec) changes += Adjustment("Time before a rest", "${plan.roundSec} s, shorter")
        } else if (plan.cuesPerRound < usual.cuesPerRound) {
            changes += Adjustment("Cues before a rest", "About ${plan.cuesPerRound}, fewer")
        }
        if (plan.minRestSec != usual.minRestSec) {
            changes += Adjustment("Minimum rest", "${formatClock(plan.minRestSec)}, longer")
        }
        if (plan.repsChallenge != usual.repsChallenge) {
            changes += Adjustment("Reps challenge", "Off today, one rep per cue")
        }

        val lighter = if (gentleness >= 2) usual.game.lighter() else null
        // The reps challenge needs a tap for each rep, so it isn't offered on a beat.
        val canAddReps = !usual.repsChallenge && !usual.onABeat && usual.game != Game.COUNT_RECALL
        val offerMore = !usual.protectEnergy && energy == Energy.GOOD && fog == Fog.CLEAR && canAddReps
        return AdjustedPlan(plan, changes, offerMore, lighter)
    }

    fun formatClock(seconds: Int): String =
        String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}
