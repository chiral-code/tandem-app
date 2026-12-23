package app.tandem.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import app.tandem.core.game.KeyPattern
import app.tandem.core.game.KeyPicture
import app.tandem.core.game.KeyShape

/** The key shapes, patterns and pictures, drawn on a 100 by 100 grid and scaled to any size. */
object KeyArt {
    private const val GRID = 100f
    private const val SHAPE_STROKE = 5f
    private const val LINE = 7f

    private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

    private val circle by lazy { path("M50 8 A42 42 0 1 1 49.9 8 Z") }
    private val square by lazy { path("M22 12 H78 A10 10 0 0 1 88 22 V78 A10 10 0 0 1 78 88 H22 A10 10 0 0 1 12 78 V22 A10 10 0 0 1 22 12 Z") }
    private val triangle by lazy { path("M50 11 L93 86 H7 Z") }
    private val diamond by lazy { path("M50 5 L95 50 L50 95 L5 50 Z") }

    /** A color with no shape: a wide pill, two grids across, unlike any of the shapes. */
    private val pill by lazy { path("M44 6 H156 A44 44 0 0 1 156 94 H44 A44 44 0 0 1 44 6 Z") }
    const val PILL_WIDTH = 2f
    private const val PILL_PATTERN = 1.3f

    /** The rounded tile under a letter is the same as the square key. */
    private val tile: Path get() = square

    private val waves by lazy {
        path(
            "M21 39 C26.2 31.7 30.3 31.7 35.5 39 C40.7 46.3 44.8 46.3 50 39 C55.2 31.7 59.3 31.7 64.5 39 C69.7 46.3 73.8 46.3 79 39 " +
                "M21 61 C26.2 53.7 30.3 53.7 35.5 61 C40.7 68.3 44.8 68.3 50 61 C55.2 53.7 59.3 53.7 64.5 61 C69.7 68.3 73.8 68.3 79 61",
        )
    }
    private val petals by lazy {
        path(
            "M50 47 C41 40 41 29 50 21 C59 29 59 40 50 47 Z M53 50 C60 41 71 41 79 50 C71 59 60 59 53 50 Z " +
                "M50 53 C59 60 59 71 50 79 C41 71 41 60 50 53 Z M47 50 C40 59 29 59 21 50 C29 41 40 41 47 50 Z",
        )
    }
    private val dots = listOf(Offset(50f, 44f), Offset(35.3f, 69.5f), Offset(64.7f, 69.5f))
    private const val DOT_RADIUS = 7f
    private val disc by lazy { path("M50 0 A50 50 0 1 1 49.9 0 Z") }
    private val markRing by lazy { path("M50 24 A26 26 0 1 1 49.9 24 Z") }

    private val pictures: Map<KeyPicture, Path> by lazy {
        mapOf(
            KeyPicture.APPLE to path(
                "M50 37 C42 28 21 30 21 53 C21 71 33 86 43 86 C47 86 48 84 50 84 C52 84 53 86 57 86 C67 86 79 71 79 53 C79 30 58 28 50 37 Z " +
                    "M50 37 C50 30 48 24 44 19 M52 27 C55 15 66 11 75 14 C73 25 63 30 52 27 Z",
            ),
            KeyPicture.BOAT to path("M20 66 H80 L70 82 H30 Z M48 66 V18 M48 20 L74 56 H48 M40 32 L24 56 H40 Z"),
            KeyPicture.CROWN to path("M22 74 L17 34 L35 50 L50 24 L65 50 L83 34 L78 74 Z M24 62 H76"),
            KeyPicture.DUCK to path(
                "M49 45 C44 38 46 18 62 18 C74 18 79 28 77 38 C76 44 72 47 71 51 C84 56 84 70 76 77 C68 84 36 84 26 76 C16 68 14 56 17 46 " +
                    "C26 56 40 56 49 45 Z M77 28 L91 34 L77 40 M63 31 V31.2 M36 59 C46 57 57 59 60 65 C54 73 41 73 36 59 Z",
            ),
        )
    }

    private fun shapePath(shape: KeyShape): Path = when (shape) {
        KeyShape.CIRCLE -> circle
        KeyShape.SQUARE -> square
        KeyShape.TRIANGLE -> triangle
        KeyShape.DIAMOND -> diamond
    }

    /** Runs [block] on the 100-unit grid, leaving [inset] pixels on every side for the edge. */
    fun DrawScope.onGrid(inset: Float, block: DrawScope.(unit: Float) -> Unit) {
        val unit = (size.height - 2 * inset) / GRID
        withTransform({
            translate(inset, inset)
            scale(unit, unit, Offset.Zero)
        }) { block(unit) }
    }

    /** A shape in its fill, with its pattern and outline in [ink], and a soft [edge] outside it on dark backgrounds. */
    fun DrawScope.shapeFace(
        shape: KeyShape,
        fill: Color,
        ink: Color,
        pattern: KeyPattern?,
        edge: Color?,
        edgeWidth: Float,
        patternInk: Color = ink,
        stroke: Float = SHAPE_STROKE,
    ) {
        val outline = shapePath(shape)
        edge?.let { drawPath(outline, it, style = Stroke(SHAPE_STROKE + 2 * edgeWidth, join = StrokeJoin.Round)) }
        drawPath(outline, fill)
        pattern?.let { p -> clipPath(outline) { placed(p, shape) { motif(p, patternInk) } } }
        drawPath(outline, ink, style = Stroke(stroke, join = StrokeJoin.Round))
    }

