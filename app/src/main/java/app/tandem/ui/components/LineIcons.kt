package app.tandem.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Thin line icons for the bottom bar. A picked tab gets a slightly heavier line as well as its pill. */
object LineIcons {
    private const val THIN = 1.8f
    private const val BOLD = 2.3f

    private val homePaths = arrayOf("M3 10.5L12 3l9 7.5", "M5 9.5V19a1.5 1.5 0 0 0 1.5 1.5h11A1.5 1.5 0 0 0 19 19V9.5")
    private val movesPaths = arrayOf("M6.5 6.5v11", "M17.5 6.5v11", "M3 9.5v5", "M21 9.5v5", "M6.5 12h11")
    private val logPaths = arrayOf(
        "M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3z",
        "M8.5 9.5h7", "M8.5 13h7", "M8.5 16.5h4",
    )
    private val settingsPaths = arrayOf(
        "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0z",
        "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 " +
            "1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06" +
            "a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2" +
            "h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06a1.65 1.65 0 0 0 " +
            "1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33" +
            "l.06-.06a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 " +
            "2 2 0 0 1-2 2h-.09a1.65 1.65 0 0 0-1.51 1z",
    )

    val Home = pair("Home", homePaths)
    val Moves = pair("Moves", movesPaths)
    val Log = pair("Log", logPaths)
    val Settings = pair("Settings", settingsPaths)

    /** Unpicked and picked versions of one icon. */
    class Pair(val thin: ImageVector, val bold: ImageVector) {
        fun forState(selected: Boolean) = if (selected) bold else thin
    }

    private fun pair(name: String, paths: Array<String>) = Pair(build(name, THIN, paths), build("$name.bold", BOLD, paths))

    private fun build(name: String, stroke: Float, paths: Array<String>): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        paths.forEach { d ->
            b.addPath(
                PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black), // Icon tints it to the theme's ink
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    /** The logo's loop, cropped close, for small tiles. Same curve as the launcher icon; the tile gives it its color. */
    val LogoLoop: ImageVector = ImageVector.Builder("Logo", 61.dp, 38.5.dp, 488f, 308f).apply {
        addGroup(translationX = -67f, translationY = -109f)
        addPath(
            PathParser().parsePathString(
                "M82,402 C200,388 300,342 345,292 C392,240 398,140 312,124 C238,112 214,196 252,246 " +
                    "C285,292 340,322 412,322 C470,322 510,312 540,298",
            ).toNodes(),
            fill = null,
            stroke = SolidColor(Color(0xFFE8BA4C)),
            strokeLineWidth = 30f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        clearGroup()
    }.build()
}
