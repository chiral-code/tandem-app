package app.tandem.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tandem.core.game.Game
import app.tandem.core.game.GameCueGenerator
import app.tandem.core.game.GameFormatter
import app.tandem.core.game.Position
import app.tandem.core.game.isJustColor
import app.tandem.core.moves.Move
import app.tandem.core.moves.MoveFilter
import app.tandem.core.moves.ShownMove
import app.tandem.data.CountBy
import app.tandem.data.GameSetup
import app.tandem.data.GameStory
import app.tandem.data.LoadedGame
import app.tandem.data.SavedGame
import app.tandem.data.Settings
import app.tandem.data.StoryChoice
import app.tandem.data.StoryLine
import app.tandem.data.apply
import app.tandem.data.shouldAskToSave
import app.tandem.ui.clinic.LocalLimits
import app.tandem.ui.components.FaceInk
import app.tandem.ui.components.KeyFace
import app.tandem.ui.components.LogoTile
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.theme.LocalHighlight

/** "the game you loaded from a QR code" */
private fun LoadedGame.cameFrom() = if (fromQr) "you loaded from a QR code" else "you opened from a link"

/**
 * The title page of a game that came from a QR code or a link: its name and the same big Start
 * circle as Home. Nothing about the app changes until Start is tapped.
 */
@Composable
fun LoadedTitleScreen(loaded: LoadedGame, onStart: () -> Unit, onLeave: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val game = loaded.game
    val allowed = game != null && LocalLimits.current.allows(game.setup.game)
    BoxWithConstraints(Modifier.fillMaxSize().background(scheme.background).statusBarsPadding()) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterVertically),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LogoTile()
                Text(
                    if (loaded.fromQr) "FROM A QR CODE" else "FROM A LINK",
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp),
                    color = LocalHighlight.current.smallText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                )
                Text(
                    game?.name ?: "This game didn\u2019t come through",
                    style = MaterialTheme.typography.headlineMedium,
                    color = scheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    when {
                        game == null -> "Some of the code is missing, or it was made by a newer Tandem. Try ${if (loaded.fromQr) "scanning it" else "opening it"} once more, or ask for a new one."
                        !allowed -> "Your program doesn\u2019t include ${game.setup.game.title}, so this one has to wait. Everything else is as it was."
                        else -> "This is the game ${loaded.cameFrom()}.\nReady when you are."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (game != null && allowed) {
                StartCircle(sub = game.setup.game.title, onClick = onStart)
                TextButton(onClick = onLeave) { Text("Not now", textDecoration = TextDecoration.Underline, color = scheme.onBackground) }
            } else {
                PrimaryButton("Go to Home", onLeave)
            }
        }
    }
}

/**
 * After the check-in: the loaded game written out in sentences instead of a list of settings.
 * Every underlined choice can be tapped and changed, one at a time.
 */
