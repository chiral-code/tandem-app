package app.tandem.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.tandem.audio.VoiceListener
import app.tandem.core.game.CountKind
import app.tandem.core.game.CueLook
import app.tandem.core.game.Face
import app.tandem.core.game.Game
import app.tandem.core.game.GameCueGenerator
import app.tandem.core.game.GameFormatter
import app.tandem.core.game.GameGroup
import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.game.PairDirection
import app.tandem.core.game.PairKind
import app.tandem.core.game.PairsSheet
import app.tandem.core.game.Position
import app.tandem.core.game.Recall
import app.tandem.core.game.Reps
import app.tandem.core.game.SEATED_REACHES
import app.tandem.core.game.Slots
import app.tandem.core.game.maxPairs
import app.tandem.core.game.canBeJustColor
import app.tandem.core.moves.Move
import app.tandem.core.moves.MoveFilter
import app.tandem.core.moves.ShownMove
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.session.Beat
import app.tandem.core.session.CuesMove
import app.tandem.core.session.RoundLength
import app.tandem.core.session.SessionGoal
import app.tandem.data.CountBy
import app.tandem.data.CueVoice
import app.tandem.data.GameSetup
import app.tandem.data.SavedGame
import app.tandem.data.Settings
import app.tandem.data.shouldAskToSave
import app.tandem.ui.components.FaceInk
import app.tandem.ui.components.FoldRow
import app.tandem.ui.components.GameExample
import app.tandem.ui.components.KeyFace
import app.tandem.ui.components.LookSamples
import app.tandem.ui.components.Note
import app.tandem.ui.components.PaceControl
import app.tandem.ui.components.Page
import app.tandem.ui.clinic.LocalLimits
import app.tandem.ui.clinic.SetByProgram
import app.tandem.ui.components.PanelHeading
import app.tandem.ui.components.Pill
import app.tandem.ui.components.Pills
import app.tandem.ui.components.PlainSwitchRow
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.keyColor
import app.tandem.ui.components.rememberFoldGroup

/**
 * The first of two screens: which game. Saved games sit at the top, one tap each. Under them, one
 * folded row for each kind of game says what it asks of you before it is opened. Choices are kept
 * as they are made, so going back and forth never loses any.
 */
@Composable
fun PickGameScreen(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    savedGames: List<SavedGame> = emptyList(),
    onPlaySaved: (SavedGame) -> Unit = {},
    onRenameSaved: (Long, String) -> Unit = { _, _ -> },
    onDeleteSaved: (Long) -> Unit = {},
    moves: Map<String, Move> = emptyMap(),
    onAddGame: (app.tandem.data.DesignedGame) -> Unit = {},
) {
    val limits = LocalLimits.current
    val scroll = rememberScrollState()
    val folds = rememberFoldGroup(GROUP_KEYS, scroll)
    Page(
        title = "Games",
        onBack = onBack,
        backBesideTitle = true,
        scroll = scroll,
        bottomLine = true,
        bottom = {
            Text(
                "Picked: ${settings.game.title}",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            )
            PrimaryButton("Next", onNext)
        },
    ) {
        if (savedGames.isNotEmpty()) {
            SavedGamesSection(savedGames, settings.colorBlindPalette, onPlaySaved, onRenameSaved, onDeleteSaved)
        }
        AddGameCode({ moves[it]?.name }, savedGames, onAddGame)
        Column {
            Text(
                if (savedGames.isEmpty()) "Pick a game" else "Or pick a game",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Note("Tap a row to see its games. The next screen sets it up.")
        }
        if (limits.games != null) SetByProgram("Your program has these games.")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GameGroup.entries.filter { group -> Game.entries.any { it.group == group && limits.allows(it) } }.forEach { group ->
                val here = settings.game.group == group
                FoldRow(
                    group.title,
                    summary = if (here) settings.game.title else "",
                    open = folds.isOpen(group.name),
                    onToggle = { folds.toggle(group.name) },
                    modifier = folds.track(group.name),
                    about = group.detail,
                ) {
                    Pills {
                        Game.entries.filter { it.group == group && limits.allows(it) }.forEach { g ->
                            Pill(g.title, settings.game == g, { onChange { it.copy(game = g) } })
                        }
                    }
                    if (here) {
                        GameExample(settings.game, settings.position, settings.colorBlindPalette)
                        AboutGame(settings.game)
                    } else {
                        Note("Tap one to see how it's played.")
                    }
                }
            }
        }
        Note("After a session the app may suggest a game to try. It never changes your game on its own.")
    }
}

