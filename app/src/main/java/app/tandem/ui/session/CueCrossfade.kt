package app.tandem.ui.session

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandem.core.game.Face
import app.tandem.core.session.CueFade
import app.tandem.ui.components.CueDisc
import app.tandem.ui.theme.Palette
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/** What fills the cue circle. */
sealed interface CircleScene {
    /** One cue, or several small numbered ones to look at first (Sequence). */
    data class Cue(val faces: List<Face>, val reps: Int = 1) : CircleScene

    /** Sequence, after looking: empty numbered places, ticked off as you go. */
    data class Steps(val total: Int, val done: Int) : CircleScene

    /** Voice only: a still picture, the same for every cue. */
    data object Spoken : CircleScene

    /** "Show the exercise": the move's drawing, or how to do it in words when it has none. */
    data class Move(val color: Color, val art: ImageBitmap?, val how: String) : CircleScene

    /** Between cues: the cue has faded away, and a few kind words sit on the bare background. */
    data class Between(val words: String) : CircleScene
}

/** Keeps cue fades at their own fixed timing, even when system animations are off. */
private object FixedMotion : MotionDurationScale {
    override val scaleFactor: Float = 1f
}

/**
 * The cue circle, crossfading from one scene to the next (and in from the stage for the first).
 * The old scene fades out while the new one is added on top in the same offscreen layer,
 * so where they overlap the color blends straight from old to new, with no dip in light.
 * See [CueFade], which the unit tests check. The fade keeps its timing with system animations
 * off: a cut would be a sudden change. A fade always runs to its end before the next begins,
 * so a quick tap in the middle of one can't make the circle jump.
 */
@Composable
fun CrossfadingCircle(scene: CircleScene, colorBlind: Boolean, size: Dp, fadeMs: Int, modifier: Modifier = Modifier) {
    val target by rememberUpdatedState(scene)
    val duration by rememberUpdatedState(fadeMs)
    var shown by remember { mutableStateOf<CircleScene?>(null) }
    var previous by remember { mutableStateOf<CircleScene?>(null) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        snapshotFlow { target }.collect { next ->
            if (next == shown) return@collect
            fade.snapTo(0f)
            previous = shown
            shown = next
            withContext(FixedMotion) {
                fade.animateTo(1f, tween(CueFade.guard(duration), easing = LinearEasing))
            }
            previous = null
        }
    }
    Box(
        modifier
            .size(size)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            // The circle's words live on the button around it.
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        previous?.let { Scene(it, colorBlind, size, Modifier.graphicsLayer { alpha = 1f - fade.value }) }
        shown?.let {
            Scene(
                it,
                colorBlind,
                size,
                Modifier.drawWithContent {
                    // Added on top of the old scene (Plus), at the fade's alpha. A paint on a saved
                    // layer, which every Android version from 8.0 up supports.
                    val paint = Paint().apply {
                        blendMode = BlendMode.Plus
                        alpha = fade.value
                    }
                    drawIntoCanvas { canvas ->
                        canvas.saveLayer(Rect(Offset.Zero, this.size), paint)
                        drawContent()
                        canvas.restore()
                    }
                },
            )
        }
    }
}

@Composable
private fun Scene(scene: CircleScene, colorBlind: Boolean, size: Dp, modifier: Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        when (scene) {
            is CircleScene.Cue -> if (scene.faces.size == 1) {
                CueDisc(scene.faces.single(), colorBlind, size, reps = scene.reps)
            } else {
                PlainDisc(size)
                Numbered(scene.faces.size, size, showNumbers = true) { i, small ->
                    CueDisc(scene.faces[i], colorBlind, small, edge = Palette.MoonSoft)
                }
            }
            is CircleScene.Steps -> {
                PlainDisc(size)
                Numbered(scene.total, size, showNumbers = false) { i, small -> StepPlace(i + 1, i < scene.done, small) }
            }
            CircleScene.Spoken -> {
                PlainDisc(size)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(size * 0.03f)) {
                    Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, tint = Palette.CueInk, modifier = Modifier.size(size * 0.3f))
                    CircleText("Cues are spoken", Palette.CueInk, size * 0.07f, Modifier.width(size * 0.8f))
                }
            }
            is CircleScene.Between -> Column(
                Modifier.width(size * 0.76f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(size * 0.03f),
            ) {
                Icon(Icons.Outlined.Check, contentDescription = null, tint = Palette.CueInk, modifier = Modifier.size(size * 0.16f))
                CircleText(scene.words.replaceFirst(". ", ".\n"), Palette.CueInk, size * 0.085f)
            }
            is CircleScene.Move -> {
                Box(Modifier.size(size).background(scene.color, CircleShape))
                val art = scene.art
                if (art != null) {
                    // As big as fits: the drawing's corners stay just inside the circle.
                    val w = art.width.toFloat()
                    val h = art.height.toFloat()
                    val scale = size.value * 0.88f / sqrt(w * w + h * h)
                    Image(art, contentDescription = null, modifier = Modifier.size((w * scale).dp, (h * scale).dp))
                } else {
                    val dark = scene.color == Palette.StageCard
                    CircleText(scene.how, if (dark) Palette.CueInk else Palette.CueInkOnColor, size * 0.075f, Modifier.width(size * 0.72f))
                }
            }
        }
    }
}

@Composable
private fun PlainDisc(size: Dp) = Box(Modifier.size(size).background(Palette.StageCard, CircleShape))

/** Two places side by side, or one over two, each with its number. */
@Composable
private fun Numbered(count: Int, size: Dp, showNumbers: Boolean, place: @Composable (index: Int, size: Dp) -> Unit) {
    // Up to four are big; longer lists shrink so seven still fit inside the circle.
    val small = size * if (count <= 4) 0.29f else 0.2f
    val one: @Composable (Int) -> Unit = { i ->
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(size * 0.012f)) {
            place(i, small)
            if (showNumbers) CircleText("${i + 1}", Palette.CueInk, size * 0.06f)
        }
    }
    val rows = when (count) {
        1, 2 -> listOf(count)
        3 -> listOf(1, 2)
        4 -> listOf(2, 2)
        5 -> listOf(2, 3)
        6 -> listOf(3, 3)
        else -> listOf(2, 3, 2)
    }.let { widths -> var next = 0; widths.map { w -> (next until next + w).toList().also { next += w } } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(size * 0.035f)) {
        rows.forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(size * if (count <= 4) 0.1f else 0.06f)) { row.forEach { one(it) } } }
    }
}

/** An empty place for a step to do, or the same place with a tick once it's done. */
@Composable
private fun StepPlace(number: Int, done: Boolean, size: Dp) {
    Box(
        Modifier.size(size).drawBehind {
            val width = 2.dp.toPx()
            val dash = if (done) null else PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            drawCircle(Palette.MoonSoft, this.size.minDimension / 2 - width, style = Stroke(width, pathEffect = dash))
        },
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(Icons.Outlined.Check, contentDescription = null, tint = Palette.CueInk, modifier = Modifier.size(size * 0.45f))
        } else {
            CircleText("$number", Palette.CueInk, size * 0.3f)
        }
    }
}

/** Words that are part of the circle: they follow its size, not the text size setting. */
@Composable
private fun CircleText(text: String, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val fontSize = with(LocalDensity.current) { height.toSp() }
    Text(
        text,
        modifier,
        color = color,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = fontSize, lineHeight = fontSize * 1.3f),
        textAlign = TextAlign.Center,
    )
}