    /** A color on its own: a wide pill with its pattern in the middle. */
    fun DrawScope.pillFace(fill: Color, ink: Color, pattern: KeyPattern?, edge: Color?, edgeWidth: Float) {
        edge?.let { drawPath(pill, it, style = Stroke(SHAPE_STROKE + 2 * edgeWidth, join = StrokeJoin.Round)) }
        drawPath(pill, fill)
        pattern?.let { p ->
            clipPath(pill) {
                withTransform({
                    translate(GRID / 2, 0f)
                    if (p != KeyPattern.HALF) scale(PILL_PATTERN, PILL_PATTERN, Offset(GRID / 2, GRID / 2))
                    if (p == KeyPattern.DOTS) translate(0f, -DOTS_LIFT)
                }) { motif(p, ink) }
            }
        }
        drawPath(pill, ink, style = Stroke(SHAPE_STROKE, join = StrokeJoin.Round))
    }

    /** The tile a letter sits on. */
    fun DrawScope.tileFace(fill: Color, outline: Color?, edge: Color?, edgeWidth: Float) {
        edge?.let { drawPath(tile, it, style = Stroke(2 * edgeWidth, join = StrokeJoin.Round)) }
        drawPath(tile, fill)
        outline?.let { drawPath(tile, it, style = Stroke(SHAPE_STROKE, join = StrokeJoin.Round)) }
    }

    /** A picture on a full circle of its key's color. [scale] is the picture's share of the circle. */
    fun DrawScope.pictureFace(picture: KeyPicture, fill: Color, ink: Color, edge: Color?, edgeWidth: Float, scale: Float) {
        val middle = Offset(GRID / 2, GRID / 2)
        edge?.let { drawCircle(it, GRID / 2 + edgeWidth, middle) }
        drawCircle(fill, GRID / 2, middle)
        withTransform({
            translate(GRID * (1 - scale) / 2, GRID * (1 - scale) / 2)
            scale(scale, scale, Offset.Zero)
        }) {
            drawPath(pictures.getValue(picture), ink, style = Stroke(LINE, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }

    /** Runs [block] on a smaller grid of its own, centered on [center]. */
    fun DrawScope.within(center: Offset, scale: Float, block: DrawScope.() -> Unit) = withTransform({
        translate(center.x - GRID / 2 * scale, center.y - GRID / 2 * scale)
        scale(scale, scale, Offset.Zero)
    }) { block() }

    /** A shape drawn straight on the cue circle, in heavier lines since it is seen from across a room. */
    fun DrawScope.shapeOnDisc(shape: KeyShape, disc: Color, ink: Color, pattern: KeyPattern?, patternInk: Color = ink) =
        shapeFace(shape, disc, ink, pattern, edge = null, edgeWidth = 0f, patternInk = patternInk, stroke = LINE)

    fun DrawScope.picture(picture: KeyPicture, ink: Color) =
        drawPath(pictures.getValue(picture), ink, style = Stroke(LINE, cap = StrokeCap.Round, join = StrokeJoin.Round))

    /** A color with no shape: its pattern straight on the cue circle. Half shades the circle itself. */
    fun DrawScope.patternOnDisc(pattern: KeyPattern, ink: Color, center: Offset, scale: Float) {
        if (pattern == KeyPattern.HALF) {
            clipPath(disc) { motif(pattern, ink) }
        } else {
            within(Offset(center.x, center.y - if (pattern == KeyPattern.DOTS) DOTS_LIFT * scale else 0f), scale) { motif(pattern, ink) }
        }
    }

    /** A small pattern by itself, centered on [center], to sit under a letter or word. */
    fun DrawScope.patternMark(pattern: KeyPattern, ink: Color, center: Offset, scale: Float) {
        val lift = if (pattern == KeyPattern.DOTS) DOTS_LIFT else 0f
        withTransform({
            translate(center.x - GRID / 2 * scale, center.y - (GRID / 2 + lift) * scale)
            scale(scale, scale, Offset.Zero)
        }) {
            if (pattern == KeyPattern.HALF) {
                // Half of nothing would be a bar, so the mark is a small half-shaded circle.
                clipPath(markRing) { motif(pattern, ink) }
                drawPath(markRing, ink, style = Stroke(LINE, join = StrokeJoin.Round))
            } else {
                motif(pattern, ink)
            }
        }
    }

    /** The dots are set for a triangle; elsewhere they move up to sit in the middle. */
    private const val DOTS_LIFT = 11f

    /** Fits a pattern inside a shape it was not drawn for, as happens when pairs are shuffled. */
    private fun DrawScope.placed(pattern: KeyPattern, shape: KeyShape, block: DrawScope.() -> Unit) {
        val (drop, scale) = when {
            pattern == KeyPattern.HALF -> 0f to 1f
            pattern == KeyPattern.DOTS -> (if (shape == KeyShape.TRIANGLE) 0f else -DOTS_LIFT) to 1f
            shape == KeyShape.TRIANGLE -> 13f to 0.62f
            pattern == KeyPattern.WAVES && shape == KeyShape.DIAMOND -> 0f to 0.8f
            else -> 0f to 1f
        }
        withTransform({
            translate(0f, drop)
            scale(scale, scale, Offset(GRID / 2, GRID / 2))
        }) { block() }
    }

    private fun DrawScope.motif(pattern: KeyPattern, ink: Color) {
        when (pattern) {
            // Wider than the grid, so it also fills a pill from end to end.
            KeyPattern.HALF -> drawRect(ink, Offset(-GRID, GRID / 2), Size(GRID * 3, GRID / 2))
            KeyPattern.WAVES -> drawPath(waves, ink, style = Stroke(LINE, cap = StrokeCap.Round))
            KeyPattern.DOTS -> dots.forEach { drawCircle(ink, DOT_RADIUS, it) }
            KeyPattern.PETALS -> drawPath(petals, ink)
        }
    }
}