private val GROUP_KEYS = GameGroup.entries.map { it.name }

/** The folded rows on the set-up screen, top to bottom. */
internal enum class Fold(val title: String) {
    OWN("Game options"),
    CUES("Number of cues"),
    PAIRS("Your pairs"),
    LOOK("What cues show"),
    VOICE("How cues come"),
    PACE("Pace"),
    MOVING("How you move and count"),
    EXTRAS("Extras"),
}

private val FOLD_KEYS = Fold.entries.map { it.name }

/** Whether a game has choices of its own, on top of the ones every game shares. */
private val Game.hasOptions: Boolean
    get() = when (this) {
        Game.REMEMBER_PAIR, Game.SEQUENCE, Game.ONE_BACK, Game.COUNT_RECALL, Game.RULE_SWITCH, Game.GO_HOLD, Game.GAME_ROOM -> true
        else -> false
    }

/**
 * The second screen: setting up the picked game. Every row is folded and already holds a gentle
 * choice, so people can go straight to Start.
 */
@Composable
fun GameSetupScreen(
    settings: Settings,
    moves: Map<String, Move>,
    onChange: ((Settings) -> Settings) -> Unit,
    onPickMove: (slot: Int) -> Unit,
    onStart: () -> Unit,
    onBack: () -> Unit,
    savedGames: List<SavedGame> = emptyList(),
    onSaveGame: (String, GameSetup) -> Unit = { _, _ -> },
) {
    val ready = settings.readyToPlay()
    var asking by rememberSaveable { mutableStateOf(false) }
    val setup = GameSetup.from(settings)
    val scroll = rememberScrollState()
    val folds = rememberFoldGroup(FOLD_KEYS, scroll)

    Page(
        title = settings.game.title,
        subtitle = settings.game.detail,
        onBack = onBack,
        backBesideTitle = true,
        scroll = scroll,
        bottomLine = true,
        bottom = {
            if (asking) {
                SaveGamePrompt(
                    setup.defaultName,
                    onSave = { name -> asking = false; onSaveGame(name, setup); onStart() },
                    onNotNow = { asking = false; onStart() },
                )
            } else {
                if (!ready) Note("Name at least two spots for Game Room, in Game options, or choose Seated.")
                PrimaryButton("Start the game", {
                    if (shouldAskToSave(settings, savedGames)) asking = true else onStart()
                }, enabled = ready)
            }
        },
    ) {
        if (settings.game == Game.COLORS) Note(COLORS_ALIKE)
        Note("Ready to go. Tap a row to change it.")

        val rows = Fold.entries.filter { row ->
            when (row) {
                Fold.OWN -> settings.game.hasOptions
                // Asked just before this, under "How much today?".
                Fold.CUES -> false
                Fold.LOOK -> settings.game.canBeJustColor(settings.gameOptions)
                else -> true
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                FoldRow(
                    row.title,
                    summaryFor(row, settings),
                    folds.isOpen(row.name),
                    onToggle = { folds.toggle(row.name) },
                    modifier = folds.track(row.name),
                    picture = when (row) {
                        Fold.LOOK -> ({ LookSamples(settings.cueLook, settings.colorBlindPalette, 24.dp) })
                        else -> null
                    },
                ) {
                    FoldPanel(row, settings, moves, onChange, onPickMove)
                }
            }
        }
    }
}

