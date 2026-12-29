package app.tandem.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandem.core.game.Face
import app.tandem.core.game.KeyColor
import app.tandem.core.game.KeyPattern
import app.tandem.core.game.KeyShape
import app.tandem.ui.components.KeyArt.onGrid
import app.tandem.ui.components.KeyArt.patternMark
import app.tandem.ui.components.KeyArt.patternOnDisc
import app.tandem.ui.components.KeyArt.picture
import app.tandem.ui.components.KeyArt.shapeOnDisc
import app.tandem.ui.components.KeyArt.within
import app.tandem.ui.theme.Palette

/** The color that fills the cue circle for a face: the key's own, or a plain dim one when the game hides the color. */
fun Face.discColor(colorBlind: Boolean): Color = keyColor?.ui(colorBlind) ?: Palette.StageCard

internal val Face.keyColor: KeyColor?
    get() = when (this) {
        is Face.Glyph -> color
        is Face.Swatch -> color
        is Face.Picture -> color
        is Face.InkWord -> ink
        is Face.PatternOnly -> null
    }

/**
 * A cue as a full circle: the key's color, with its shape, letter or picture inside in a deeper
 * shade. Everything is drawn on a 100-unit grid, so it looks the same at any size.
 * [reps] above one adds the number underneath. Screen readers get the words from the caller.
 */
@Composable
fun CueDisc(
    face: Face,
    colorBlind: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    reps: Int = 1,
    edge: Color? = null,
) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontFamily = MaterialTheme.typography.titleLarge.fontFamily, fontWeight = FontWeight.SemiBold)
    Canvas(modifier.size(size)) {
        val inset = if (edge == null) 0f else 2.dp.toPx()
        val disc = face.discColor(colorBlind)
        val ink = face.keyColor?.uiShade(colorBlind) ?: Palette.CueInk
        edge?.let { drawCircle(it) }
        drawCircle(disc, this.size.minDimension / 2 - inset)
        val many = reps > 1
        val middle = Offset(50f, if (many) 41f else 50f)
        val scale = if (many) 0.5f else 0.52f
        fun letters(text: String, height: Float, y: Float, color: Color = ink, fit: String? = null) =
            word(measurer, style, text, color, height, Offset(50f, y), inset, fit)
        when (face) {
            is Face.Glyph -> when {
                face.shape != null -> onGrid(inset) { within(middle, scale) { shapeOnDisc(face.shape, disc, ink, face.color?.pattern) } }
                face.patternMark && face.color != null -> {
                    letters(face.label.orEmpty(), if (many) 36f else 46f, if (many) 27f else 37f)
                    onGrid(inset) { patternMark(face.color.pattern, ink, Offset(50f, if (many) 57f else 73f), if (many) 0.3f else 0.4f) }
                }
                else -> letters(face.label.orEmpty(), if (many) 46f else 54f, if (many) 38f else 50f)
            }
            is Face.PatternOnly -> onGrid(inset) {
                within(middle, scale) { shapeOnDisc(KeyShape.CIRCLE, disc, ink, face.pattern, patternInk = ink.copy(alpha = 0.7f)) }
            }
            is Face.Swatch -> if (!face.plain) onGrid(inset) { patternOnDisc(face.color.pattern, ink, middle, if (many) 0.75f else 0.85f) }
            is Face.Picture -> onGrid(inset) { within(middle, scale) { picture(face.picture, ink) } }
            is Face.InkWord -> {
                // Every word is as big as the longest one can be, so its size never gives it away.
                letters(face.word, MAX_WORD, if (many) 34f else if (face.plain) 50f else 42f, fit = LONGEST_WORD)
                if (!face.plain) onGrid(inset) { patternMark(face.ink.pattern, ink, Offset(50f, if (many) 57f else 70f), if (many) 0.3f else 0.4f) }
            }
        }
        if (many) {
            // On a half-shaded circle the number sits on the shade, so it takes the light color.
            val onShade = face is Face.Swatch && !face.plain && face.color.pattern == KeyPattern.HALF
            // With nothing else in the circle, the number has the middle to itself.
            if (face is Face.Swatch && face.plain) letters("$reps", 54f, 50f) else letters("$reps", 21f, 80f, if (onShade) disc else ink)
        }
    }
}

private val LONGEST_WORD = KeyColor.entries.maxBy { it.word.length }.word.uppercase()
private const val MAX_WORD = 24f

/** The widest a word may be, in grid units, so it stays well inside the circle. */
private const val WORD_WIDTH = 76f

/** Draws [text] centered on [center]. Sizes are in grid units, so they follow the circle, not the text size setting. */
private fun DrawScope.word(
    measurer: TextMeasurer,
    style: TextStyle,
    text: String,
    color: Color,
    height: Float,
    center: Offset,
    inset: Float,
    fit: String?,
) {
    val unit = (size.minDimension - 2 * inset) / 100f
    var px = height * unit
    fit?.let {
        val wide = measurer.measure(it, style.copy(fontSize = px.toSp())).size.width
        if (wide > WORD_WIDTH * unit) px *= WORD_WIDTH * unit / wide
    }
    val layout = measurer.measure(text, style.copy(fontSize = px.toSp(), lineHeight = px.toSp(), color = color), maxLines = 1, softWrap = false)
    drawText(layout, topLeft = Offset(inset + center.x * unit - layout.size.width / 2f, inset + center.y * unit - layout.size.height / 2f))
}