package app.tandem.core.program

import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Reps
import app.tandem.core.game.Slots
import app.tandem.core.heart.HeartGate
import app.tandem.core.moves.AdaptiveSet
import app.tandem.core.moves.RehabSet
import app.tandem.core.session.AdjustedPlan
import app.tandem.core.session.Beat
import app.tandem.core.session.Pace
import app.tandem.core.session.RoundLength
import app.tandem.core.session.SessionPlan
import kotlinx.serialization.Serializable

/**
 * What a program allows. Null means "not limited". Every limit only ever holds a session back:
 * someone can always do less, go slower, rest longer, sit down, skip or stop.
 *
 * It holds settings only: no name, no code, no dates and no results, so it can travel as a
 * program code (see [ProgramCode]).
 */
@Serializable
data class ProgramLimits(
    /** The games that may be played. */
    val games: Set<Game>? = null,
    /** The exercises that may be picked, by id. Only moves every phone has, never someone's own. */
    val moves: Set<String>? = null,
    val seatedOnly: Boolean = false,
    val maxPairs: Int? = null,
    /** Sequence, and Count and Recall. */
    val maxList: Int? = null,
    /** One Back: how many cues back. */
    val maxBack: Int? = null,
    /** The shortest rest between cues, in seconds. */
    val minPaceSec: Int? = null,
    /** The quickest beat, in seconds from cue to cue. */
    val minBeatSec: Int? = null,
    val maxReps: Int? = null,
    val repsChallenge: Boolean = true,
    /** The least rest between rounds, in seconds. */
    val minRestSec: Int? = null,
    val maxRounds: Int? = null,
    /** The longest round on a beat, in seconds. */
    val maxRoundSec: Int? = null,
    /** The session ends after the round in which this time is reached. */
    val maxSessionMin: Int? = null,
    /** For the clinician's report only. The person never sees a count of missed sessions. */
    val sessionsPerWeek: Int? = null,
    /** Beats per minute, for the heart-rate gate. */
    val heartCeiling: Int? = null,
) {
    val isOpen: Boolean get() = this == NONE

    /** Every number inside its range and nothing impossible, whatever was typed, pasted or stored. */
    fun sane(): ProgramLimits = copy(
        games = games?.takeIf { it.isNotEmpty() && it.size < Game.entries.size },
        moves = moves?.filter { it in SHARED_MOVES }?.toSet()?.takeIf { it.isNotEmpty() },
        maxPairs = maxPairs?.coerceIn(PAIRS),
        maxList = maxList?.coerceIn(LIST),
        maxBack = maxBack?.coerceIn(GameOptions.HOW_FAR_BACK),
        minPaceSec = minPaceSec?.coerceIn(PACE),
        minBeatSec = minBeatSec?.coerceIn(BEAT),
        maxReps = maxReps?.coerceIn(Reps.MIN, Reps.MAX),
        minRestSec = minRestSec?.coerceIn(REST),
        maxRounds = maxRounds?.coerceIn(ROUNDS),
        maxRoundSec = maxRoundSec?.coerceIn(ROUND_SEC),
        maxSessionMin = maxSessionMin?.coerceIn(SESSION_MIN),
        sessionsPerWeek = sessionsPerWeek?.coerceIn(PER_WEEK),
        heartCeiling = heartCeiling?.coerceIn(HEART),
    )

    fun allows(game: Game): Boolean = games == null || game in games

    fun allowsMove(id: String): Boolean = moves == null || id in moves

    /** The quickest beat for [game], which may need longer anyway. */
    fun quickestBeat(game: Game): Int = maxOf(Beat.minFor(game), minBeatSec ?: 0)

    /** The parts of a session that aren't settings: rounds, rest and the time cap. */
    fun limit(plan: SessionPlan): SessionPlan = plan.copy(
        rounds = minOf(plan.rounds, maxRounds ?: plan.rounds),
        mostRounds = maxRounds,
        minRestSec = maxOf(plan.minRestSec, minRestSec ?: 0),
        maxMinutes = listOfNotNull(plan.maxMinutes, maxSessionMin).minOrNull(),
        heartCeiling = HeartGate.ceiling(plan.heartCeiling, heartCeiling),
        restLongerOnPurpose = plan.restLongerOnPurpose || minRestSec != null,
        repsChallenge = plan.repsChallenge && repsChallenge,
    )

    /** An offer for today is only made when the program allows it. */
    fun limit(day: AdjustedPlan): AdjustedPlan = day.copy(
        offerMoreChallenge = day.offerMoreChallenge && repsChallenge,
        lighterGame = day.lighterGame?.takeIf(::allows),
    )

    /** Every limit in plain words, for the person and the clinician alike. */
    fun inWords(moveName: (String) -> String? = { null }): List<String> = listOfNotNull(
        games?.let { g -> "Games: " + Game.entries.filter { it in g }.joinToString(", ") { it.title } },
        moves?.let { m -> "Exercises: " + SHARED_MOVES.filter { it in m }.joinToString(", ") { moveName(it) ?: it } },
        "Seated only".takeIf { seatedOnly },
        maxPairs?.let { "Up to $it pairs" },
        maxList?.let { "Lists of up to $it to remember" },
        maxBack?.let { if (it == 1) "One Back looks back one cue" else "One Back looks back up to two cues" },
        minPaceSec?.let { "At least ${Pace.words(it)} between cues" },
        minBeatSec?.let { "On a beat, at least $it seconds from cue to cue" },
        maxReps?.let { "Up to ${Reps.words(it)} per cue" },
        "No reps challenge".takeIf { !repsChallenge },
        minRestSec?.let { "At least ${clock(it)} of rest between rounds" },
        maxRounds?.let { if (it == 1) "1 round a session" else "Up to $it rounds a session" },
        maxRoundSec?.let { "On a beat, rounds of up to $it seconds" },
        maxSessionMin?.let { "Up to $it minutes a session" },
        sessionsPerWeek?.let { if (it == 1) "Planned: 1 session a week" else "Planned: $it sessions a week" },
        heartCeiling?.let { "Heart-rate ceiling: $it beats a minute" },
    )

    private fun clock(sec: Int) = if (sec % 60 == 0) (sec / 60).let { if (it == 1) "1 minute" else "$it minutes" } else "$sec seconds"

    companion object {
        val NONE = ProgramLimits()

        val PAIRS = Slots.MIN_PAIRS..Slots.MAX_PAIRS

        /** Count and Recall can't go under three, so a limit doesn't either. */
        val LIST = GameOptions.RECALL_LENGTHS
        /** A least rest of 0 would be no limit at all. */
        val PACE = 1..Pace.MAX_SEC
        val BEAT = Beat.MIN_SEC..Beat.MAX_SEC
        val REST = 60..300
        val ROUNDS = 1..5
        val ROUND_SEC = RoundLength.MIN_SEC..RoundLength.MAX_SEC
        val SESSION_MIN = 5..60
        val PER_WEEK = 1..7
        val HEART = 70..180

        /** Moves that come with every copy of Tandem, in the order they are listed. */
        val SHARED_MOVES: List<String> = (RehabSet.all + AdaptiveSet.all).map { it.id }.distinct()
    }
}