/** The choices inside one row. A game loaded from a QR code opens the same ones from its sentences. */
@Composable
internal fun FoldPanel(row: Fold, settings: Settings, moves: Map<String, Move>, onChange: ((Settings) -> Settings) -> Unit, onPickMove: (Int) -> Unit) {
    when (row) {
        Fold.OWN -> GameOptionsPanel(settings, onChange)
        Fold.CUES -> CuesPanel(settings, onChange)
        Fold.PAIRS -> PairsPanel(settings, moves, onChange, onPickMove)
        Fold.LOOK -> LookPanel(settings, onChange)
        Fold.VOICE -> VoicePanel(settings, onChange)
        Fold.PACE -> PacePanel(settings, onChange)
        Fold.MOVING -> MovingPanel(settings, onChange)
        Fold.EXTRAS -> ExtrasPanel(settings, onChange)
    }
}

/** What a game's own options are set to, in a few words. */
private fun ownSummary(s: Settings): String {
    val o = s.gameOptions
    return when (s.game) {
        Game.REMEMBER_PAIR -> o.pairKind.title
        Game.SEQUENCE -> "${o.sequenceLength} cues at a time"
        Game.ONE_BACK -> if (o.back == 1) "One cue back" else "Two cues back"
        Game.COUNT_RECALL -> "${o.countKind.title}, ${o.recallLength} at a time"
        Game.RULE_SWITCH -> "The rule flips every ${o.flipEvery} cues"
        Game.GO_HOLD -> "Which cue means hold still"
        Game.GAME_ROOM -> when {
            s.position == Position.SEATED -> "Seated, the spots come to you"
            o.namedSpots.isEmpty() -> "Name the spots in your room"
            else -> o.namedSpots.joinToString(", ")
        }
        else -> ""
    }
}

/** How cues will really come: a game that needs the screen is never voice only. */
private fun Settings.cuesCome(): CueVoice =
    if (cueVoice == CueVoice.VOICE_ONLY && !game.canBeVoiceOnly) CueVoice.SCREEN_AND_VOICE else cueVoice

/** What a folded row says is picked now. */
private fun summaryFor(row: Fold, s: Settings): String = when (row) {
    Fold.OWN -> ownSummary(s)
    Fold.CUES -> SessionGoal.cues(s.cues)?.words ?: "No set amount"
    Fold.PAIRS -> if (s.game == Game.COUNT_RECALL) "One move, kept going" else "${s.pairs} pairs"
    Fold.LOOK -> s.cueLook.title
    Fold.VOICE -> s.cuesCome().title
    Fold.PACE -> if (s.cuesMove == CuesMove.ON_A_BEAT) "On a beat, every ${Beat.clamp(s.beatSec, s.game)} seconds" else "${app.tandem.core.session.Pace.words(s.paceSec)} between cues"
    Fold.MOVING -> {
        val count = if (s.countBy == CountBy.TAP) "tap the screen" else "say \u201cdone\u201d"
        "${if (s.position == Position.SEATED) "Seated" else s.position.title} \u00b7 $count"
    }
    Fold.EXTRAS -> extrasSummary(s)
}

/** The reps challenge needs a tap for each rep, and an exercise per cue. */
private fun Settings.canHaveRepsChallenge() = cuesMove == CuesMove.WHEN_DONE && game != Game.COUNT_RECALL

internal fun extrasSummary(s: Settings): String {
    val on = listOfNotNull(
        "pair hints".takeIf { s.pairHints },
        "shuffle".takeIf { s.shufflePairs },
        "recall card".takeIf { s.asksRecall(s.game) && !Recall.alwaysOn(s.game) },
        "reps challenge".takeIf { s.repsChallenge && s.canHaveRepsChallenge() },
    )
    if (on.isEmpty()) return "All off"
    val words = if (on.size == 1) on.single() else on.dropLast(1).joinToString(", ") + " and " + on.last()
    return words.replaceFirstChar { it.uppercase() } + " on"
}

