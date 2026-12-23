package app.tandem.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.tandem.R
import app.tandem.data.FontChoice
import app.tandem.data.TextSize

@OptIn(ExperimentalTextApi::class)
private fun inter(weight: Int) = Font(
    R.font.inter,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Default sans (Inter, SIL OFL). Settings still stores it under its old name, ROUNDED. */
val DefaultSans = FontFamily(inter(400), inter(500), inter(600), inter(700))

/** Atkinson Hyperlegible (SIL OFL): letters made hard to confuse. */
val Atkinson = FontFamily(
    Font(R.font.atkinson_regular, FontWeight.Normal),
    Font(R.font.atkinson_bold, FontWeight.SemiBold),
    Font(R.font.atkinson_bold, FontWeight.Bold),
)

/** OpenDyslexic (SIL OFL). */
val OpenDyslexic = FontFamily(
    Font(R.font.opendyslexic_regular, FontWeight.Normal),
    Font(R.font.opendyslexic_bold, FontWeight.SemiBold),
    Font(R.font.opendyslexic_bold, FontWeight.Bold),
)

fun familyFor(choice: FontChoice): FontFamily = when (choice) {
    FontChoice.ROUNDED -> DefaultSans
    FontChoice.ATKINSON -> Atkinson
    FontChoice.OPEN_DYSLEXIC -> OpenDyslexic
}

private fun TextUnit.times(f: Float): TextUnit = (value * f).sp

private fun style(family: FontFamily, size: Int, line: Int, weight: FontWeight, scale: Float) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp.times(scale),
    lineHeight = line.sp.times(scale),
)

/** Slightly larger than Material defaults, then scaled by the Large text setting. */
fun tandemTypography(font: FontChoice, size: TextSize): Typography {
    val f = familyFor(font)
    val s = TextSize.forFont(font, size).scale
    return Typography(
        displayLarge = style(f, 56, 64, FontWeight.SemiBold, s),
        displayMedium = style(f, 44, 52, FontWeight.SemiBold, s),
        displaySmall = style(f, 36, 44, FontWeight.SemiBold, s),
        headlineLarge = style(f, 32, 40, FontWeight.SemiBold, s),
        headlineMedium = style(f, 28, 36, FontWeight.SemiBold, s),
        headlineSmall = style(f, 24, 32, FontWeight.SemiBold, s),
        titleLarge = style(f, 22, 28, FontWeight.SemiBold, s),
        titleMedium = style(f, 18, 24, FontWeight.SemiBold, s),
        titleSmall = style(f, 16, 22, FontWeight.SemiBold, s),
        bodyLarge = style(f, 17, 25, FontWeight.Normal, s),
        bodyMedium = style(f, 15, 22, FontWeight.Normal, s),
        bodySmall = style(f, 14, 20, FontWeight.Normal, s),
        labelLarge = style(f, 16, 22, FontWeight.SemiBold, s),
        labelMedium = style(f, 14, 20, FontWeight.SemiBold, s),
        labelSmall = style(f, 13, 18, FontWeight.SemiBold, s),
    )
}
