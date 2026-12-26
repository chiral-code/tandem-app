package app.tandem.ui.components

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandem.core.game.DemoMove
import app.tandem.core.game.DemoScreen
import app.tandem.core.game.DemoThought
import app.tandem.core.game.Face
import app.tandem.core.game.Game
import app.tandem.core.game.GameDemo
import app.tandem.core.game.Position
import app.tandem.ui.theme.Palette

/** Whether the phone's animations are off (Remove animations, in the phone's accessibility settings). */
fun animationsOff(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** [animationsOff], kept up to date while the screen is open. */
@Composable
fun rememberAnimationsOff(): Boolean {
    val context = LocalContext.current
    var off by remember { mutableStateOf(animationsOff(context)) }
    DisposableEffect(context) {
        val watcher = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { off = animationsOff(context) }
        }
        context.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, watcher)
        onDispose { context.contentResolver.unregisterContentObserver(watcher) }
    }
    return off
}

const val GAME_EXAMPLE = "game-example"

/**
 * A short example of how a game goes, acted out over and over: a phone with the cue, a person, and what
 * they hold in mind. Moments fade slowly into each other and nothing bounces. It can always be paused.
 * With the phone's animations off it is a row of still pictures instead, and only moves when Play is tapped.
 */
@Composable
fun GameExample(game: Game, position: Position, colorBlind: Boolean, modifier: Modifier = Modifier) {
    val demo = remember(game, position) { GameDemo.of(game, position) }
    val seated = position == Position.SEATED
    val stillFirst = rememberAnimationsOff()
    // Paused stays paused from game to game. With animations off, nothing plays until it is asked for.
    var paused by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().testTag(GAME_EXAMPLE), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (stillFirst && !asked) {
            StillSteps(demo, seated, colorBlind)
            ExampleButton("Play", "Play the example", Icons.Outlined.PlayArrow) { asked = true }
        } else {
            val playing = if (stillFirst) asked else !paused
            // Begins with the first moment already there.
            var at by rememberSaveable(game, position) { mutableIntStateOf(GameDemo.FADE_MS) }
            LaunchedEffect(demo, playing) {
                if (!playing) return@LaunchedEffect
                var last = -1L
                while (true) withInfiniteAnimationFrameMillis { now ->
                    // A long gap, as when the app was away, doesn't make it jump ahead.
                    if (last >= 0) at = (at + (now - last).coerceIn(0, 100).toInt()) % demo.totalMs
                    last = now
                }
            }
            val now = { at }
            Column(
                Modifier.semantics(mergeDescendants = true) { contentDescription = demo.spoken },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DemoPicture(demo, now, seated, colorBlind, Modifier.fillMaxWidth())
                Captions(demo, now)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StepDots(demo, now)
                Spacer(Modifier.weight(1f))
                when {
                    stillFirst -> ExampleButton("Stop", "Stop the example and show it as still pictures", Icons.Outlined.Stop) { asked = false }
                    paused -> ExampleButton("Play", "Play the example", Icons.Outlined.PlayArrow) { paused = false }
                    else -> ExampleButton("Pause", "Pause the example", Icons.Outlined.Pause) { paused = true }
                }
            }
        }
    }
}

@Composable
private fun ExampleButton(text: String, spoken: String, icon: ImageVector, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    TextButton(onClick, Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken }) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Text(text, color = ink, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp).clearAndSetSemantics { })
    }
}

/** The steps as still pictures, top to bottom, with an arrow from each to the next. */
@Composable
private fun StillSteps(demo: GameDemo, seated: Boolean, colorBlind: Boolean) {
    val stacked = wideText()
    demo.steps.forEachIndexed { i, step ->
        if (i > 0) Icon(
            Icons.Outlined.ArrowDownward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp).size(22.dp),
        )
        val said = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "Step ${i + 1} of ${demo.steps.size}. ${step.spoken}" }
        val picture: @Composable (Modifier) -> Unit = { DemoPicture(demo, { demo.stillMs(i) }, seated, colorBlind, it) }
        if (stacked) Column(said, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            picture(Modifier.fillMaxWidth())
            Caption(i, step.caption)
        } else Row(said, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            picture(Modifier.weight(1.25f))
            Column(Modifier.weight(1f)) { Caption(i, step.caption) }
        }
    }
}

