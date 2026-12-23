package app.tandem.ui.debug

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandem.core.game.CueTour
import app.tandem.core.session.CueFade
import app.tandem.core.session.Pace
import app.tandem.ui.session.CircleScene
import app.tandem.ui.session.CrossfadingCircle
import app.tandem.ui.theme.Palette
import kotlinx.coroutines.delay

/**
 * Debug builds only. Steps through every color, shape, letter, pattern and picture,
 * then two cues from each game, on the real session stage with the real crossfade.
 * "Play all" goes through every step in the standard palette, then again in the
 * color-blind palette, so one screen recording covers both for the flash checker.
 */
@Composable
fun CueTourScreen(startColorBlind: Boolean, paceSec: Int, onBack: () -> Unit) {
    val steps = remember { CueTour.steps() }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var colorBlind by rememberSaveable { mutableStateOf(startColorBlind) }
    var playing by rememberSaveable { mutableStateOf(false) }
    var between by remember { mutableStateOf(false) }
    val step = steps[index]

    LaunchedEffect(playing, index, colorBlind) {
        between = false
        if (!playing) return@LaunchedEffect
        delay(STEP_MS)
        // As in a session at the same pace: the cue fades out, words show, then the next fades in.
        between = true
        delay(Pace.pauseMs(paceSec).toLong())
        when {
            index < steps.lastIndex -> index++
            !colorBlind -> { colorBlind = true; index = 0 }
            else -> playing = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.CueStage)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Cue tour · ${step.section} · ${index + 1} of ${steps.size}",
                color = Palette.MoonSoft,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            StageOutlined("Close", onBack)
        }
        Text(
            if (colorBlind) "Color-blind palette" else "Standard palette",
            color = Palette.CueInk,
            style = MaterialTheme.typography.titleMedium,
        )
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val d = step.display
            CrossfadingCircle(if (between) CircleScene.Between("Nice. Next cue soon.") else CircleScene.Cue(d.faces, d.reps), colorBlind, minOf(maxWidth, maxHeight, 320.dp), CueFade.forPace(paceSec))
        }
        Text(
            step.caption,
            color = Palette.CueInk,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageOutlined("Back", { if (index > 0) index-- }, Modifier.weight(1f))
            StageOutlined("Next", { if (index < steps.lastIndex) index++ }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageOutlined(if (colorBlind) "Use standard" else "Use color-blind", { colorBlind = !colorBlind }, Modifier.weight(1f))
            StageOutlined(
                if (playing) "Pause" else "Play all",
                {
                    if (!playing && index == steps.lastIndex) index = 0
                    playing = !playing
                },
                Modifier.weight(1f),
            )
        }
        Text(
            "Play all shows each step for ${STEP_MS / 1000} seconds with a pause between, in both palettes. Start a screen recording first.",
            color = Palette.MoonSoft,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private const val STEP_MS = 2_000L

@Composable
private fun StageOutlined(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(2.dp, Palette.MoonSoft),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.CueInk),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}
