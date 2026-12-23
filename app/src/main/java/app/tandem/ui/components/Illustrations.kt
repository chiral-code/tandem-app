package app.tandem.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.tandem.data.Companion
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import app.tandem.R
import app.tandem.core.game.KeyColor
import app.tandem.ui.theme.Palette

/*
 * Placeholder art: simple, still line drawings in the Tandem palette.
 * Nothing here moves. Swap for final illustrations later.
 */

private fun restArt(c: Companion): Int = when (c) {
    Companion.SPROUT -> R.drawable.companion_sprout_rest
    Companion.TRAVELER -> R.drawable.companion_traveler_rest
    else -> R.drawable.companion_pup_rest
}

private fun waveArt(c: Companion): Int = when (c) {
    Companion.SPROUT -> R.drawable.companion_sprout_wave
    Companion.TRAVELER -> R.drawable.companion_traveler_wave
    else -> R.drawable.companion_pup_wave
}

/** The logo's loop on a charcoal tile: gold, or the person's own color in the Custom theme. */
@Composable
fun LogoTile(size: androidx.compose.ui.unit.Dp = 48.dp) {
    Box(
        Modifier
            .size(size)
            .background(app.tandem.ui.theme.Palette.Charcoal, androidx.compose.foundation.shape.RoundedCornerShape(size * 0.29f)),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Image(
            LineIcons.LogoLoop,
            contentDescription = "Tandem",
            modifier = Modifier.size(width = size * 0.62f, height = size * 0.39f),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(app.tandem.ui.theme.LocalHighlight.current.color),
        )
    }
}

/**
 * The chosen companion, smiling. With [waving] it eases into its waving pose: a slow
 * crossfade between two still pictures, never a loop or a flash. Shows nothing for None.
 */
@Composable
fun CompanionArt(
    companion: Companion = Companion.PUP,
    modifier: Modifier = Modifier,
    waving: Boolean = false,
) {
    if (companion == Companion.NONE) return
    val wave by animateFloatAsState(if (waving) 1f else 0f, tween(durationMillis = 900), label = "wave")
    Box(modifier.semantics(mergeDescendants = true) {
        contentDescription = "${companion.description}, " + if (waving) "waving hello" else "smiling"
    }) {
        Image(painterResource(restArt(companion)), null, Modifier.fillMaxSize().alpha(1f - wave), contentScale = ContentScale.Fit)
        Image(painterResource(waveArt(companion)), null, Modifier.fillMaxSize().alpha(wave), contentScale = ContentScale.Fit)
    }
}

/** Three keys from the games, each a color, pattern and shape, on a gentle path. */
@Composable
fun GamesArt(outline: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val sw = size.minDimension * 0.025f
        val keyW = size.width * 0.2f
        val gap = (size.width - keyW * 3) / 4
        val top = size.height * 0.40f
        val kinds = listOf(GlyphOutline.CIRCLE, GlyphOutline.SQUARE, GlyphOutline.TRIANGLE)
        kinds.forEachIndexed { i, kind ->
            val left = gap + i * (keyW + gap)
            val area = androidx.compose.ui.geometry.Rect(left, top, left + keyW, top + keyW)
            val path = glyphPath(kind, area)
            drawPath(path, Color(KeyColor.entries[i].argb).copy(alpha = 0.6f))
            drawPath(path, outline, style = Stroke(sw))
        }
        // A gentle path under the keys
        val path = Path().apply {
            moveTo(gap * 0.5f, size.height * 0.88f)
            cubicTo(size.width * 0.3f, size.height * 0.98f, size.width * 0.6f, size.height * 0.78f, size.width - gap * 0.5f, size.height * 0.9f)
        }
        drawPath(path, outline.copy(alpha = 0.6f), style = Stroke(sw, cap = StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(sw * 3, sw * 3))))
        // Sun
        drawCircle(Palette.Butter, size.minDimension * 0.09f, Offset(size.width * 0.82f, size.height * 0.2f))
        drawCircle(outline, size.minDimension * 0.09f, Offset(size.width * 0.82f, size.height * 0.2f), style = Stroke(sw))
    }
}

/** A leaf and a sprout, for the moves library. */
@Composable
fun MovesArt(outline: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val sw = size.minDimension * 0.03f
        val cx = size.width / 2
        val base = size.height * 0.88f
        drawLine(outline, Offset(cx, base), Offset(cx, size.height * 0.35f), sw, StrokeCap.Round)
        val leafL = Path().apply {
            moveTo(cx, size.height * 0.6f)
            cubicTo(cx - size.width * 0.32f, size.height * 0.62f, cx - size.width * 0.3f, size.height * 0.3f, cx, size.height * 0.45f)
            close()
        }
        val leafR = Path().apply {
            moveTo(cx, size.height * 0.45f)
            cubicTo(cx + size.width * 0.32f, size.height * 0.42f, cx + size.width * 0.3f, size.height * 0.1f, cx, size.height * 0.3f)
            close()
        }
        drawPath(leafL, Palette.Sage)
        drawPath(leafL, outline, style = Stroke(sw))
        drawPath(leafR, Palette.Teal)
        drawPath(leafR, outline, style = Stroke(sw))
        drawRoundRect(Palette.Sand, Offset(cx - size.width * 0.2f, base), Size(size.width * 0.4f, size.height * 0.08f), CornerRadius(sw * 2))
        drawRoundRect(outline, Offset(cx - size.width * 0.2f, base), Size(size.width * 0.4f, size.height * 0.08f), CornerRadius(sw * 2), style = Stroke(sw))
    }
}

/** A small calendar page with a few day shapes. */
@Composable
fun LogArt(outline: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val sw = size.minDimension * 0.025f
        val w = size.width * 0.62f
        val h = size.height * 0.7f
        val left = (size.width - w) / 2
        val top = size.height * 0.18f
        drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(left, top), Size(w, h), CornerRadius(sw * 4))
        drawRoundRect(Palette.Lavender, Offset(left, top), Size(w, h * 0.22f), CornerRadius(sw * 4))
        drawRoundRect(outline, Offset(left, top), Size(w, h), CornerRadius(sw * 4), style = Stroke(sw))
        val cell = w / 4
        val dots = listOf(Palette.Sage, Palette.Periwinkle, Palette.Butter, Palette.Sage, Palette.Teal, Palette.Periwinkle)
        dots.forEachIndexed { i, c ->
            val col = i % 3
            val row = i / 3
            val center = Offset(left + cell * (col + 0.95f), top + h * 0.45f + row * h * 0.26f)
            drawCircle(c, cell * 0.22f, center)
            drawCircle(outline, cell * 0.22f, center, style = Stroke(sw * 0.8f))
        }
    }
}

/** Two soft sliders, for settings. */
@Composable
fun SettingsArt(outline: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val sw = size.minDimension * 0.025f
        val left = size.width * 0.18f
        val right = size.width * 0.82f
        listOf(0.38f to Palette.Teal, 0.66f to Palette.Lavender).forEachIndexed { i, (y, c) ->
            val cy = size.height * y
            val knob = if (i == 0) 0.62f else 0.35f
            val kx = left + (right - left) * knob
            drawLine(outline.copy(alpha = 0.35f), Offset(left, cy), Offset(right, cy), sw * 3, StrokeCap.Round)
            drawLine(c, Offset(left, cy), Offset(kx, cy), sw * 3, StrokeCap.Round)
            drawCircle(Color.White, size.minDimension * 0.08f, Offset(kx, cy))
            drawCircle(outline, size.minDimension * 0.08f, Offset(kx, cy), style = Stroke(sw))
        }
    }
}
