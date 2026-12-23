package app.tandem.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandem.core.game.Game
import app.tandem.core.game.GameDisplay
import app.tandem.core.game.GameFormatter
import app.tandem.core.game.Reps
import app.tandem.core.moves.ShownMove
import app.tandem.core.session.CueFade
import app.tandem.core.session.Phase
import app.tandem.data.CueVoice
import app.tandem.ui.components.discColor
import app.tandem.ui.components.ui
import app.tandem.ui.theme.Palette

/** The cue circle, for tests: its words change with every cue. */
const val CUE_CIRCLE = "cue_circle"

private val MAX_CIRCLE = 344.dp
private val MAX_CIRCLE_WIDE = 364.dp
private val MIN_CIRCLE = 160.dp

/** One big circle that is both the cue and the Done button, with as few words around it as the game allows. */
@Composable
internal fun CueContent(
    ui: SessionUi,
    art: Map<String, ImageBitmap>,
    landscape: Boolean,
    note: @Composable () -> Unit,
    stop: @Composable () -> Unit,
    onDone: () -> Unit,
    onSkip: () -> Unit,
    onShow: () -> Unit,
    onHide: () -> Unit,
    onRepeat: () -> Unit,
) {
    val display = ui.display ?: return
    val paused = ui.state.phase == Phase.PAUSE
    val voiceOnly = ui.cueVoice == CueVoice.VOICE_ONLY

    val top: @Composable () -> Unit = {
        TopLine(
            "Round ${ui.state.round} of ${ui.plan.rounds} \u00b7 Cue ${ui.state.cueIndex} of ${ui.plan.cuesPerRound}",
            onSkip = onSkip,
            skipEnabled = !paused,
        )
    }
    // Between cues the old rule or spot is over, so it goes too, but its room stays so the circle doesn't move.
    val heading: @Composable () -> Unit = {
        Box(if (paused) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier) { CueHeading(ui, display, voiceOnly) }
    }
    val circle: @Composable (Dp) -> Unit = { size ->
        CircleButton(sceneFor(ui, display, voiceOnly, art), circleWords(ui, display, voiceOnly), ui, size, enabled = !paused, onDone = onDone)
    }
    val under: @Composable () -> Unit = { UnderCircle(ui, display, paused, onShow, onHide, onRepeat) }

    if (!landscape) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            top()
            note()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val room = maxHeight
                val card = if (ui.cueAsCard) {
                    Modifier
                        .background(Palette.StageCard, MaterialTheme.shapes.extraLarge)
                        .border(1.dp, Palette.StageLine, MaterialTheme.shapes.extraLarge)
                        .padding(16.dp)
                } else {
                    Modifier
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    CueColumn(if (ui.cueAsCard) room - 32.dp else room, heading, circle, under, card.fillMaxWidth())
                }
            }
            stop()
        }
    } else {
        TwoPanes(
            left = {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    circle(minOf(maxWidth, maxHeight, MAX_CIRCLE_WIDE))
                }
            },
            right = {
                top()
                note()
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    heading()
                    under()
                }
                stop()
            },
        )
    }
}

/**
 * Heading, circle, then everything under it. The words get the room they need first and the
 * circle takes what is left, up to its full size, so large text never pushes the circle or
 * the buttons off the screen. When even the smallest circle doesn't fit, the page scrolls.
 */
@Composable
private fun CueColumn(
    room: Dp,
    heading: @Composable () -> Unit,
    circle: @Composable (Dp) -> Unit,
    under: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubcomposeLayout(modifier) { constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val gap = 16.dp.roundToPx()
        val above = subcompose("heading", heading).map { it.measure(loose) }
        val below = subcompose("under", under).map { it.measure(loose) }
        val aboveH = above.sumOf { it.height }.let { if (it > 0) it + gap else 0 }
        val belowH = below.sumOf { it.height } + gap
        val space = room.roundToPx()
        val side = minOf(space - aboveH - belowH, constraints.maxWidth, MAX_CIRCLE.roundToPx()).coerceAtLeast(MIN_CIRCLE.roundToPx())
        val round = subcompose("circle") { circle(side.toDp()) }.map { it.measure(loose) }
        val used = aboveH + side + belowH
        val height = maxOf(space, used)
        layout(constraints.maxWidth, height) {
            fun middle(width: Int) = (constraints.maxWidth - width) / 2
            var y = (height - used) / 2
            above.forEach { it.place(middle(it.width), y); y += it.height }
            if (aboveH > 0) y += gap
            round.forEach { it.place(middle(it.width), y) }
            y += side + gap
            below.forEach { it.place(middle(it.width), y); y += it.height }
        }
    }
}

