package app.tandem.data

import app.tandem.core.game.CountKind
import app.tandem.core.game.CueLook
import app.tandem.core.game.Game
import app.tandem.core.game.GameCueGenerator
import app.tandem.core.game.GameFormatter
import app.tandem.core.game.GameOptions
import app.tandem.core.game.PairDirection
import app.tandem.core.game.PairKind
import app.tandem.core.game.Recall
import app.tandem.core.game.Reps
import app.tandem.core.game.SEATED_REACHES
import app.tandem.core.game.Slots
import app.tandem.core.game.canBeJustColor
import app.tandem.core.session.Beat
import app.tandem.core.session.CuesMove
import app.tandem.core.session.Pace
import app.tandem.core.session.SessionGoal

/** What tapping some words of the story changes. */
enum class StoryChoice { OWN, CUES, PAIRS, EXERCISE, LOOK, VOICE, PACE, MOVING, EXTRAS }

/** Some words, and the choice behind them when they can be tapped. [slot] says which pair, for exercises. */
data class StoryPart(val text: String, val choice: StoryChoice? = null, val slot: Int = 0)

/** One sentence or two. [slot] is set when the line is about one pair, so its cue can be drawn beside it. */
data class StoryLine(val parts: List<StoryPart>, val slot: Int? = null) {
    val text: String get() = parts.joinToString("") { it.text }
}

/**
 * A game written out in plain sentences, for the page that opens from a QR code. The game designer
 * webpage writes the same sentences in JavaScript; a test compares the two.
 */
object GameStory {

    fun tell(setup: GameSetup, seated: Boolean = false, moveName: (String) -> String?): List<StoryLine> {
        val o = setup.gameOptions
        val game = setup.game
        val oneMove = game == Game.COUNT_RECALL
        val onABeat = setup.cuesMove == CuesMove.ON_A_BEAT
        fun name(i: Int) = moveName(setup.moves.getOrElse(i) { "" }) ?: "a gentle move"

        return buildList {
            add(line(StoryPart("${game.title}. ${game.detail}")))
            own(game, o, seated)?.let { add(StoryLine(it)) }
            if (oneMove) {
                add(line(StoryPart("Keep "), StoryPart(name(0), StoryChoice.EXERCISE), StoryPart(" going the whole time.")))
            } else {
                add(line(StoryPart("There are "), StoryPart("${setup.pairs} pairs", StoryChoice.PAIRS), StoryPart(" to remember.")))
                Slots.build(setup.pairs).forEach { s ->
                    val key = GameFormatter.exerciseKeyWords(game, o, s, setup.cueLook) + if (game == Game.PATTERNS) " pattern" else ""
                    add(
                        StoryLine(
                            if (game == Game.GO_HOLD && s.index == GameCueGenerator.holdSlot(setup.pairs)) {
                                listOf(StoryPart("$key means hold still."))
                            } else {
                                listOfNotNull(
                                    StoryPart("$key means "),
                                    StoryPart(name(s.index), StoryChoice.EXERCISE, s.index),
                                    StoryPart(", ").takeIf { !onABeat },
                                    StoryPart(Reps.words(Reps.clamp(setup.reps.getOrElse(s.index) { 1 })), StoryChoice.PAIRS).takeIf { !onABeat },
                                    StoryPart("."),
                                )
                            },
                            slot = s.index,
                        ),
                    )
                }
            }
            SessionGoal.cues(setup.cues)?.let { add(line(StoryPart("The game is "), StoryPart(it.words, StoryChoice.CUES), StoryPart(" long."))) }
            add(StoryLine(cues(setup)))
            add(StoryLine(pace(setup)))
            add(line(StoryPart("Extras: "), StoryPart(extras(setup), StoryChoice.EXTRAS), StoryPart(".")))
        }
    }

    /** How this person moves and answers. It is theirs, so it never comes with a game. */
    fun moving(seated: Boolean, byVoice: Boolean): StoryLine = line(
        StoryPart("You are "),
        StoryPart(if (seated) "seated" else "rolling or walking", StoryChoice.MOVING),
        StoryPart(", and you "),
        StoryPart(if (byVoice) "say \u201cdone\u201d" else "tap the screen", StoryChoice.MOVING),
        StoryPart(" when you finish a cue."),
    )

    private fun line(vararg parts: StoryPart) = StoryLine(parts.toList())

