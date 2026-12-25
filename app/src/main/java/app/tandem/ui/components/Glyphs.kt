package app.tandem.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandem.core.checkin.DayShape
import app.tandem.core.game.KeyShape

/** The outline a plain glyph can take: check-in shapes and the small shapes beside a promise. */
enum class GlyphOutline { CIRCLE, SQUARE, TRIANGLE, DIAMOND, TILE }

/** Only the four plainest shapes are used this way. */
fun KeyShape?.outline(): GlyphOutline = when (this) {
    KeyShape.CIRCLE -> GlyphOutline.CIRCLE
    KeyShape.SQUARE -> GlyphOutline.SQUARE
    KeyShape.TRIANGLE -> GlyphOutline.TRIANGLE
    KeyShape.DIAMOND -> GlyphOutline.DIAMOND
    KeyShape.STAR, KeyShape.HEART, null -> GlyphOutline.TILE
}

/** A small filled shape with an outline, so it reads even where the fill is soft. Key faces are drawn in KeyArt. */
@Composable
fun CueGlyph(
    shape: KeyShape?,
    fill: Color?,
    outline: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Dp = 2.dp,
) {
    Glyph(shape.outline(), fill, outline, modifier.size(size), strokeWidth)
}

@Composable
fun Glyph(
    kind: GlyphOutline,
    fill: Color?,
    outline: Color,
    modifier: Modifier,
    strokeWidth: Dp = 2.dp,
) {
    Canvas(modifier) {
        val sw = strokeWidth.toPx()
        val area = Rect(sw, sw, size.width - sw, size.height - sw)
        val path = glyphPath(kind, area)
        fill?.let { drawPath(path, it) }
        drawPath(path, outline, style = Stroke(sw, join = StrokeJoin.Round))
    }
}

fun glyphPath(kind: GlyphOutline, r: Rect): Path = Path().apply {
    when (kind) {
        GlyphOutline.CIRCLE -> addOval(r)
        GlyphOutline.SQUARE -> addRoundRect(RoundRect(r, CornerRadius(r.minDimension * 0.12f)))
        GlyphOutline.TILE -> addRoundRect(RoundRect(r, CornerRadius(r.minDimension * 0.24f)))
        GlyphOutline.TRIANGLE -> {
            moveTo(r.center.x, r.top)
            lineTo(r.right, r.bottom)
            lineTo(r.left, r.bottom)
            close()
        }
        GlyphOutline.DIAMOND -> {
            moveTo(r.center.x, r.top)
            lineTo(r.right, r.center.y)
            lineTo(r.center.x, r.bottom)
            lineTo(r.left, r.center.y)
            close()
        }
    }
}

@Composable
fun DayGlyph(
    shape: DayShape,
    fill: Color,
    outline: Color,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    strokeWidth: Dp = 1.5.dp,
) {
    val kind = when (shape) {
        DayShape.CIRCLE -> GlyphOutline.CIRCLE
        DayShape.ROUNDED_SQUARE -> GlyphOutline.TILE
        DayShape.TRIANGLE -> GlyphOutline.TRIANGLE
        DayShape.DIAMOND -> GlyphOutline.DIAMOND
    }
    Glyph(kind, fill, outline, modifier.size(size), strokeWidth)
}
