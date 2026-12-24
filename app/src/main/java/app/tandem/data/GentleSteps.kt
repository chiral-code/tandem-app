package app.tandem.data

import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Slots
import app.tandem.core.game.maxPairs
import app.tandem.core.session.Beat
import app.tandem.core.session.CuesMove
import app.tandem.core.session.Knob
import app.tandem.core.session.Suggestion

/**
 * One small step up or down in a game's own settings, for the app to offer and the person to
 * decide. One setting at a time, one step at a time, and never applied without a yes.
 */
object GentleSteps {
    /** A quicker beat is only offered once someone is used to playing on one. */
    const val BEAT_SESSIONS_FIRST = 3

    /** What may be stepped, in the order it is offered: the thinking first, then the beat. */
    fun knobs(game: Game): List<Knob> = when (game) {
        Game.SEQUENCE -> listOf(Knob.SEQUENCE_LENGTH, Knob.BEAT)
        Game.COUNT_RECALL -> listOf(Knob.RECALL_LENGTH, Knob.BEAT)
        Game.ONE_BACK -> listOf(Knob.HOW_FAR_BACK, Knob.BEAT)
        Game.RULE_SWITCH -> listOf(Knob.FLIP_EVERY, Knob.BEAT)
        Game.GO_HOLD -> listOf(Knob.BEAT)
        else -> listOf(Knob.PAIRS, Knob.BEAT)
    }

    fun suggest(s: Settings, up: Boolean, beatSessions: Int = 0): Suggestion.Step? = knobs(s.game).firstNotNullOfOrNull { knob ->
        if (knob == Knob.BEAT && up && beatSessions < BEAT_SESSIONS_FIRST) null else next(s, knob, up)?.let { Suggestion.Step(knob, up, it) }
    }

    private fun next(s: Settings, knob: Knob, up: Boolean): Int? {
        val o = s.gameOptions
        fun within(now: Int, range: IntRange, step: Int) = (now + step).takeIf { it in range }
        val more = if (up) 1 else -1
        return when (knob) {
            Knob.PAIRS -> within(s.pairs, Slots.MIN_PAIRS..s.game.maxPairs(o, s.cueLook), more)
            Knob.SEQUENCE_LENGTH -> within(o.sequenceLength, GameOptions.SEQUENCE_LENGTHS, more)
            Knob.RECALL_LENGTH -> within(o.recallLength, GameOptions.RECALL_LENGTHS, more)
            Knob.HOW_FAR_BACK -> within(o.back, GameOptions.HOW_FAR_BACK, more)
            // Fewer cues between flips, or fewer seconds on the beat, is the step up.
            Knob.FLIP_EVERY -> within(o.flipEvery, GameOptions.FLIP_EVERY, -more)
            Knob.BEAT -> if (s.cuesMove == CuesMove.ON_A_BEAT) within(Beat.clamp(s.beatSec, s.game), Beat.minFor(s.game)..Beat.MAX_SEC, -more) else null
        }
    }

    /** Only after the person says yes. */
    fun apply(s: Settings, step: Suggestion.Step): Settings {
        val o = s.gameOptions
        return when (step.knob) {
            Knob.PAIRS -> s.copy(gameOptions = o.copy(pairs = step.to))
            Knob.SEQUENCE_LENGTH -> s.copy(gameOptions = o.copy(sequenceLength = step.to))
            Knob.RECALL_LENGTH -> s.copy(gameOptions = o.copy(recallLength = step.to))
            Knob.HOW_FAR_BACK -> s.copy(gameOptions = o.copy(back = step.to))
            Knob.FLIP_EVERY -> s.copy(gameOptions = o.copy(flipEvery = step.to))
            Knob.BEAT -> s.copy(beatSec = step.to)
        }
    }

    /** "3 pairs", "a cue every 4 seconds" */
    private fun what(step: Suggestion.Step): String = when (step.knob) {
        Knob.PAIRS -> "${step.to} pairs"
        Knob.SEQUENCE_LENGTH -> "${step.to} cues at a time"
        Knob.RECALL_LENGTH -> "lists of ${step.to}"
        Knob.HOW_FAR_BACK -> if (step.to == 2) "looking back two cues" else "looking back just one cue"
        Knob.FLIP_EVERY -> "a rule flip every ${step.to} cues"
        Knob.BEAT -> "a cue every ${step.to} seconds"
    }

    fun words(step: Suggestion.Step): String =
        if (step.up) "Want to try ${what(step)} next time?" else "Something gentler next time? ${what(step).replaceFirstChar { it.uppercase() }} is a fine choice."

    fun accept(step: Suggestion.Step): String = when (step.knob) {
        Knob.PAIRS -> "Use ${step.to} pairs next time"
        Knob.SEQUENCE_LENGTH, Knob.RECALL_LENGTH -> "Use ${step.to} at a time next time"
        Knob.HOW_FAR_BACK -> if (step.to == 2) "Look back two next time" else "Look back one next time"
        Knob.FLIP_EVERY -> "Flip every ${step.to} cues next time"
        Knob.BEAT -> "Use a ${step.to}-second beat next time"
    }
}
