package app.tandem.data

import app.tandem.core.game.GameOptions
import app.tandem.core.game.Position
import app.tandem.core.game.Reps
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.program.ProgramLimits
import app.tandem.core.session.Beat
import app.tandem.core.session.RoundLength
import app.tandem.core.session.SessionGoal
import app.tandem.core.session.Suggestion

/**
 * "Easier, never harder", in one place. Settings read from storage, a saved game, a suggestion or
 * a change on any screen all pass through here before anything uses them, so no path leads past a
 * limit. Settings already inside the limits come back exactly as they were.
 */
fun ProgramLimits.apply(s: Settings): Settings {
    if (isOpen) return s
    val o = s.gameOptions
    val game = if (allows(s.game)) s.game else app.tandem.core.game.Game.entries.first(::allows)
    val fitted = s.copy(
        game = game,
        gameOptions = o.copy(
            pairs = o.pairs.atMost(maxPairs),
            sequenceLength = o.sequenceLength.atMost(maxList),
            recallLength = o.recallLength.atMost(maxList).coerceAtLeast(GameOptions.RECALL_LENGTHS.first),
            back = o.back.atMost(maxBack),
        ),
        slotMoves = allowedMoves(s.slotMoves),
        slotReps = s.slotReps.map { Reps.clamp(it.atMost(maxReps)) },
        paceSec = s.paceSec.coerceAtLeast(minPaceSec ?: 0),
        beatSec = Beat.clamp(maxOf(s.beatSec, minBeatSec ?: 0), game).let { if (minBeatSec == null) s.beatSec else it },
        roundSec = s.roundSec.atMost(maxRoundSec).coerceAtLeast(RoundLength.MIN_SEC),
        repsChallenge = s.repsChallenge && repsChallenge,
        heartCeiling = s.heartCeiling?.atMost(heartCeiling),
        position = if (seatedOnly) Position.SEATED else s.position,
    )
    // The number shown is the number that will come.
    return if (maxRounds == null) fitted else fitted.copy(cues = SessionGoal.cues(fitted.cues)?.let { limit(fitted.usualPlan()).copy(protectEnergy = false).picked(it).totalCues })
}

private fun Int.atMost(limit: Int?): Int = if (limit == null) this else minOf(this, limit)

/** Picks that aren't allowed become allowed ones, a different one for each key while they last. */
private fun ProgramLimits.allowedMoves(picked: List<String>): List<String> {
    val allowed = moves ?: return picked
    // Someone's gentle starting moves first, then the rest in the order they are listed.
    val spare = (SlotDefaults.moves + ProgramLimits.SHARED_MOVES).distinct().filter { it in allowed && it !in picked }.toMutableList()
    val any = ProgramLimits.SHARED_MOVES.firstOrNull { it in allowed } ?: return picked
    return picked.map { if (it in allowed) it else spare.removeFirstOrNull() ?: any }
}

/** An idea is only offered when taking it would stay inside the program. */
fun ProgramLimits.allowed(idea: Suggestion, s: Settings): Suggestion {
    if (isOpen) return idea
    val ok = when (idea) {
        Suggestion.None, Suggestion.RepsOff -> true
        Suggestion.TryRepsChallenge -> repsChallenge
        is Suggestion.TryNewGame -> allows(idea.game)
        is Suggestion.LighterGame -> allows(idea.game)
        is Suggestion.Step -> GentleSteps.apply(s, idea).let { apply(it) == it }
    }
    return if (ok) idea else Suggestion.None
}
