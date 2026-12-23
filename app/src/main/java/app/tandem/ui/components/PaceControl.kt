package app.tandem.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandem.core.session.Pace
import app.tandem.ui.clinic.LocalLimits
import app.tandem.ui.clinic.SetByProgram

/**
 * Pace: the rest between cues, one setting for everything.
 * "+" always means more time for you; the value is written out and read aloud when it changes.
 */
@Composable
fun PaceControl(
    paceSec: Int,
    /** Inside an open row, which is already a card with the word Pace on it. */
    inRow: Boolean = false,
    onChange: (Int) -> Unit,
) {
    if (inRow) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PanelHeading("Seconds of rest between cues")
            PaceButtons(paceSec, Pace.words(paceSec), onChange)
            PaceNote(paceSec)
        }
    } else {
        SoftCard {
            PaceButtons(paceSec, "$paceSec s rest between cues", onChange)
            PaceNote(paceSec)
        }
    }
}

@Composable
private fun PaceButtons(paceSec: Int, words: String, onChange: (Int) -> Unit) {
    val limit = LocalLimits.current.minPaceSec
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedIconButton(
            onClick = { onChange(Pace.less(paceSec)) },
            enabled = Pace.canTakeLess(paceSec) && paceSec > (limit ?: 0),
            modifier = Modifier.size(52.dp),
        ) { Icon(Icons.Outlined.Remove, contentDescription = "One second less rest") }
        Text(
            words,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedIconButton(
            onClick = { onChange(Pace.more(paceSec)) },
            enabled = Pace.canAddMore(paceSec),
            modifier = Modifier.size(52.dp),
        ) { Icon(Icons.Outlined.Add, contentDescription = "One second more rest") }
    }
    if (limit != null) SetByProgram("Set by your program: at least ${Pace.words(limit)}.")
}

@Composable
private fun PaceNote(paceSec: Int) = Note(
    (if (paceSec == 0) "No rest: each cue fades straight into the next. " else "The rest after you finish a cue, before the next one fades in. ") +
        "Plus gives you more time. " +
        "A low-energy or foggy day adds more; it never takes any away.",
)
