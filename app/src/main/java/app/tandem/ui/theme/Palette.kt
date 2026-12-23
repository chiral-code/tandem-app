package app.tandem.ui.theme

import androidx.compose.ui.graphics.Color

/** The soft Tandem palette. Fills and accents; text always uses the ink colors below. */
object Palette {
    val Sage = Color(0xFF8DBA8F)
    val Teal = Color(0xFF6CB8AE)
    val Periwinkle = Color(0xFF7F9FD6)
    val Lavender = Color(0xFFA894CC)
    val Sand = Color(0xFFDCC8A4)
    val Butter = Color(0xFFEDD67F)
    val Peach = Color(0xFFE8A98A)
    val Navy = Color(0xFF2E3B4E)

    // The logo's two colors: gold on charcoal.
    val Charcoal = Color(0xFF24282C)
    val Gold = Color(0xFFE8BA4C)
    val GoldTint = Color(0xFFF8ECD0)
    val GoldNight = Color(0xFF403C30)
    /** Gold deep enough to read as small text on the light canvas (AA). */
    val GoldText = Color(0xFF80611A)

    // Light surfaces and ink: warm canvas, charcoal ink, charcoal buttons with gold text.
    val Paper = Color(0xFFF3ECE1)
    val Card = Color(0xFFFAF6F0)
    val PaperAlt = Color(0xFFEBE2D4)
    val Ink = Color(0xFF24282C)
    val InkSoft = Color(0xFF61666B)
    val Line = Color(0xFFE6DEC8)

    // Dark surfaces and ink: charcoal, warm white ink, gold buttons with charcoal text.
    val Night = Color(0xFF1B1E22)
    val NightCard = Color(0xFF24282C)
    val NightAlt = Color(0xFF2E3338)
    val NightLine = Color(0xFF433F31)
    val Moon = Color(0xFFF3ECE1)
    val MoonSoft = Color(0xFFB0AAA0)

    /** Dim mid-tone behind cues: cue colors read as a hue change, not a light jump. */
    val CueStage = Color(0xFF232B38)
    val CueInk = Color(0xFFF2F4F7)
    val CueInkOnColor = Color(0xFF16202C)

    // The stage's own soft surfaces: the plain circle and cards, lines, and the Stop button.
    val StageCard = Color(0xFF2C3544)
    val StageLine = Color(0xFF465064)
    val StageButton = Color(0xFF364052)

    // Soft tints for illustrated cards (light theme)
    val SageTint = Color(0xFFE4EFE3)
    val TealTint = Color(0xFFDDEFEC)
    val PeriwinkleTint = Color(0xFFE2E9F6)
    val LavenderTint = Color(0xFFECE6F5)
    val ButterTint = Color(0xFFFAF2D6)
    val PeachTint = Color(0xFFF9E6DC)
}