    private fun own(game: Game, o: GameOptions, seated: Boolean): List<StoryPart>? = when (game) {
        Game.REMEMBER_PAIR -> {
            val other = if (o.pairKind == PairKind.COLOR_LETTER) "letter" else "shape"
            val seesColor = o.direction == PairDirection.BY_COLOR
            listOf(
                StoryPart("Each pair is "),
                StoryPart("a color and a $other", StoryChoice.OWN),
                StoryPart(". You see "),
                StoryPart(if (seesColor) "the color" else "the $other", StoryChoice.OWN),
                StoryPart(" and recall the ${if (seesColor) other else "color"}."),
            )
        }
        Game.SEQUENCE -> listOf(StoryPart("You remember "), StoryPart("${o.sequenceLength} cues", StoryChoice.OWN), StoryPart(" at a time."))
        Game.ONE_BACK -> listOf(StoryPart("You look back "), StoryPart(if (o.back == 1) "one cue" else "two cues", StoryChoice.OWN), StoryPart("."))
        Game.COUNT_RECALL -> {
            val items = when (o.countKind) {
                CountKind.NUMBERS -> "Numbers"
                CountKind.LETTERS -> "Letters"
                CountKind.BOTH -> "Numbers and letters"
            }
            listOf(StoryPart(items, StoryChoice.OWN), StoryPart(" go by, and you remember "), StoryPart("${o.recallLength} at a time", StoryChoice.OWN), StoryPart("."))
        }
        Game.RULE_SWITCH -> listOf(StoryPart("The rule flips "), StoryPart("every ${o.flipEvery} cues", StoryChoice.OWN), StoryPart("."))
        Game.GAME_ROOM -> when {
            seated -> listOf(StoryPart("Seated, the spots come to you: reach ${list(SEATED_REACHES.take(o.spotCount))}."))
            o.namedSpots.isEmpty() -> listOf(StoryPart("First, "), StoryPart("name the spots in your room", StoryChoice.OWN), StoryPart("."))
            else -> listOf(StoryPart("The spots are "), StoryPart(list(o.namedSpots), StoryChoice.OWN), StoryPart("."))
        }
        else -> null
    }

    private fun cues(s: GameSetup): List<StoryPart> {
        val voice = if (s.cueVoice == CueVoice.VOICE_ONLY && !s.game.canBeVoiceOnly) CueVoice.SCREEN_AND_VOICE else s.cueVoice
        val how = when (voice) {
            CueVoice.SCREEN -> "on the screen"
            CueVoice.SCREEN_AND_VOICE -> "on the screen and out loud"
            CueVoice.VOICE_ONLY -> "out loud only"
        }
        val look = if (s.game.canBeJustColor(s.gameOptions)) {
            listOf(StoryPart(", as "), StoryPart(if (s.cueLook == CueLook.JUST_COLOR) "just a color" else "a color and shape", StoryChoice.LOOK))
        } else emptyList()
        return listOf(StoryPart("Cues come "), StoryPart(how, StoryChoice.VOICE)) + look + StoryPart(".")
    }

    private fun pace(s: GameSetup): List<StoryPart> = when {
        s.cuesMove == CuesMove.ON_A_BEAT -> listOf(
            StoryPart("A new cue comes "),
            StoryPart("every ${Beat.clamp(s.beatSec, s.game)} seconds", StoryChoice.PACE),
            StoryPart(", with a rest after "),
            StoryPart("${s.roundSec} seconds", StoryChoice.PACE),
            StoryPart("."),
        )
        s.paceSec == 0 -> listOf(StoryPart("When you finish one, the next comes "), StoryPart("right away", StoryChoice.PACE), StoryPart("."))
        else -> listOf(StoryPart("When you finish one, you rest for "), StoryPart(Pace.words(s.paceSec), StoryChoice.PACE), StoryPart(" before the next."))
    }

    private fun extras(s: GameSetup): String {
        val on = listOfNotNull(
            "pair hints".takeIf { s.pairHints },
            "shuffled pairs".takeIf { s.shufflePairs },
            "a recall card".takeIf { (s.recall ?: Recall.onByDefault(s.game)) && !Recall.alwaysOn(s.game) },
            "a reps challenge".takeIf { s.repsChallenge && s.cuesMove == CuesMove.WHEN_DONE && s.game != Game.COUNT_RECALL },
        )
        return if (on.isEmpty()) "none" else list(on)
    }

    /** "Window, Couch and Door" */
    private fun list(words: List<String>): String = if (words.size < 2) words.joinToString() else words.dropLast(1).joinToString(", ") + " and " + words.last()
}
