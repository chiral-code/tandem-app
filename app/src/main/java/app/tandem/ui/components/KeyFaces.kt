package app.tandem.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandem.core.game.Face
import app.tandem.core.game.KeyColor
import app.tandem.core.game.KeyShape
import app.tandem.ui.components.KeyArt.onGrid
import app.tandem.ui.components.KeyArt.patternMark
import app.tandem.ui.components.KeyArt.pictureFace
import app.tandem.ui.components.KeyArt.pillFace
import app.tandem.ui.components.KeyArt.shapeFace
import app.tandem.ui.components.KeyArt.tileFace
import app.tandem.ui.theme.Palette

/** Colors a face is drawn with: on the dim session stage, or on a theme card. */
data class FaceInk(
    val outline: Color,
    val neutralFill: Color,
    val text: Color,
    /** A soft gray edge on dark backgrounds, so the dark parts of a key don't disappear into them. */
    val edge: Color?,
) {
    companion object {
        val Stage = FaceInk(Palette.CueInk, Palette.NightCard, Palette.CueInk, edge = Palette.MoonSoft)

        @Composable
        fun card(): FaceInk {
            val colors = MaterialTheme.colorScheme
            return FaceInk(
                colors.onSurface,
                colors.surfaceVariant,
                colors.onSurface,
                edge = if (colors.surface.luminance() < 0.5f) Palette.MoonSoft else null,
            )
        }
    }
}

fun KeyColor.ui(colorBlind: Boolean): Color = Color(argb(colorBlind))

/** The deeper tone the shape, pattern, letter or picture is drawn in, on top of the color. */
fun KeyColor.uiShade(colorBlind: Boolean): Color = Color(shade(colorBlind))

/**
 * Draws one key face: a shape with its pattern, a letter or a picture, on the key's color.
 * Screen readers get the words from the cue, not from here.
 */
@Composable
fun KeyFace(face: Face, colorBlind: Boolean, size: Dp, ink: FaceInk, modifier: Modifier = Modifier) {
    when (face) {
        is Face.Glyph -> {
            val fill = face.color?.ui(colorBlind) ?: ink.neutralFill
            val shade = face.color?.uiShade(colorBlind) ?: ink.outline
            val edge = if (face.color != null) ink.edge else null
            val mark = if (face.patternMark) face.color?.pattern else null
            Box(modifier, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(size)) {
                    onKeyGrid(edge) { edgeWidth ->
                        if (face.shape != null) {
                            shapeFace(face.shape, fill, shade, if (face.label == null) face.color?.pattern else null, edge, edgeWidth)
                        } else {
                            tileFace(fill, outline = if (face.color == null) shade else null, edge, edgeWidth)
                        }
                        mark?.let { patternMark(it, shade, Offset(50f, 70f), 0.5f) }
                    }
                }
                face.label?.let {
                    val letter = if (mark == null) 0.56f else 0.4f
                    FaceText(it, shade, size * letter, Modifier.offset(y = if (mark == null) 0.dp else size * -0.16f))
                }
            }
        }
        is Face.PatternOnly -> Canvas(modifier.size(size)) {
            // Softer than the outline, so a half-shaded circle is never a big bright patch on the dim stage.
            onKeyGrid(null) { shapeFace(KeyShape.CIRCLE, ink.neutralFill, ink.outline, face.pattern, null, 0f, patternInk = ink.outline.copy(alpha = 0.7f)) }
        }
        is Face.Swatch -> if (face.plain) Canvas(modifier.size(size)) {
            onKeyGrid(ink.edge) { edgeWidth ->
                shapeFace(KeyShape.CIRCLE, face.color.ui(colorBlind), face.color.uiShade(colorBlind), null, ink.edge, edgeWidth)
            }
        } else Canvas(modifier.width(size * 0.7f * KeyArt.PILL_WIDTH).height(size * 0.7f)) {
            onKeyGrid(ink.edge) { edgeWidth ->
                pillFace(face.color.ui(colorBlind), face.color.uiShade(colorBlind), face.color.pattern, ink.edge, edgeWidth)
            }
        }
        is Face.Picture -> Canvas(modifier.size(size)) {
            onKeyGrid(ink.edge) { edgeWidth ->
                // Small keys give the picture more of the circle, so it stays easy to make out.
                pictureFace(face.picture, face.color.ui(colorBlind), face.color.uiShade(colorBlind), ink.edge, edgeWidth, if (size < 80.dp) 0.72f else 0.52f)
            }
        }
        is Face.InkWord -> Box(modifier, contentAlignment = Alignment.Center) {
            Canvas(Modifier.width(size * KeyArt.PILL_WIDTH).height(size)) {
                onKeyGrid(ink.edge) { edgeWidth ->
                    pillFace(face.ink.ui(colorBlind), face.ink.uiShade(colorBlind), null, ink.edge, edgeWidth)
                    if (!face.plain) patternMark(face.ink.pattern, face.ink.uiShade(colorBlind), Offset(100f, 71f), 0.5f)
                }
            }
            FaceText(face.word, face.ink.uiShade(colorBlind), size * 0.3f, Modifier.offset(y = if (face.plain) 0.dp else size * -0.13f))
        }
    }
}

/** Opens the key grid with room for a 2 dp [edge], and hands over the edge's width in grid units. */
private fun DrawScope.onKeyGrid(edge: Color?, draw: DrawScope.(edgeWidth: Float) -> Unit) {
    val inset = if (edge == null) 0f else 2.dp.toPx()
    onGrid(inset) { unit -> draw(inset / unit) }
}

/** A letter or word that is part of the drawing: it follows the key's size, not the text size setting. */
@Composable
private fun FaceText(text: String, color: Color, height: Dp, modifier: Modifier = Modifier) {
    val fontSize = with(LocalDensity.current) { height.toSp() }
    Text(
        text,
        modifier,
        color = color,
        fontSize = fontSize,
        lineHeight = fontSize,
        maxLines = 1,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
}