/** A numbered line. Read out with the picture it belongs to, so not on its own. */
@Composable
private fun Caption(step: Int, words: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${step + 1}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = scheme.onSurfaceVariant)
        Text(words, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
    }
}

/** The line for the step that is on. Every line has its room from the start, so nothing below ever moves. */
@Composable
private fun Captions(demo: GameDemo, now: () -> Int) {
    Box(Modifier.fillMaxWidth()) {
        demo.steps.forEachIndexed { i, step ->
            Caption(
                i, step.caption,
                Modifier.graphicsLayer {
                    val beat = demo.beatAt(now())
                    val on = demo.stepOf(beat)
                    val from = demo.stepOf(demo.before(beat))
                    val t = fadeOf(demo, now())
                    alpha = when {
                        on == from -> if (i == on) 1f else 0f
                        // One line has gone before the next one comes, so they never lie on top of each other.
                        i == on -> (t * 2 - 1).coerceIn(0f, 1f)
                        i == from -> (1 - t * 2).coerceIn(0f, 1f)
                        else -> 0f
                    }
                },
            )
        }
    }
}

/** How far through the example it is. For the eye only: the words say the same. */
@Composable
private fun StepDots(demo: GameDemo, now: () -> Int) {
    val on by remember(demo) { derivedStateOf { demo.stepOf(demo.beatAt(now())) } }
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        demo.steps.indices.forEach { i ->
            Box(
                Modifier.size(width = 22.dp, height = 6.dp).clip(CircleShape)
                    .background(if (i <= on) scheme.onSurface else Color.Transparent)
                    .border(1.dp, scheme.onSurfaceVariant, CircleShape),
            )
        }
    }
}

/** 0 to 1 as the moment that is on fades in over the one before. */
private fun fadeOf(demo: GameDemo, ms: Int): Float {
    val t = (demo.intoBeat(ms) / GameDemo.FADE_MS.toFloat()).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** The picture is drawn on a grid this wide and tall, and scaled to fit. */
private const val WIDE = 320f
private const val TALL = 168f
private const val FLOOR = 154f
private const val PERSON_X = 264f
private const val START_X = 158f
private const val SPOT_X = 256f

/** One moment of the example at [now]: phone, bubble and person. */
@Composable
private fun DemoPicture(demo: GameDemo, now: () -> Int, seated: Boolean, colorBlind: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.aspectRatio(WIDE / TALL).clip(RoundedCornerShape(16.dp)).background(scheme.surfaceVariant).clearAndSetSemantics { }) {
        val u = maxWidth / WIDE
        val beat by remember(demo, now) { derivedStateOf { demo.beatAt(now()) } }
        val on = demo.beats[beat]
        val from = demo.beats[demo.before(beat)]

        Person(demo, now, seated)

        // The phone. The new screen fades in over the old one, both the same dim blue, so the light never dips.
        Box(
            Modifier.offset(u * 9, u * 10).size(u * 92, u * 148).clip(RoundedCornerShape(u * 14))
                .background(Palette.Charcoal).border(1.5.dp, scheme.onSurfaceVariant, RoundedCornerShape(u * 14)).padding(u * 5),
        ) {
            if (from.screen != on.screen) PhoneScreen(from.screen, colorBlind, u, Modifier)
            PhoneScreen(on.screen, colorBlind, u, Modifier.graphicsLayer { alpha = if (from.screen == on.screen) 1f else fadeOf(demo, now()) })
        }

        if (from.thought != null && from.thought != on.thought) {
            // Under a new bubble of the same kind the old one stays whole until the fade is over, so nothing dims in between.
            val sameKind = on.thought?.spoken == from.thought.spoken
            Bubble(from.thought, seated, colorBlind, u, Modifier.graphicsLayer {
                val t = fadeOf(demo, now())
                alpha = if (!sameKind) 1 - t else if (t < 1f) 1f else 0f
            })
        }
        on.thought?.let { Bubble(it, seated, colorBlind, u, Modifier.graphicsLayer { alpha = if (from.thought == on.thought) 1f else fadeOf(demo, now()) }) }
    }
}