/** The pairs as this game shows them, with each exercise in the version the person does. */
private fun pairsFor(settings: Settings, moves: Map<String, Move> = emptyMap()): PairsSheet {
    val o = settings.gameOptions
    val slots = Slots.build(settings.pairs, colors = settings.slotColors)
    val names = slots.map { s -> moves[settings.slotMoves[s.index]]?.let { ShownMove.of(it, settings.position).spoken } ?: "Pick a move" }
    return GameFormatter.pairs(settings.game, o, slots, names, settings.position, settings.cueLook)
}

/** How the picked game is played, and what it challenges. */
@Composable
private fun AboutGame(game: Game) {
    Column(Modifier.semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(game.title, style = MaterialTheme.typography.titleMedium)
        Text(game.detail, style = MaterialTheme.typography.bodyLarge)
        Note("Challenges you to ${game.challenge}.")
    }
}

/** A heading with a line under it saying what the choice changes. */
@Composable
private fun OptionHeading(title: String, detail: String) {
    Column {
        PanelHeading(title)
        Note(detail)
    }
}

@Composable
private fun GameOptionsPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val o = settings.gameOptions
    val limits = LocalLimits.current
    fun options(change: (GameOptions) -> GameOptions) = onChange { it.copy(gameOptions = change(it.gameOptions)) }
    when (settings.game) {
        Game.REMEMBER_PAIR -> {
            OptionHeading("What's paired", "What gets linked together, like a color and a letter.")
            Pills { PairKind.entries.forEach { k -> Pill(k.title, o.pairKind == k, { options { it.copy(pairKind = k) } }) } }
            val other = if (o.pairKind == PairKind.COLOR_LETTER) "letter" else "shape"
            OptionHeading(
                "Which half has the exercise",
                if (o.direction == PairDirection.BY_COLOR) "The screen shows the color. Recall its $other, then do that exercise."
                else "The screen shows the $other. Recall its color, then do that exercise.",
            )
            Pills {
                Pill("The $other", o.direction == PairDirection.BY_COLOR, { options { it.copy(direction = PairDirection.BY_COLOR) } })
                Pill("The color", o.direction == PairDirection.BY_OTHER, { options { it.copy(direction = PairDirection.BY_OTHER) } })
            }
            if (!settings.shufflePairs) Note("Tip: turn on Shuffle pairs, in Extras, so the pairs are new to remember each session.")
        }
        Game.SEQUENCE -> {
            OptionHeading("Cues at a time", "How many to remember before you start moving. More asks more of your memory.")
            Pills {
                GameOptions.SEQUENCE_LENGTHS.filter { it <= (limits.maxList ?: it) }.forEach { n ->
                    Pill("$n", o.sequenceLength == n, { options { it.copy(sequenceLength = n) } }, spoken = "$n cues at a time")
                }
            }
            limits.maxList?.let { SetByProgram("Set by your program: up to $it.") }
        }
        Game.ONE_BACK -> {
            OptionHeading("How far back", "1 is the cue just before. 2 is the one before that, which asks more of your memory.")
            Pills {
                GameOptions.HOW_FAR_BACK.filter { it <= (limits.maxBack ?: it) }.forEach { n ->
                    Pill("$n", o.back == n, { options { it.copy(back = n) } }, spoken = if (n == 1) "One cue back" else "Two cues back")
                }
            }
            if (limits.maxBack == 1) SetByProgram("Set by your program: one cue back.")
        }
        Game.COUNT_RECALL -> {
            OptionHeading("What goes by", "What you will be asked to remember.")
            Pills { CountKind.entries.forEach { k -> Pill(k.title, o.countKind == k, { options { it.copy(countKind = k) } }) } }
            OptionHeading("How many at a time", "How long each list is before you are asked. More asks more of your memory.")
            Pills {
                GameOptions.RECALL_LENGTHS.filter { it <= (limits.maxList ?: it) }.forEach { n ->
                    Pill("$n", o.recallLength == n, { options { it.copy(recallLength = n) } }, spoken = "$n at a time")
                }
            }
            limits.maxList?.let { SetByProgram("Set by your program: up to $it.") }
        }
        Game.RULE_SWITCH -> {
            OptionHeading("The rule flips every", "How many cues you get before the rule changes. Fewer cues means more switching.")
            Pills { GameOptions.FLIP_EVERY.forEach { n -> Pill("$n cues", o.flipEvery == n, { options { it.copy(flipEvery = n) } }) } }
        }
        Game.GO_HOLD -> {
            val hold = pairsFor(settings).lines[GameCueGenerator.holdSlot(settings.pairs)]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.semantics { contentDescription = hold.label }) {
                    KeyFace(hold.face, settings.colorBlindPalette, 44.dp, FaceInk.card())
                }
                Text("This is the hold cue. Stay still when you see it.", style = MaterialTheme.typography.bodyLarge)
            }
        }
        Game.GAME_ROOM -> {
            OptionHeading("Spots in the room", "The places you will go to. More spots means more to keep in mind.")
            if (settings.position == Position.SEATED) {
                Note("Seated, the spots come to you: reach ${SEATED_REACHES.take(3).joinToString(", ")}.")
            } else {
                SpotsEditor(o.spots) { spots -> options { it.copy(spots = spots) } }
                Note("Pick spots in one room, on one floor, with a clear path between them.")
            }
        }
        else -> Unit
    }
}

