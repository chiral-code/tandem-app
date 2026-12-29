package app.tandem.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandem.core.game.CueLook
import app.tandem.core.game.Face
import app.tandem.core.game.KeyColor
import app.tandem.core.game.KeyShape
import app.tandem.ui.theme.Palette

/**
 * All the cue colors side by side, next to the switch that changes them, so someone can see for
 * themselves whether they can tell them apart. The standard purple and blue look almost the same to
 * some people. Lives in Settings only.
 */
@Composable
fun ColorCheck(colorBlind: Boolean, onColorBlind: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Do these all look different to you?",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        KeyColor.entries.chunked(3).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { c ->
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) { },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CueDisc(Face.Swatch(c, plain = true), colorBlind, 52.dp, edge = darkEdge())
                    Text(c.word, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            }
        } }
        PlainSwitchRow(
            "Color-blind palette",
            colorBlind,
            onColorBlind,
            detail = if (colorBlind) "These colors are picked to stay apart for common color blindness." else "If any two look alike, turn this on.",
        )
    }
}

/** Two small circles that show what a look puts in the cue. */
@Composable
fun LookSamples(look: CueLook, colorBlind: Boolean, size: Dp, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(KeyColor.PURPLE to KeyShape.CIRCLE, KeyColor.BLUE to KeyShape.SQUARE).forEach { (color, shape) ->
            val face = if (look == CueLook.JUST_COLOR) Face.Swatch(color, plain = true) else Face.Glyph(shape, color)
            CueDisc(face, colorBlind, size, edge = darkEdge())
        }
    }
}

@Composable
private fun darkEdge() = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Palette.MoonSoft else null

/** A switch with no card of its own, for inside an open row. */
@Composable
fun PlainSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) =
    SwitchRow(title, checked, onChange, detail, card = false)