@Composable
private fun PhoneScreen(screen: DemoScreen, colorBlind: Boolean, u: Dp, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().clip(RoundedCornerShape(u * 10)).background(Palette.CueStage),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(u * 7, Alignment.CenterVertically),
    ) {
        when (screen) {
            is DemoScreen.Cue -> {
                screen.heading?.let { PictureText(it, Palette.CueInk, u * 18) }
                val face = screen.face
                // The word is the whole point of Ink vs Word, so it is bigger here than in the session's large circle.
                if (face is Face.InkWord) Box(Modifier.size(u * 74).background(face.ink.ui(colorBlind), CircleShape), contentAlignment = Alignment.Center) {
                    PictureText(face.word, face.ink.uiShade(colorBlind), u * 25)
                } else CueDisc(face, colorBlind, u * 74)
            }
            is DemoScreen.Several -> screen.faces.forEachIndexed { i, face ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 5)) {
                    Box(Modifier.width(u * 9), contentAlignment = Alignment.CenterEnd) { PictureText("${i + 1}", Palette.CueInk, u * 13) }
                    CueDisc(face, colorBlind, u * 35)
                }
            }
            is DemoScreen.Hidden -> repeat(screen.total) { i ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 5)) {
                    Box(Modifier.width(u * 9), contentAlignment = Alignment.CenterEnd) { PictureText("${i + 1}", Palette.CueInk, u * 13) }
                    Box(Modifier.size(u * 35).clip(CircleShape).background(Palette.StageCard).border(1.dp, Palette.MoonSoft, CircleShape), contentAlignment = Alignment.Center) {
                        if (i < screen.done) Icon(Icons.Outlined.Check, contentDescription = null, tint = Palette.CueInk, modifier = Modifier.size(u * 22))
                    }
                }
            }
            DemoScreen.Asking -> Box(Modifier.size(u * 74).clip(CircleShape).background(Palette.StageCard), contentAlignment = Alignment.Center) {
                PictureText("?", Palette.CueInk, u * 36)
            }
        }
    }
}

/** Words that are part of the drawing: they grow with the picture, not with the text size. */
@Composable
private fun PictureText(text: String, color: Color, height: Dp) {
    val size = with(LocalDensity.current) { height.toSp() }
    Text(text, color = color, fontSize = size, lineHeight = size, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
}

/** What the person holds in mind, or says. */
@Composable
private fun Bubble(thought: DemoThought, seated: Boolean, colorBlind: Boolean, u: Dp, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val fill = scheme.surface
    val line = scheme.onSurfaceVariant
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val g = u.toPx()
            fun dot(x: Float, y: Float, r: Float) {
                drawCircle(line, r * g, Offset(x * g, y * g))
                drawCircle(fill, r * g - 1.5.dp.toPx(), Offset(x * g, y * g))
            }
            // Dots for a thought; a tail for words said out loud.
            if (thought.spoken) {
                drawLine(line, Offset(222f * g, 42f * g), Offset(240f * g, 62f * g), 2.5f * g, StrokeCap.Round)
                drawLine(line, Offset(214f * g, 58f * g), Offset(240f * g, 62f * g), 2.5f * g, StrokeCap.Round)
            } else {
                dot(229f, 57f, 5f)
                dot(238f, 66f, 3.5f)
            }
        }
        Row(
            Modifier.offset(u * 108, u * 10).size(u * 116, u * 54)
                .background(fill, RoundedCornerShape(u * 22)).border(1.5.dp, line, RoundedCornerShape(u * 22)).padding(horizontal = u * 8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(u * 4, Alignment.CenterHorizontally),
        ) {
            val small = u * if (thought.places > 2) 30 else 36
            thought.faces.forEachIndexed { i, face ->
                if (i > 0 && thought.places == 2) Joined(u, line)
                CueDisc(face, colorBlind, small)
            }
            repeat(thought.places - thought.faces.size) { Spacer(Modifier.width(small)) }
            thought.leadsTo?.let { LeadsTo(it, seated, u) }
        }
    }
}

/** Two halves that belong together. */
@Composable
private fun Joined(u: Dp, color: Color) = Canvas(Modifier.size(u * 12)) {
    val g = u.toPx()
    listOf(4f, 8f).forEach { y -> drawLine(color, Offset(1.5f * g, y * g), Offset(10.5f * g, y * g), 2f * g, StrokeCap.Round) }
}