@Composable
private fun PairsPanel(settings: Settings, moves: Map<String, Move>, onChange: ((Settings) -> Settings) -> Unit, onPickMove: (Int) -> Unit) {
    val o = settings.gameOptions
    val sheet = pairsFor(settings, moves)
    val oneMove = settings.game == Game.COUNT_RECALL
    val limits = LocalLimits.current
    if (!oneMove) {
        OptionHeading("How many", "Each pair is a cue and its exercise. More pairs means more to remember.")
        val most = settings.game.maxPairs(o, settings.cueLook)
        val top = minOf(limits.maxPairs ?: most, most)
        Stepper(settings.pairs, "${settings.pairs} pairs", Slots.MIN_PAIRS..top, 1, "One pair fewer", "One pair more") { n ->
            onChange { it.copy(gameOptions = it.gameOptions.copy(pairs = n)) }
        }
        if (top < most) SetByProgram("Set by your program: up to $top pairs.")
        else if (most < Slots.MAX_PAIRS) Note("Up to $most here, so every cue stays easy to tell apart. Games with letters, pictures or colored shapes go up to ${Slots.MAX_PAIRS}.")
    }
    val onABeat = settings.cuesMove == CuesMove.ON_A_BEAT
    if (onABeat && !oneMove) Note("On a beat, do one rep per cue. Your own reps are kept for when you tap Done.")
    val hold = if (settings.game == Game.GO_HOLD) GameCueGenerator.holdSlot(settings.pairs) else -1
    val ink = FaceInk.card()
    val wide = app.tandem.ui.components.wideText()
    var coloring by rememberSaveable { mutableStateOf<Int?>(null) }
    if (sheet.lines.any { it.face.keyColor != null }) Note("Tap a color to change it.")
    Column {
        sheet.lines.forEachIndexed { i, line ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // The key is not written, because its picture is right there. Screen readers say it.
                if (line.face.keyColor != null) {
                    ColorButton(line.label, coloring == i, { coloring = if (coloring == i) null else i }) { KeyFace(line.face, settings.colorBlindPalette, 44.dp, ink) }
                } else {
                    Box(Modifier.width(62.dp).semantics { contentDescription = line.label }, contentAlignment = Alignment.CenterStart) {
                        KeyFace(line.face, settings.colorBlindPalette, 44.dp, ink)
                    }
                }
                val change: @Composable () -> Unit = {
                    if (i != hold) {
                        TextButton(
                            onClick = { onPickMove(i) },
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Change the exercise for ${line.label}" },
                        ) { Text("Change", maxLines = 1, softWrap = false) }
                    }
                }
                if (wide) {
                    // Wide words need the whole line, so Change goes under the name.
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(line.move, style = MaterialTheme.typography.bodyLarge)
                        change()
                    }
                } else {
                    Text(line.move, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                    change()
                }
            }
            if (coloring == i && line.face.keyColor != null) ColorChoices(settings, i, onChange)
            if (i != hold && !onABeat && !oneMove) {
                RepsControl(settings.slotReps[i], line.move) { n ->
                    onChange { s -> s.copy(slotReps = s.slotReps.mapIndexed { j, r -> if (j == i) n else r }) }
                }
            }
        }
    }
    if (limits.maxReps != null && !onABeat && !oneMove) SetByProgram("Set by your program: up to ${Reps.words(limits.maxReps)} per cue.")
    if (sheet.links.isNotEmpty()) {
        PanelHeading("Pairs to remember")
        if (settings.shufflePairs) {
            Note("The pairs are shuffled when you start, and shown before the first cue.")
        } else {
            // When the exercise goes with the letter or shape, its color is picked here instead.
            val colorHere = sheet.lines.none { it.face.keyColor != null }
            if (colorHere) Note("Tap a color to change it.")
            sheet.links.forEachIndexed { i, link ->
                Row(
                    Modifier.semantics(mergeDescendants = !colorHere) { contentDescription = link.label },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    KeyFace(link.face, settings.colorBlindPalette, 40.dp, ink)
                    Icon(Icons.Outlined.Link, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    link.partner?.let { half ->
                        if (colorHere) {
                            ColorButton(link.label, coloring == i, { coloring = if (coloring == i) null else i }) { KeyFace(half, settings.colorBlindPalette, 40.dp, ink) }
                        } else KeyFace(half, settings.colorBlindPalette, 40.dp, ink)
                    }
                }
                if (colorHere && coloring == i) ColorChoices(settings, i, onChange)
            }
        }
    }
    sheet.note?.let { Note(it) }
    if (settings.slotMoves.take(settings.pairs).any { moves[it]?.jumping == true }) {
        SecondaryButton("Lower impact: swap jumps for steps", onClick = {
            onChange { s -> s.copy(slotMoves = s.slotMoves.map { MoveFilter.stepSwap[it] ?: it }) }
        })
    }
    TextButton(onClick = { onChange { it.copy(slotMoves = SlotDefaults.moves, slotReps = Reps.forSlots(emptyList())) } }) { Text("Reset to gentle moves") }
}