/** What the circle shows right now. */
private fun sceneFor(ui: SessionUi, d: GameDisplay, voiceOnly: Boolean, art: Map<String, ImageBitmap>): CircleScene {
    val move = ui.move
    return when {
        // Voice only keeps the screen still, so there the words go under the circle instead.
        ui.state.phase == Phase.PAUSE -> if (voiceOnly) CircleScene.Spoken else CircleScene.Between(betweenWords(ui))
        ui.revealed && move != null -> CircleScene.Move(
            color = when {
                ui.moveKey != null -> ui.moveKey.ui(ui.colorBlind)
                voiceOnly || d.faces.size > 1 -> Palette.StageCard
                else -> d.faces.single().discColor(ui.colorBlind)
            },
            art = move.art?.let(art::get),
            how = move.how,
        )
        voiceOnly -> CircleScene.Spoken
        d.memorizeFirst && !ui.state.memorizing -> CircleScene.Steps(ui.state.cue?.needed ?: d.faces.size, ui.state.repsDone)
        else -> CircleScene.Cue(d.faces, d.reps)
    }
}

/** Said once a cue is done, or let go: what comes next, so nobody is left waiting for a cue that isn't coming. */
private fun betweenWords(ui: SessionUi): String = when {
    ui.state.cueIndex < ui.plan.cuesPerRound -> "Nice. Next cue soon."
    ui.state.round < ui.plan.rounds -> "Nice. Time to rest."
    else -> "Nice. That was the last one."
}

/** What screen readers say for the circle: always the key's name, even where it isn't written. */
private fun circleWords(ui: SessionUi, d: GameDisplay, voiceOnly: Boolean): String {
    val move = ui.move
    val needed = ui.state.cue?.needed ?: 1
    if (ui.state.phase == Phase.PAUSE) return betweenWords(ui)
    val cue = when {
        voiceOnly -> "Cues are spoken"
        d.memorizeFirst && !ui.state.memorizing -> "Step ${(ui.state.repsDone + 1).coerceAtMost(needed)} of $needed"
        else -> d.description
    }
    return if (ui.revealed && move != null) "$cue. ${move.spoken}. ${move.how}" else cue
}

/** The whole circle is the Done button, inside a thin, still ring. */
@Composable
private fun CircleButton(scene: CircleScene, words: String, ui: SessionUi, size: Dp, enabled: Boolean, onDone: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val focused by touches.collectIsFocusedAsState()
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .border(if (focused) 5.dp else 2.dp, if (focused) Palette.CueInk else Palette.MoonSoft, CircleShape)
            // No ripple: a wash of light over a circle this big would be close to a flash.
            .then(
                // On a beat there is nothing to tap: the cue moves on by itself.
                if (ui.plan.onABeat) Modifier else Modifier.clickable(
                    interactionSource = touches,
                    indication = null,
                    enabled = enabled,
                    onClickLabel = if (ui.state.memorizing || ui.display?.nothingToDo == true) "say you've got it" else "mark it done",
                    role = Role.Button,
                    onClick = onDone,
                ),
            )
            .semantics {
                contentDescription = words
                liveRegion = LiveRegionMode.Polite
            }
            .testTag(CUE_CIRCLE),
        contentAlignment = Alignment.Center,
    ) {
        CrossfadingCircle(scene, ui.colorBlind, size - 24.dp, CueFade.forPace(ui.plan.pauseBetweenCuesSec))
    }
}

