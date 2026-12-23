package app.tandem.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import app.tandem.core.a11y.Contrast
import app.tandem.data.Accent
import app.tandem.data.Settings
import app.tandem.data.ThemeChoice

/** Soft tints for the illustrated cards, matched to the light or dark base. */
data class CardTints(
    val sage: Color,
    val teal: Color,
    val periwinkle: Color,
    val lavender: Color,
    val butter: Color,
    val peach: Color,
)

val LocalCardTints = staticCompositionLocalOf {
    CardTints(Palette.SageTint, Palette.TealTint, Palette.PeriwinkleTint, Palette.LavenderTint, Palette.ButterTint, Palette.PeachTint)
}

/**
 * The brand's highlight: gold, or the person's own color in the Custom theme. Everything that
 * would be gold uses this, the logo included, so a custom color reaches every screen.
 */
data class Highlight(
    /** For fills, rings, icons and large words, on charcoal or under dark text. */
    val color: Color,
    /** The same color, deep enough for small words on this theme's cards and pages. */
    val smallText: Color,
)

val LocalHighlight = staticCompositionLocalOf { Highlight(Palette.Gold, Palette.GoldText) }

fun highlightFor(settings: Settings): Highlight {
    val dark = isDark(settings)
    if (settings.theme != ThemeChoice.CUSTOM) return Highlight(Palette.Gold, if (dark) Palette.Gold else Palette.GoldText)
    val a = accentColor(settings.customAccent)
    return Highlight(a, if (dark) a else deepAccent(a))
}

/** A pastel deepened until small text in it reads on the light Custom theme's cards, page and tints. */
private fun deepAccent(a: Color): Color = Color(
    Contrast.deepenForText(
        accent = a.argbLong(),
        ink = Palette.Ink.argbLong(),
        backgrounds = listOf(Palette.Card.argbLong(), lerp(Palette.Paper, a, 0.08f).argbLong(), lerp(Palette.Card, a, 0.25f).argbLong()),
    ),
)

fun accentColor(accent: Accent): Color = when (accent) {
    Accent.SAGE -> Palette.Sage
    Accent.TEAL -> Palette.Teal
    Accent.PERIWINKLE -> Palette.Periwinkle
    Accent.LAVENDER -> Palette.Lavender
    Accent.PEACH -> Palette.Peach
    Accent.BUTTER -> Palette.Butter
}

/** Light: the logo turned inside out. Charcoal buttons carry gold text; gold stays in tints. */
val LightScheme = lightColorScheme(
    primary = Palette.Charcoal,
    onPrimary = Palette.Gold,
    primaryContainer = Palette.GoldTint,
    onPrimaryContainer = Palette.Ink,
    secondary = Palette.Charcoal,
    onSecondary = Palette.Gold,
    secondaryContainer = Palette.GoldTint,
    onSecondaryContainer = Palette.Ink,
    tertiary = Palette.Charcoal,
    background = Palette.Paper,
    onBackground = Palette.Ink,
    surface = Palette.Card,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.PaperAlt,
    onSurfaceVariant = Palette.InkSoft,
    surfaceContainer = Palette.Card,
    surfaceContainerHigh = Palette.Card,
    surfaceContainerLow = Palette.Paper,
    outline = Palette.Line,
    outlineVariant = Palette.Line,
)

/** Dark: the logo itself. Gold buttons carry charcoal text on charcoal surfaces. */
val DarkScheme = darkColorScheme(
    primary = Palette.Gold,
    onPrimary = Palette.Night,
    primaryContainer = Palette.GoldNight,
    onPrimaryContainer = Palette.Moon,
    secondary = Palette.Gold,
    onSecondary = Palette.Night,
    secondaryContainer = Palette.GoldNight,
    onSecondaryContainer = Palette.Moon,
    tertiary = Palette.Gold,
    background = Palette.Night,
    onBackground = Palette.Moon,
    surface = Palette.NightCard,
    onSurface = Palette.Moon,
    surfaceVariant = Palette.NightAlt,
    onSurfaceVariant = Palette.MoonSoft,
    surfaceContainer = Palette.NightCard,
    surfaceContainerHigh = Palette.NightCard,
    surfaceContainerLow = Palette.Night,
    outline = Palette.NightLine,
    outlineVariant = Palette.NightLine,
)

/** Custom: the light or dark theme with someone's favorite color wherever the gold would be. */
fun customScheme(accent: Accent, dark: Boolean): ColorScheme {
    val a = accentColor(accent)
    return if (dark) {
        DarkScheme.copy(
            primary = a,
            onPrimary = Palette.Night,
            primaryContainer = lerp(Palette.NightCard, a, 0.25f),
            secondary = a,
            onSecondary = Palette.Night,
            secondaryContainer = lerp(Palette.NightCard, a, 0.25f),
        )
    } else {
        // As in the light theme: charcoal buttons carry the color, and it tints whatever is picked.
        val bg = lerp(Palette.Paper, a, 0.08f)
        LightScheme.copy(
            onPrimary = a,
            primaryContainer = lerp(Palette.Card, a, 0.25f),
            onSecondary = a,
            secondaryContainer = lerp(Palette.Card, a, 0.25f),
            background = bg,
            surfaceVariant = bg,
            surfaceContainerLow = bg,
        )
    }
}

private fun Color.argbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

fun isDark(settings: Settings): Boolean = when (settings.theme) {
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
    ThemeChoice.CUSTOM -> settings.customDark
}

private val TandemShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TandemTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = isDark(settings)
    val scheme = when (settings.theme) {
        ThemeChoice.LIGHT -> LightScheme
        ThemeChoice.DARK -> DarkScheme
        ThemeChoice.CUSTOM -> customScheme(settings.customAccent, settings.customDark)
    }
    val tints = if (dark) {
        CardTints(
            sage = Color(0xFF2E4034), teal = Color(0xFF2A4442), periwinkle = Color(0xFF2E3B55),
            lavender = Color(0xFF3A3552), butter = Color(0xFF4A4430), peach = Color(0xFF4A3832),
        )
    } else {
        LocalCardTints.current
    }
    // Status and navigation bar icons follow the app theme, not the phone's.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalCardTints provides tints, LocalHighlight provides highlightFor(settings)) {
        MaterialTheme(
            colorScheme = scheme,
            typography = tandemTypography(settings.font, settings.textSize),
            shapes = TandemShapes,
            content = content,
        )
    }
}

/** The session's own dim colors, for a page built from the usual parts. The same in light and dark themes. */
@Composable
fun StageColors(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme.copy(
        primary = LocalHighlight.current.color,
        onPrimary = Palette.Night,
        primaryContainer = Palette.StageButton,
        onPrimaryContainer = Palette.CueInk,
        background = Palette.CueStage,
        onBackground = Palette.CueInk,
        surface = Palette.StageCard,
        onSurface = Palette.CueInk,
        onSurfaceVariant = Palette.MoonSoft,
        outline = Palette.StageLine,
    )
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        androidx.compose.material3.Surface(color = scheme.background, contentColor = scheme.onBackground, content = content)
    }
}