/** A cue's picture that opens its color choices. The word under it says so, for anyone who might not guess. */
@Composable
private fun ColorButton(label: String, open: Boolean, onClick: () -> Unit, picture: @Composable () -> Unit) {
    Column(
        Modifier
            .widthIn(min = 62.dp)
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClickLabel = if (open) "close its colors" else "change its color", onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                stateDescription = if (open) "Colors open" else "Colors closed"
                onClick(if (open) "close its colors" else "change its color") { onClick(); true }
            }
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        picture()
        Text(if (open) "Close" else "Color", style = MaterialTheme.typography.labelLarge, textDecoration = TextDecoration.Underline, maxLines = 1, softWrap = false)
    }
}

/** Every color, by name. Each is used once, so picking one that is taken swaps the two pairs. */
@Composable
private fun ColorChoices(settings: Settings, slot: Int, onChange: ((Settings) -> Settings) -> Unit) {
    val now = settings.slotColors
    val ink = FaceInk.card()
    Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Pills {
            KeyColor.entries.forEach { c ->
                Pill(c.word, now[slot % now.size] == c, { onChange { it.copy(slotColors = KeyColor.swapped(it.slotColors, slot, c)) } },
                    leading = { KeyFace(Face.Swatch(c, plain = true), settings.colorBlindPalette, 24.dp, ink) })
            }
        }
        Note("Each color is used once, so picking one that\u2019s taken swaps the two. The exercises stay where they are.")
        if (settings.pairs > now.size) Note("There are ${now.size} colors, so later pairs use them again with another shape, letter or picture. Those change together.")
        if (now != KeyColor.entries) TextButton(onClick = { onChange { it.copy(slotColors = KeyColor.entries) } }) { Text("Use the usual colors") }
    }
}

