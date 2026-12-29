package app.tandem.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.tandem.core.heart.HeartState
import app.tandem.core.session.DayAdjuster
import app.tandem.core.session.Phase
import app.tandem.ui.theme.Palette

@Composable
fun SessionScreen(vm: SessionViewModel, onFinished: () -> Unit) {
    val ui = vm.ui.collectAsStateValue() ?: return
    val art = vm.art.collectAsStateValue()
    val view = LocalView.current
    // The brightness cap holds on this screen only, and is lifted when it closes.
    DisposableEffect(ui.brightnessCap) {
        val window = (view.context as? android.app.Activity)?.window
        val phone = runCatching {
            android.provider.Settings.System.getInt(view.context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f
        }.getOrNull()
        window?.let { w ->
            w.attributes = w.attributes.apply { screenBrightness = app.tandem.core.session.BrightnessCap.windowValue(ui.brightnessCap, phone) }
        }
        onDispose {
            window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = -1f } }
        }
    }
    StageWindow()
    LaunchedEffect(ui.state.phase) {
        if (ui.state.phase == Phase.DONE) onFinished()
    }
    var askStop by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Wider than tall: the two-pane layout. Decided by the window, so it follows rotation and split screen.
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val landscape = config.screenWidthDp > config.screenHeightDp
    androidx.activity.compose.BackHandler { askStop = true }
    // A beat never runs on behind a question, or while the app is out of sight.
    LaunchedEffect(askStop) { vm.hold(askStop) }
    // Heard straight from Android: once the app is out of sight the screen no longer updates itself,
    // so anything worked out while drawing it would come too late.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) vm.away(true)
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.away(false)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val stop: @Composable () -> Unit = { StopButton { askStop = true } }
    val note: @Composable () -> Unit = { GoalNote(ui, onKeepGoing = vm::keepGoing, onEnd = { vm.stop(false) }) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Palette.CueStage)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            // Screen readers go Stop first, then the cue, then the rest.
            .semantics { isTraversalGroup = true },
    ) {
        when (ui.state.phase) {
            Phase.INTRO -> PairsContent(ui, art, landscape, note, stop, onStart = vm::begin)
            Phase.REST -> RestContent(ui, landscape, note, stop, onReady = vm::ready)
            Phase.RECALL -> ui.recall?.let { card ->
                RecallContent(
                    card, ui.plan.cueWords(ui.state.round, ui.state.cueIndex), ui.colorBlind, landscape, stop,
                    onPick = vm::pickRecall, onUndo = vm::undoRecall, onShow = vm::showRecall, onContinue = vm::finishRecall,
                )
            }
            else -> CueContent(
                ui, art, landscape, note, stop,
                onDone = vm::confirmRep, onSkip = vm::skipCue, onShow = vm::reveal, onHide = vm::hideMove, onRepeat = vm::repeatCue,
            )
        }
    }

    if (askStop) {
        AlertDialog(
            onDismissRequest = { askStop = false },
            title = { Text("Stop here?") },
            text = { Text("Stopping is always fine. What you did still counts.") },
            // Three plain choices, stacked, so none can overlap at any text size.
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { askStop = false; vm.stop(false) }, modifier = Modifier.fillMaxWidth()) {
                        Text("End session")
                    }
                    TextButton(onClick = { askStop = false; vm.stop(true) }, modifier = Modifier.fillMaxWidth()) {
                        Text("I feel worse, end now")
                    }
                    TextButton(onClick = { askStop = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Keep going")
                    }
                }
            },
        )
    }
}

@Composable
private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateValue(): T {
    val v by collectAsStateWithLifecycle()
    return v
}

@Composable
private fun RestContent(
    ui: SessionUi,
    landscape: Boolean,
    note: @Composable () -> Unit,
    stop: @Composable () -> Unit,
    onReady: () -> Unit,
) {
    val left = (ui.plan.minRestSec - ui.restSeconds).coerceAtLeast(0)
    val where = ui.plan.cueWords(ui.state.round, ui.state.cueIndex)
    val words: @Composable () -> Unit = {
        Text(
            "Rest. Start when you are ready.",
            color = Palette.CueInk,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    // Plain words and a plain number. No heart, no pulse, no color that changes.
    val heart: @Composable () -> Unit = {
        if (ui.heart != HeartState.OFF) {
            val ceiling = ui.plan.heartCeiling
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (ui.heart == HeartState.NO_READING) "No reading right now" else "Heart rate ${ui.beats}",
                    color = Palette.CueInk, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                )
                Text(
                    when (ui.heart) {
                        HeartState.NO_READING -> "The minimum rest works as usual."
                        HeartState.ABOVE -> if (ui.canGoOn) "Still above $ceiling. Resting longer is always fine." else "Resting down to $ceiling."
                        HeartState.SETTLING -> "Under $ceiling. Settling."
                        else -> "You're under $ceiling. Start when you're ready."
                    },
                    color = Palette.MoonSoft, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                    // Only this line is read out when it changes, never the number.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
    val clock: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Rest so far", color = Palette.MoonSoft, style = MaterialTheme.typography.bodyLarge)
            Text(DayAdjuster.formatClock(ui.restSeconds), color = Palette.CueInk, style = MaterialTheme.typography.displayLarge)
        }
        Text(
            "Minimum rest ${DayAdjuster.formatClock(ui.plan.minRestSec)}. The next cue waits for you.",
            color = Palette.MoonSoft,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
    val ready: @Composable () -> Unit = {
        StageButton(if (ui.canGoOn) "I'm ready" else "Ready in ${DayAdjuster.formatClock(left)}", onReady, enabled = ui.canGoOn)
    }
    if (!landscape) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopLine(where)
            note()
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            ) {
                words()
                heart()
                clock()
                if (ui.pairHints) PairsReminder(ui)
            }
            ready()
            stop()
        }
    } else {
        TwoPanes(
            left = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    heart()
                    clock()
                    if (ui.pairHints) PairsReminder(ui)
                }
            },
            right = {
                TopLine(where)
                note()
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                ) { words() }
                ready()
                stop()
            },
        )
    }
}