/** An arrow, then the exercise as a small still figure. Hold still has two bars beside it, like a pause button. */
@Composable
private fun RowScope.LeadsTo(move: DemoMove, seated: Boolean, u: Dp) {
    val scheme = MaterialTheme.colorScheme
    Canvas(Modifier.size(u * 14, u * 12)) {
        val g = u.toPx()
        val tip = Offset(12f * g, 6f * g)
        drawLine(scheme.onSurface, Offset(2f * g, 6f * g), tip, 2.2f * g, StrokeCap.Round)
        drawLine(scheme.onSurface, tip, Offset(7.5f * g, 2f * g), 2.2f * g, StrokeCap.Round)
        drawLine(scheme.onSurface, tip, Offset(7.5f * g, 10f * g), 2.2f * g, StrokeCap.Round)
    }
    Canvas(Modifier.size(u * 40, u * 48)) {
        val g = u.toPx()
        val still = move == DemoMove.STILL
        val foot = Offset((if (still) 13f else if (seated) 24f else 20f) * g, 46f * g)
        person(Pose.of(move, GameDemo.STILL_AT, seated), foot, 0.39f * g, seated, scheme.onSurface, scheme.surface, scheme.onSurfaceVariant)
        if (still) listOf(27f, 34f).forEach { x -> drawLine(scheme.onSurface, Offset(x * g, 17f * g), Offset(x * g, 33f * g), 4f * g, StrokeCap.Round) }
    }
}

private fun DrawScope.person(pose: Pose, foot: Offset, unit: Float, seated: Boolean, ink: Color, back: Color, chair: Color) {
    if (seated) drawChair(foot, unit, chair)
    with(pose) { drawPerson(foot, unit, ink, back) }
}

/** The person, moving. Only drawn again as they move: nothing is laid out again. */
@Composable
private fun Person(demo: GameDemo, now: () -> Int, seated: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val back = scheme.surfaceVariant
    Canvas(Modifier.fillMaxSize()) {
        val g = size.width / WIDE
        val ms = now()
        val beat = demo.beatAt(ms)
        val before = demo.before(beat)
        val on = demo.beats[beat]
        val from = demo.beats[before]
        val into = demo.intoBeat(ms)
        val t = fadeOf(demo, ms)
        fun place(atSpot: Boolean) = if (!demo.hasSpot) PERSON_X else if (atSpot) SPOT_X else START_X
        fun draw(pose: Pose, x: Float, ink: Color, chair: Color) = person(pose, Offset(x * g, FLOOR * g), g, seated, ink, back, chair)

        drawLine(scheme.onSurfaceVariant.copy(alpha = 0.5f), Offset(112f * g, (FLOOR + 1) * g), Offset(312f * g, (FLOOR + 1) * g), 1.5f * g, StrokeCap.Round)
        if (demo.hasSpot) table(g, scheme.onSurfaceVariant)

        val pose = Pose.of(on.move, into + demo.movedBefore(beat), seated)
        // Where the last moment left the person, still moving as they were, so one move eases into the next.
        val left = Pose.of(from.move, from.ms + into + demo.movedBefore(before), seated)
        if (from.atSpot && !on.atSpot) {
            // Starting over: the person fades from the spot, and back in where they began.
            fun faded(c: Color, a: Float) = androidx.compose.ui.graphics.lerp(back, c, a)
            if (t < 0.5f) draw(left, place(true), faded(scheme.onSurface, 1 - t * 2), scheme.onSurfaceVariant)
            else draw(pose, place(false), faded(scheme.onSurface, t * 2 - 1), scheme.onSurfaceVariant)
        } else {
            val moving = if (on.move == from.move) pose else left.mixed(pose, t)
            val along = (into / on.ms.toFloat()).let { it * it * (3 - 2 * it) }
            draw(moving, place(from.atSpot) + (place(on.atSpot) - place(from.atSpot)) * along, scheme.onSurface, scheme.onSurfaceVariant)
        }
    }
}

/** Game Room: a small table with a plant, somewhere to go to. */
private fun DrawScope.table(g: Float, color: Color) {
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 3.5f) =
        drawLine(color, Offset(x1 * g, y1 * g), Offset(x2 * g, y2 * g), w * g, StrokeCap.Round)
    line(286f, 112f, 312f, 112f, 4.5f)
    line(289f, 112f, 289f, FLOOR - 2)
    line(309f, 112f, 309f, FLOOR - 2)
    drawRoundRect(color, Offset(292f * g, 98f * g), Size(14f * g, 12f * g), androidx.compose.ui.geometry.CornerRadius(2.5f * g))
    line(299f, 98f, 299f, 80f, 2.5f)
    line(299f, 92f, 292f, 84f, 5f)
    line(299f, 88f, 306f, 78f, 5f)
}