/** Above the circle, for the games that need it: the rule in play, or the spot to go to. */
@Composable
private fun CueHeading(ui: SessionUi, d: GameDisplay, voiceOnly: Boolean) {
    val text = when {
        d.memorizeFirst && !ui.state.memorizing -> GameFormatter.NOW_IN_ORDER
        d.memorizeFirst && voiceOnly -> GameFormatter.LISTEN_FIRST
        else -> d.heading
    } ?: return
    Column(
        Modifier.semantics(mergeDescendants = true) { heading() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        d.headingLabel?.let { Text(it, color = Palette.MoonSoft, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center) }
        Text(text, color = Palette.CueInk, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }
}

@Composable
private fun UnderCircle(
    ui: SessionUi,
    d: GameDisplay,
    paused: Boolean,
    onShow: () -> Unit,
    onHide: () -> Unit,
    onRepeat: () -> Unit,
) {
    val move = ui.move
    val open = ui.revealed && move != null && !paused
    val canShow = ui.pairHints && move != null && !d.nothingToDo && !ui.state.memorizing
    val voice = ui.cueVoice != CueVoice.SCREEN
    // Between cues all of this is empty. Both versions keep their room, so opening and closing never moves the circle.
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Version(active = !open) { active ->
            StatusLine(ui, d, paused)
            if (ui.pairHints) {
                Box(Modifier.heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
                    if (canShow && !paused) ShowButton(onShow, enabled = active)
                }
            }
            RepeatRow(voice, paused, active, onRepeat)
        }
        if (ui.pairHints) {
            Version(active = open) { active ->
                // Room for the longest name in play, so the circle also stays put from cue to cue.
                Box(contentAlignment = Alignment.TopCenter) {
                    ui.moves.forEach { MoveName(it, Modifier.alpha(0f).clearAndSetSemantics { }) }
                    if (move != null) MoveName(move)
                }
                StatusLine(ui, d, paused)
                Row(Modifier.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    StageLink("Hide", onHide, enabled = active)
                    if (voice) StageLink("Say it again", onRepeat, enabled = active)
                }
            }
        }
    }
}

@Composable
internal fun MoveName(move: ShownMove, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineSmall) {
    Text(
        buildAnnotatedString {
            append(move.name)
            withStyle(SpanStyle(color = Palette.MoonSoft, fontWeight = FontWeight.Normal)) {
                if (move.seated) append(" seated")
                if (move.reps > 1) append("\n${Reps.words(move.reps)}")
            }
        },
        modifier,
        color = Palette.CueInk,
        style = style,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ShowButton(onShow: () -> Unit, enabled: Boolean) {
    TextButton(onClick = onShow, enabled = enabled, modifier = Modifier.heightIn(min = 56.dp)) {
        Icon(Icons.Outlined.Visibility, contentDescription = null, tint = Palette.CueInk)
        Text(
            "Show the exercise",
            color = Palette.CueInk,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun RepeatRow(voice: Boolean, paused: Boolean, active: Boolean, onRepeat: () -> Unit) {
    if (voice) Box(Modifier.heightIn(min = 48.dp)) { if (!paused) StageLink("Say it again", onRepeat, enabled = active) }
}

/** One of two versions of the same space. The one not in use is invisible, silent and can't be tapped. */
@Composable
private fun Version(active: Boolean, content: @Composable ColumnScope.(active: Boolean) -> Unit) {
    Column(
        if (active) Modifier else Modifier.alpha(0f).clearAndSetSemantics { },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content(active) }
}

/** On a beat the line says what to do, never to tap. */
private fun beatLine(ui: SessionUi, d: GameDisplay): String = when {
    ui.state.memorizing -> "Take them in. They hide in a moment."
    ui.plan.game == Game.SEQUENCE -> "Step ${ui.state.repsDone + 1} of ${ui.state.cue?.needed ?: 1}"
    ui.plan.game == Game.COUNT_RECALL || d.nothingToDo -> "Just remember it. The next one comes by itself."
    ui.plan.game == Game.GO_HOLD -> "Move on each cue, and hold still on your hold cue"
    else -> "Do its exercise. The next cue comes by itself."
}

/** The one quiet line under the circle. Between cues it keeps the cue line's room, so the circle stays put. */
@Composable
private fun StatusLine(ui: SessionUi, d: GameDisplay, paused: Boolean) {
    Box(contentAlignment = Alignment.TopCenter) {
        if (paused) {
            Text(
                d.line,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(0f).clearAndSetSemantics { },
            )
        }
        // Voice only keeps its circle still, so there the kind words show here.
        if (!paused || ui.cueVoice == CueVoice.VOICE_ONLY) StatusWords(ui, d, paused)
    }
}

@Composable
private fun StatusWords(ui: SessionUi, d: GameDisplay, paused: Boolean) {
    val needed = ui.state.cue?.needed ?: 1
    val (icon: ImageVector?, text) = when {
        paused -> Icons.Outlined.Check to betweenWords(ui)
        ui.plan.onABeat -> null to beatLine(ui, d)
        ui.state.memorizing -> null to GameDisplay.LINE_GOT_IT
        ui.state.repsDone > 0 -> null to "Done so far: ${ui.state.repsDone} of $needed"
        // The hold line stays the same for every cue, so it never gives the hold cue away.
        ui.listening && d.line == GameDisplay.LINE_DONE -> Icons.Outlined.Mic to "Listening for \u201cdone\u201d, or tap the circle"
        else -> null to d.line
    }
    Row(
        Modifier.heightIn(min = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = Palette.MoonSoft, modifier = Modifier.size(20.dp)) }
        Text(
            text,
            color = Palette.MoonSoft,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
