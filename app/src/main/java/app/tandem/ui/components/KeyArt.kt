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
    private val star by lazy { path("M50.0 5.0 L64.1 33.6 L95.7 38.2 L72.8 60.4 L78.2 91.8 L50.0 77.0 L21.8 91.8 L27.2 60.4 L4.3 38.2 L35.9 33.6 Z") }
    private val heart by lazy { path("M50 90 C20 68 7 50 7 33 C7 18 18 9 30 9 C39 9 46 14 50 22 C54 14 61 9 70 9 C82 9 93 18 93 33 C93 50 80 68 50 90 Z") }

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
    private const val RING_RADIUS = 18f
    private const val RING_LINE = 11f
    private val plus by lazy { path("M50 27 V73 M27 50 H73") }
    private const val PLUS_LINE = 12f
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
            KeyPicture.FISH to path("M16 50 C28 28 54 28 68 50 C54 72 28 72 16 50 Z M68 50 L86 34 V66 Z M33 45 V45.2"),
            KeyPicture.HOUSE to path("M18 48 L50 20 L82 48 M27 41 V82 H73 V41 M43 82 V60 H57 V82"),
            KeyPicture.KEY to path("M34 32 A18 18 0 1 1 33.9 32 Z M52 50 H86 M72 50 V63 M84 50 V63"),
            KeyPicture.LEAF to path("M22 78 C14 40 40 18 80 20 C82 60 60 86 22 78 Z M22 78 L58 42"),
            KeyPicture.MOON to path("M62 16 A36 36 0 1 0 84 62 A30 30 0 0 1 62 16 Z"),
            KeyPicture.SUN to path("M50 33 A17 17 0 1 1 49.9 33 Z M50 12 V19 M50 81 V88 M12 50 H19 M81 50 H88 M23 23 L28 28 M72 72 L77 77 M77 23 L72 28 M28 72 L23 77"),
            KeyPicture.TREE to path("M50 14 L74 44 H64 L82 70 H18 L36 44 H26 Z M50 70 V88"),
            KeyPicture.CUP to path("M22 34 H68 V62 C68 74 60 80 50 80 H40 C30 80 22 74 22 62 Z M68 42 H76 C86 42 86 60 76 60 H68"),
            KeyPicture.BELL to path("M24 70 C32 62 30 50 31 44 C33 30 40 24 50 24 C60 24 67 30 69 44 C70 50 68 62 76 70 Z M50 24 V16 M43 82 C46 86 54 86 57 82"),
            KeyPicture.UMBRELLA to path("M14 52 C16 30 32 18 50 18 C68 18 84 30 86 52 Z M50 52 V76 C50 88 34 88 34 77"),
            KeyPicture.CAR to path("M14 66 V54 L26 50 L36 34 H62 L74 50 L86 54 V66 Z M32 60 A9 9 0 1 1 31.9 60 Z M68 60 A9 9 0 1 1 67.9 60 Z"),
            KeyPicture.BOOK to path("M50 30 C40 22 26 22 14 26 V76 C26 72 40 72 50 80 C60 72 74 72 86 76 V26 C74 22 60 22 50 30 Z M50 30 V80"),
            KeyPicture.CLOCK to path("M50 16 A34 34 0 1 1 49.9 16 Z M50 30 V50 L64 58"),
            KeyPicture.BALLOON to path("M50 12 C70 12 78 26 76 40 C74 54 60 64 50 68 C40 64 26 54 24 40 C22 26 30 12 50 12 Z M50 68 C44 76 56 80 50 90"),
            KeyPicture.GLASSES to path("M30 42 A15 15 0 1 1 29.9 42 Z M70 42 A15 15 0 1 1 69.9 42 Z M45 55 C48 51 52 51 55 55 M15 54 L20 32 M85 54 L80 32"),
            KeyPicture.ENVELOPE to path("M16 26 H84 V76 H16 Z M16 28 L50 56 L84 28"),
        )
    }

    private fun shapePath(shape: KeyShape): Path = when (shape) {
        KeyShape.CIRCLE -> circle
        KeyShape.SQUARE -> square
        KeyShape.TRIANGLE -> triangle
        KeyShape.DIAMOND -> diamond
        KeyShape.STAR -> star
        KeyShape.HEART -> heart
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

    /** A pattern's size inside a star, and inside a heart. */
    private const val SMALL = 0.55f
    private const val SNUG = 0.85f

    /** Fits a pattern inside a shape it was not drawn for, as happens when pairs are shuffled. */
    private fun DrawScope.placed(pattern: KeyPattern, shape: KeyShape, block: DrawScope.() -> Unit) {
        val (drop, scale) = when {
            pattern == KeyPattern.HALF -> 0f to 1f
            shape == KeyShape.STAR -> (if (pattern == KeyPattern.DOTS) 3f - DOTS_LIFT * SMALL else 3f) to SMALL
            shape == KeyShape.HEART -> (if (pattern == KeyPattern.DOTS) -6f - DOTS_LIFT * SNUG else -6f) to SNUG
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
            KeyPattern.RING -> drawCircle(ink, RING_RADIUS, Offset(GRID / 2, GRID / 2), style = Stroke(RING_LINE))
            KeyPattern.PLUS -> drawPath(plus, ink, style = Stroke(PLUS_LINE, cap = StrokeCap.Round))
        }
    }
}
