package app.tandem.core.session

import app.tandem.core.game.GameCue
import app.tandem.core.game.GameCueGenerator
import app.tandem.core.game.GameOptions

enum class Phase {
    /** Before the first round: the pairs, then Start when you're ready. */
    INTRO,

    /** A cue is on screen, waiting for reps to be confirmed. */
    CUE,

    /** A quiet pause after a finished cue. The app moves on by itself. */
    PAUSE,

    /** "What were they, in order?" Waits for the person, however long they take. */
    RECALL,

    /** Rest between rounds. Only the person's Ready ends it. */
    REST,

    /** Session over, either finished or stopped. */
    DONE,
}

data class RoundResult(
    val done: Int,
    val skipped: Int,
    /** The share recalled in order, 0 to 1, or null when nothing was asked or "Show me" gave the answer. */
    val recall: Double? = null,
    /** How many were asked for. */
    val recallLength: Int? = null,
) {
    val total: Int get() = done + skipped
    val doneShare: Double get() = if (total == 0) 0.0 else done.toDouble() / total
}

data class SessionState(
    val phase: Phase,
    val round: Int,
    val cueIndex: Int,
    val cue: GameCue?,
    val repsDone: Int,
    /** Sequence: the cues are still showing, before "Got it". */
    val memorizing: Boolean = false,
    val roundDone: Int = 0,
    val roundSkipped: Int = 0,
    val results: List<RoundResult> = emptyList(),
    val fullRounds: Int = 0,
    val stoppedEarly: Boolean = false,
    val feltWorse: Boolean = false,
    /** The picked cues all came, or it was ended by choice after the picked time: a whole session, not a short one. */
    val goalMet: Boolean = false,
    /** What has shown since the last recall card (or the start of the round), oldest first. */
    val recent: List<Int> = emptyList(),
    val recalls: List<Double> = emptyList(),
    /** Which cues of this round were let go with Skip, by their number. */
    val skipped: Set<Int> = emptySet(),
    /** Start was tapped. Until then someone has only looked at their pairs. */
    val begun: Boolean = false,
)

/**
 * A game session as a small state machine. No clocks in here: the screen
 * handles pause timing, hold cues and the rest gate, so this stays easy to test.
 * A round never starts on its own after rest.
 */