/** What brings the next cue, and how long that takes. */
@Composable
private fun PacePanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    PanelHeading("What brings the next cue")
    Pills { CuesMove.entries.forEach { m -> Pill(m.title, settings.cuesMove == m, { onChange { it.copy(cuesMove = m) } }) } }
    Note(settings.cuesMove.detail)
    if (settings.cuesMove == CuesMove.WHEN_DONE) {
        PaceControl(settings.paceSec, inRow = true) { sec -> onChange { it.copy(paceSec = sec) } }
        return
    }
    val beat = Beat.clamp(settings.beatSec, settings.game)
    val limits = LocalLimits.current
    val slowest = limits.quickestBeat(settings.game)
    OptionHeading(
        "Seconds between cues",
        if (settings.game == Game.GAME_ROOM) "Plus gives you more time. Game Room needs at least $slowest seconds, to get to each spot." else "Plus gives you more time. A low-energy or foggy day adds more.",
    )
    Stepper(beat, "$beat seconds", slowest..Beat.MAX_SEC, 1, "One second less", "One second more") { v -> onChange { it.copy(beatSec = v) } }
    limits.minBeatSec?.let { SetByProgram("Set by your program: at least $it seconds.") }
    OptionHeading("How long before a rest", "Then you rest for as long as you like.")
    Stepper(
        settings.roundSec, "${settings.roundSec} seconds", RoundLength.MIN_SEC..(limits.maxRoundSec ?: RoundLength.MAX_SEC), RoundLength.STEP_SEC,
        "${RoundLength.STEP_SEC} seconds shorter", "${RoundLength.STEP_SEC} seconds longer",
    ) { v -> onChange { it.copy(roundSec = v) } }
    limits.maxRoundSec?.let { SetByProgram("Set by your program: up to $it seconds.") }
    PlainSwitchRow(
        "Soft tick",
        settings.beatTick,
        { on -> onChange { it.copy(beatTick = on) } },
        detail = "A quiet, low sound with each cue. It follows your phone's volume.",
    )
}

/** How many cues the session is. It ends after the last one. */
@Composable
private fun CuesPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val cues = SessionGoal.cues(settings.cues) ?: SessionGoal.Cues(SessionGoal.CUES_START)
    Note("The game ends after the last one. You can stop any time.")
    Stepper(cues.count, cues.words, SessionGoal.CUE_RANGE, 1, "One cue fewer", "One cue more") { v -> onChange { it.copy(cues = v) } }
}

/** Minus, the value in words, plus. */
@Composable
private fun Stepper(value: Int, words: String, range: IntRange, step: Int, less: String, more: String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton(onClick = { onChange((value - step).coerceIn(range)) }, enabled = value > range.first, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Outlined.Remove, contentDescription = less)
        }
        Text(
            words,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedIconButton(onClick = { onChange((value + step).coerceIn(range)) }, enabled = value < range.last, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = more)
        }
    }
}

/** How many of one exercise to do each time its cue comes up. */
@Composable
private fun RepsControl(reps: Int, move: String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Reps per cue",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        OutlinedIconButton(onClick = { onChange(Reps.clamp(reps - 1)) }, enabled = reps > Reps.MIN, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.Remove, contentDescription = "One rep fewer, $move")
        }
        Text(
            "$reps",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 48.dp).semantics {
                contentDescription = "${Reps.words(reps)} per cue"
                liveRegion = LiveRegionMode.Polite
            },
        )
        OutlinedIconButton(onClick = { onChange(Reps.clamp(reps + 1)) }, enabled = reps < (LocalLimits.current.maxReps ?: Reps.MAX), modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = "One rep more, $move")
        }
    }
}

