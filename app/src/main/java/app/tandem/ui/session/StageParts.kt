package app.tandem.ui.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.tandem.core.session.SessionGoal
import app.tandem.ui.theme.LocalHighlight
import app.tandem.ui.theme.Palette

/** Where you are, and on the cue screen Skip this one, well away from Stop. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TopLine(where: String, onSkip: (() -> Unit)? = null, skipEnabled: Boolean = true, trailing: String? = null) {
    // With very large text the two no longer fit side by side, so Skip drops to its own line.
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
    ) {
        // "Round 1 of 5" and "Cue 2 of 8" each stay whole. Too wide for one line, they go on two.
        FlowRow(
            Modifier.align(Alignment.CenterVertically).semantics(mergeDescendants = true) {
                traversalIndex = 1f
                contentDescription = where.replace(" \u00b7 ", ", ")
            },
        ) {
            val parts = where.split(" \u00b7 ")
            parts.forEachIndexed { i, part ->
                Text(
                    if (i < parts.lastIndex) "$part \u00b7 " else part,
                    color = Palette.CueInk,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        trailing?.let {
            Text(it, color = Palette.MoonSoft, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.align(Alignment.CenterVertically))
        }
        onSkip?.let { StageLink("Skip this one", it, Modifier.semantics { traversalIndex = 1f }, enabled = skipEnabled) }
    }
}

/** A plain underlined text button on the stage. */
@Composable
internal fun StageLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp)) {
        Text(text, color = Palette.CueInk, style = MaterialTheme.typography.labelLarge, textDecoration = TextDecoration.Underline)
    }
}

/** Always at the bottom, the same on every session screen: easy to find, calm, never red. */
@Composable
internal fun StopButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(2.dp, Palette.CueInk),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Palette.StageButton, contentColor = Palette.CueInk),
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics { traversalIndex = -1f },
    ) {
        Box(Modifier.size(14.dp).background(Palette.CueInk, RoundedCornerShape(3.dp)))
        Text("Stop", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 12.dp))
    }
}

/** The main button on the stage, in the highlight color: gold, or the person's own. */
@Composable
internal fun StageButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
        shape = MaterialTheme.shapes.large,
        border = if (enabled) null else BorderStroke(1.dp, Palette.StageLine),
        colors = ButtonDefaults.buttonColors(
            containerColor = LocalHighlight.current.color,
            contentColor = Palette.Night,
            disabledContainerColor = Palette.StageButton,
            disabledContentColor = Palette.MoonSoft,
        ),
    ) { Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
}

/** The picked time or cues are reached: a still note, never a sound burst or a flash. */
@Composable
internal fun GoalNote(ui: SessionUi, onKeepGoing: () -> Unit, onEnd: () -> Unit) {
    val goal = ui.plan.goal ?: return
    if (!ui.goalReached) return
    Surface(
        color = Palette.StageCard,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Palette.StageLine),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (goal is SessionGoal.Cues) Icons.Outlined.Check else Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = Palette.CueInk,
                )
                Text(goal.note, color = Palette.CueInk, style = MaterialTheme.typography.bodyLarge)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteButton("Keep going", onKeepGoing, Modifier.weight(1f))
                NoteButton("End here", onEnd, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun NoteButton(text: String, onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(2.dp, Palette.MoonSoft),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.CueInk),
        modifier = modifier.heightIn(min = 48.dp),
    ) { Text(text) }
}

/** Landscape: the cue, clock or heading on the left; everything else on the right, Stop at the bottom. */
@Composable
internal fun TwoPanes(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(
            Modifier.weight(1f).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = left,
        )
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp), content = right)
    }
}

/** Dim screens on show. One can open before the last has closed, so only the final one puts things back. */
private object Stages {
    var open = 0
    var wasLight = false
}

/** The dim stage's window: the screen stays awake, and the phone's own icons stay light on it in every theme. */
@Composable
internal fun StageWindow() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        val window = (view.context as? android.app.Activity)?.window
        val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        fun show(light: Boolean) {
            bars?.isAppearanceLightStatusBars = light
            bars?.isAppearanceLightNavigationBars = light
        }
        if (Stages.open++ == 0) Stages.wasLight = bars?.isAppearanceLightStatusBars ?: false
        view.keepScreenOn = true
        show(light = false)
        onDispose {
            if (--Stages.open == 0) {
                view.keepScreenOn = false
                show(Stages.wasLight)
            }
        }
    }
}