class SessionEngine(
    val plan: SessionPlan,
    val options: GameOptions = GameOptions(pairs = plan.pairs),
    private val generator: GameCueGenerator = GameCueGenerator(),
) {
    var state: SessionState = SessionState(Phase.INTRO, 1, 1, null, 0)
        private set

    private fun newCue(previous: GameCue?, index: Int): GameCue =
        generator.next(plan.game, options, plan.pairs, plan.repsChallenge, plan.maxReps, previous, index)

    private fun cueState(base: SessionState, cue: GameCue, index: Int) = base.copy(
        phase = Phase.CUE,
        cueIndex = index,
        cue = cue,
        repsDone = 0,
        memorizing = plan.game == app.tandem.core.game.Game.SEQUENCE,
        recent = base.recent + cue.shown.first(),
    )

    /** Leave the intro and show the first cue. */
    fun begin(): SessionState {
        val s = state
        if (s.phase != Phase.INTRO) return s
        state = cueState(s.copy(begun = true), newCue(null, 1), 1)
        return state
    }

    /**
     * One tap or "done". Sequence: the first one hides the cues. A cue with
     * nothing to do (the first One Back cue) moves on. A tap on a hold cue is
     * let go quietly: never commented on, only counted for suggestions.
     */
    fun confirmRep(): SessionState {
        val s = state
        val cue = s.cue ?: return s
        if (s.phase != Phase.CUE) return s
        state = when {
            s.memorizing -> s.copy(memorizing = false)
            cue.hold -> s.copy(phase = Phase.PAUSE, roundSkipped = s.roundSkipped + 1)
            cue.needed == 0 -> s.copy(phase = Phase.PAUSE, roundDone = s.roundDone + 1)
            s.repsDone + 1 >= cue.needed -> s.copy(phase = Phase.PAUSE, repsDone = cue.needed, roundDone = s.roundDone + 1)
            else -> s.copy(repsDone = s.repsDone + 1)
        }
        return state
    }

    /** A hold cue's time is up and the person stayed still: that's the cue done. */
    fun holdPassed(): SessionState {
        val s = state
        if (s.phase != Phase.CUE || s.cue?.hold != true) return s
        state = s.copy(phase = Phase.PAUSE, roundDone = s.roundDone + 1)
        return state
    }

    /** Let this cue go. Never commented on, only counted for suggestions. */
    fun skipCue(): SessionState {
        val s = state
        if (s.phase != Phase.CUE) return s
        state = s.copy(phase = Phase.PAUSE, roundSkipped = s.roundSkipped + 1, memorizing = false, skipped = s.skipped + s.cueIndex)
        return state
    }

    /** Another cue follows this one, rather than the recall card, a rest or the end. */
    val nextIsCue: Boolean
        get() = state.cueIndex < plan.cuesIn(state.round) && !(plan.recall && plan.recallEvery > 0 && state.cueIndex % plan.recallEvery == 0)

    /** After the pause: next cue, or rest, or done. */
    fun advance(): SessionState {
        val s = state
        if (s.phase != Phase.PAUSE) return s
        val roundOver = s.cueIndex >= plan.cuesIn(s.round)
        val listOver = plan.recallEvery > 0 && s.cueIndex % plan.recallEvery == 0
        state = when {
            plan.recall && (roundOver || listOver) -> s.copy(phase = Phase.RECALL, repsDone = 0, memorizing = false)
            roundOver -> endRound(s)
            else -> cueState(s, newCue(s.cue, s.cueIndex + 1), s.cueIndex + 1)
        }
        return state
    }

    private fun partRound(s: SessionState) = RoundResult(
        s.roundDone,
        s.roundSkipped,
        recall = s.recalls.takeIf { it.isNotEmpty() }?.average(),
        recallLength = recallExpected.size.takeIf { s.recalls.isNotEmpty() },
    )

    private fun endRound(s: SessionState): SessionState = s.copy(
        phase = if (s.round < plan.rounds) Phase.REST else Phase.DONE,
        results = s.results + partRound(s),
        fullRounds = s.fullRounds + 1,
        // Every picked cue has come. Some may have been skipped, and that is fine.
        goalMet = s.round >= plan.rounds && (plan.goal as? SessionGoal.Cues)?.let { plan.totalCues >= it.count } == true,
        roundDone = 0,
        roundSkipped = 0,
        repsDone = 0,
        memorizing = false,
        recent = emptyList(),
        recalls = emptyList(),
        skipped = emptySet(),
    )

    /** What the recall card asks for: the list, the sequence, or the last few cues. */
    val recallExpected: List<Int>
        get() = when (plan.game) {
            app.tandem.core.game.Game.SEQUENCE -> state.cue?.shown.orEmpty()
            app.tandem.core.game.Game.COUNT_RECALL -> state.recent.takeLast(plan.listLength.coerceAtLeast(1))
            else -> state.recent.takeLast(app.tandem.core.game.Recall.LAST_FEW)
        }

    /**
     * Whether the card asks for a cue that was skipped. It showed, so it is part of the list:
     * leaving it out would mean remembering which ones were skipped as well.
     */
    val recallIncludesSkipped: Boolean
        get() {
            val cues = if (plan.game == app.tandem.core.game.Game.SEQUENCE) 1 else recallExpected.size
            return state.skipped.any { it > state.cueIndex - cues }
        }

    /** The recall card is finished. [share] is null after "Show me", which is never held against anyone. */
    fun finishRecall(share: Double?): SessionState {
        val s = state
        if (s.phase != Phase.RECALL) return s
        val asked = s.copy(recalls = s.recalls + listOfNotNull(share))
        state = asked
        state = if (s.cueIndex >= plan.cuesIn(s.round)) endRound(asked) else cueState(asked.copy(recent = emptyList()), newCue(s.cue, s.cueIndex + 1), s.cueIndex + 1)
        return state
    }

    /**
     * On a beat, the current cue's time is up. A sequence first goes from looking to doing, then
     * step by step; everything else goes straight to the next cue. Passing is never commented on.
     */
    fun beatPassed(): SessionState {
        val s = state
        val cue = s.cue ?: return s
        if (s.phase != Phase.CUE) return s
        state = when {
            s.memorizing -> s.copy(memorizing = false)
            plan.game == app.tandem.core.game.Game.SEQUENCE && s.repsDone + 1 < cue.needed -> s.copy(repsDone = s.repsDone + 1)
            else -> s.copy(phase = Phase.PAUSE, roundDone = s.roundDone + 1)
        }
        return if (state.phase == Phase.PAUSE) advance() else state
    }

    /** How long the current cue, or this step of it, stays on a beat. */
    val beatSeconds: Int
        get() = (plan.beatSec ?: 0) * if (state.memorizing) plan.listLength.coerceAtLeast(1) else 1

    /** The person says they are ready. Only from REST. A new round starts fresh. */
    fun ready(): SessionState {
        val s = state
        if (s.phase != Phase.REST) return s
        state = cueState(s.copy(round = s.round + 1), newCue(null, 1), 1)
        return state
    }

    /**
     * Stop any time. A part-done round still counts what was done. Stopping once the picked
     * cues are done, or with [timeUp], is finishing as planned, not stopping early.
     */
    fun stop(feltWorse: Boolean = false, timeUp: Boolean = false): SessionState {
        val s = state
        if (s.phase == Phase.DONE) return s
        val partial = s.roundDone + s.roundSkipped
        val results = if (partial > 0) s.results + partRound(s) else s.results
        state = s.copy(
            phase = Phase.DONE,
            results = results,
            roundDone = 0,
            roundSkipped = 0,
            stoppedEarly = feltWorse || !(timeUp || cueGoalMet),
            feltWorse = feltWorse,
            goalMet = !feltWorse && (timeUp || cueGoalMet),
            recent = emptyList(),
            recalls = emptyList(),
        )
        return state
    }

    /** Rounds played to the end. A part-done round is not one. */
    val roundsCompleted: Int get() = state.fullRounds

    val cuesDone: Int get() = state.results.sumOf { it.done }

    /** Looking at the pairs and leaving is not a session. Feeling worse is always worth keeping. */
    val countsAsSession: Boolean get() = state.begun || state.feltWorse

    /** The picked number of cues is done, counting the round in progress. Skipped cues don't count. */
    val cueGoalMet: Boolean
        get() = (plan.goal as? SessionGoal.Cues)?.let { cuesDone + state.roundDone >= it.count } ?: false
}