@Composable
private fun LookPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Pills {
        CueLook.entries.forEach { look ->
            Pill(
                look.title,
                settings.cueLook == look,
                { onChange { it.copy(cueLook = look) } },
                leading = { LookSamples(look, settings.colorBlindPalette, 24.dp) },
            )
        }
    }
    Note(settings.cueLook.detail)
    if (settings.cueLook == CueLook.JUST_COLOR) Note(COLORS_ALIKE)
}

/** Where cues are plain colors: points to the check and the palette, which live in Settings. */
private const val COLORS_ALIKE = "If any colors look alike to you, turn on the color-blind palette in Settings, under Telling colors apart."

@Composable
private fun VoicePanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val canBeVoiceOnly = settings.game.canBeVoiceOnly
    Pills {
        CueVoice.entries.forEach { v ->
            Pill(
                v.title,
                settings.cuesCome() == v,
                { onChange { it.copy(cueVoice = v) } },
                enabled = v != CueVoice.VOICE_ONLY || canBeVoiceOnly,
            )
        }
    }
    Note(
        if (canBeVoiceOnly) "Voice only keeps the screen still. Good for low vision or screen-heavy days."
        else "${settings.game.title} needs the screen, so it can't be voice only.",
    )
}

@Composable
private fun MovingPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val context = LocalContext.current
    val voiceAvailable = remember { VoiceListener.isAvailable(context) }
    OptionHeading("Moving", settings.position.detail + ".")
    val seatedOnly = LocalLimits.current.seatedOnly
    Pills { Position.entries.filter { !seatedOnly || it == Position.SEATED }.forEach { p -> Pill(p.title, settings.position == p, { onChange { it.copy(position = p) } }) } }
    if (seatedOnly) SetByProgram("Set by your program: seated.")
    PanelHeading("When you finish a cue")
    Pills {
        Pill("Tap the screen", settings.countBy == CountBy.TAP, { onChange { it.copy(countBy = CountBy.TAP) } })
        Pill("Say \u201cdone\u201d", settings.countBy == CountBy.VOICE, { onChange { it.copy(countBy = CountBy.VOICE) } }, enabled = voiceAvailable)
    }
    Note(if (voiceAvailable) settings.countBy.detail + "." else "Saying \u201cdone\u201d needs on-device speech (Android 12 or newer), which this phone doesn't have.")
}

@Composable
private fun ExtrasPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    PlainSwitchRow(
        "Pair hints",
        settings.pairHints,
        { on -> onChange { it.copy(pairHints = on) } },
        detail = "Your pairs show before you start and at each rest, and Show the exercise stays on screen.",
    )
    if (!Recall.alwaysOn(settings.game)) {
        PlainSwitchRow(
            "Recall card",
            settings.asksRecall(settings.game),
            { on -> onChange { it.copy(recallGames = if (on) it.recallGames + it.game else it.recallGames - it.game) } },
            detail = "At each rest and at the end, asks what the cues were, in order. Show me always gives the answer.",
        )
    }
    PlainSwitchRow(
        "Shuffle pairs",
        settings.shufflePairs,
        { on -> onChange { it.copy(shufflePairs = on) } },
        detail = "New pairings each session, like \u201cToday, purple is C\u201d. Exercises stay with their colors.",
    )
    if (settings.canHaveRepsChallenge() && LocalLimits.current.repsChallenge) PlainSwitchRow(
        "Reps challenge",
        settings.repsChallenge,
        { on -> onChange { it.copy(repsChallenge = on) } },
        detail = "Some cues show a number, like 2. Do that many instead of your usual reps.",
    )
}