@Composable
fun LoadedGameScreen(
    loaded: LoadedGame,
    settings: Settings,
    moves: Map<String, Move>,
    onChange: ((Settings) -> Settings) -> Unit,
    onPickMove: (slot: Int) -> Unit,
    onStart: () -> Unit,
    onBack: () -> Unit,
    savedGames: List<SavedGame> = emptyList(),
    onSaveGame: (String, GameSetup) -> Unit = { _, _ -> },
    /** Today goes by a time, so the number of cues is left out of the story. */
    byTime: Boolean = false,
) {
    val designed = loaded.game ?: return
    val limits = LocalLimits.current
    val setup = GameSetup.from(settings)
    val made = designed.on(moves)
    // What loading it gives this person: their program and Protect my energy can only make it gentler.
    val asLoaded = GameSetup.from(limits.apply(made.applyTo(settings)))
    val untouched = asLoaded.same(setup)
    val seated = settings.position == Position.SEATED
    val ready = settings.readyToPlay()
    var open by rememberSaveable { mutableStateOf<Fold?>(null) }
    var asking by rememberSaveable { mutableStateOf(false) }

    Page(
        title = designed.name,
        onBack = onBack,
        backBesideTitle = true,
        bottomLine = true,
        bottom = {
            if (asking) {
                SaveGamePrompt(
                    designed.name,
                    onSave = { name -> asking = false; onSaveGame(name, setup); onStart() },
                    onNotNow = { asking = false; onStart() },
                )
            } else {
                if (!ready) Note("Name at least two spots, or choose Seated, before you start.")
                PrimaryButton("Start the game", { if (shouldAskToSave(settings, savedGames)) asking = true else onStart() }, enabled = ready)
            }
        },
    ) {
        Text(
            "This is the game ${loaded.cameFrom()}.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Note("Tap any underlined words to change them, or leave it just as it is.")
        if (!asLoaded.matches(made) || (asLoaded.cues ?: 0) < (made.cues ?: 0)) Note("It\u2019s a little gentler than it was made, to fit your program or Protect my energy.")

        val lines = GameStory.tell(if (byTime) setup.copy(cues = null) else setup, seated) { id -> moves[id]?.let { ShownMove.of(it, settings.position).spoken } } +
            GameStory.moving(seated, settings.countBy == CountBy.VOICE)
        val slots = setup.slots()
        Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            lines.forEach { line ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    line.slot?.let { i ->
                        // The sentence beside it names the cue, so the picture is not read twice.
                        Box(Modifier.width(46.dp).clearAndSetSemantics { }, contentAlignment = Alignment.CenterStart) {
                            KeyFace(storyFace(setup, slots[i]), settings.colorBlindPalette, 42.dp, FaceInk.card())
                        }
                    }
                    StoryText(line, Modifier.weight(1f)) { choice, slot ->
                        when (choice) {
                            StoryChoice.EXERCISE -> onPickMove(slot)
                            StoryChoice.OWN -> open = Fold.OWN
                            StoryChoice.CUES -> open = Fold.CUES
                            StoryChoice.PAIRS -> open = Fold.PAIRS
                            StoryChoice.LOOK -> open = Fold.LOOK
                            StoryChoice.VOICE -> open = Fold.VOICE
                            StoryChoice.PACE -> open = Fold.PACE
                            StoryChoice.MOVING -> open = Fold.MOVING
                            StoryChoice.EXTRAS -> open = Fold.EXTRAS
                        }
                    }
                }
            }
        }
        val more = pastUsual(setup, moves, settings)
        if (more.isNotEmpty()) Note("Past your usual starting level: ${more.joinToString(", ")}. Tap a name above to pick a different one.")
        if (designed.own.isNotEmpty() && limits.moves == null) WrittenForIt("Written for this game, and now with your own moves:", designed.own)
        if (!untouched) {
            Note("You\u2019ve made it your own. This puts it back as it came.")
            SecondaryButton("Undo my changes", { onChange { made.applyTo(it) } })
        }
    }

    open?.let { row ->
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(row.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FoldPanel(row, settings, moves, onChange) { slot -> open = null; onPickMove(slot) }
                }
            },
            confirmButton = { TextButton(onClick = { open = null }) { Text("Done") } },
        )
    }
}

/** Exercises in this game that this person's starting level and equipment would not have shown them. */
private fun pastUsual(setup: GameSetup, moves: Map<String, Move>, s: Settings): List<String> =
    setup.moves.take(setup.pairs)
        .filterIndexed { i, _ -> (setup.game != Game.GO_HOLD || i != GameCueGenerator.holdSlot(setup.pairs)) && (setup.game != Game.COUNT_RECALL || i == 0) }
        .distinct()
        // With jumping off, a jump is played as a step anyway.
        .filter { it !in MoveFilter.stepSwap || s.options.jumping }
        .mapNotNull { moves[it] }
        .filterNot { MoveFilter.allows(it, s.moveLevel, s.options) }
        .map { it.name }

/** The half of a cue its exercise belongs to, drawn. */
private fun storyFace(setup: GameSetup, slot: app.tandem.core.game.Slot): app.tandem.core.game.Face {
    val sheet = GameFormatter.pairs(setup.game, setup.gameOptions, setup.slots(), emptyList(), Position.ON_THE_MOVE, setup.cueLook)
    return sheet.lines.getOrNull(slot.index)?.face
        ?: GameFormatter.keyFace(setup.game, setup.gameOptions, slot, setup.game.isJustColor(setup.gameOptions, setup.cueLook))
}

/** "2 reps" stays on one line, so a number never loses its word. */
private fun String.keptTogether() = if (first().isDigit() && length < 12) replace(' ', '\u00A0') else this

/** One sentence. What can be changed is underlined and heavier, so it never leans on color alone. */
@Composable
private fun StoryText(line: StoryLine, modifier: Modifier = Modifier, onTap: (StoryChoice, Int) -> Unit) {
    val style = TextLinkStyles(SpanStyle(color = LocalHighlight.current.smallText, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            line.parts.forEach { p ->
                if (p.choice == null) append(p.text)
                else withLink(LinkAnnotation.Clickable("${p.choice.name}:${p.slot}", style) { onTap(p.choice, p.slot) }) { append(p.text.keptTogether()) }
            }
        },
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal, lineHeight = MaterialTheme.typography.titleMedium.fontSize * 1.8f),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
    )
}
