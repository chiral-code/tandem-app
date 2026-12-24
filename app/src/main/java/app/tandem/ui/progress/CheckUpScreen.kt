package app.tandem.ui.progress

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.tandem.audio.Speaker
import app.tandem.core.game.CountKind
import app.tandem.core.game.CueLook
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Recall
import app.tandem.core.game.RecallChoice
import app.tandem.core.moves.Move
import app.tandem.core.moves.ShownMove
import app.tandem.core.progress.CheckPart
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.progress.TwoThings
import app.tandem.core.progress.CheckUpRun
import app.tandem.core.session.CueFade
import app.tandem.core.session.DayAdjuster
import app.tandem.data.CueVoice
import app.tandem.data.Settings
import app.tandem.ui.components.loadTrimmedArt
import app.tandem.ui.session.CircleScene
import app.tandem.ui.session.CrossfadingCircle
import app.tandem.ui.session.RecallContent
import app.tandem.ui.session.RecallUi
import app.tandem.ui.session.StageButton
import app.tandem.ui.session.StageLink
import app.tandem.ui.session.StageWindow
import app.tandem.ui.session.TopLine
import app.tandem.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class CheckUpUi(
    val part: CheckPart,
    val step: CheckUpRun.Step,
    val move: ShownMove,
    val art: ImageBitmap? = null,
    val item: RecallChoice? = null,
    val recall: RecallUi? = null,
    val rested: Int = 0,
    val minRest: Int = 60,
    val result: CheckUpResult? = null,
)

/** Runs a check-up: three one-minute parts, with rest in between for as long as someone likes. */
class CheckUpViewModel(app: Application) : AndroidViewModel(app) {
    private var run = CheckUpRun()
    private var move = ShownMove("", false, "", null)
    private var moveId = ""
    private var art: ImageBitmap? = null
    private var minRest = 60
    private var rested = 0
    private var clock: Job? = null
    private var away = false
    private var picked: List<Int> = emptyList()
    private var shown = false
    private var showedMe = false
    private var speaker: Speaker? = null
    private var spoken = -1
    private var result: CheckUpResult? = null
    private val choices = Recall.choices(Game.COUNT_RECALL, GameOptions(countKind = CountKind.NUMBERS), emptyList(), CueLook.COLOR_AND_SHAPE)

    private val _ui = MutableStateFlow<CheckUpUi?>(null)
    val ui: StateFlow<CheckUpUi?> = _ui.asStateFlow()

    fun open(settings: Settings, moves: Map<String, Move>, programRest: Int?) {
        if (_ui.value != null) return // rotation keeps the check-up going
        moveId = settings.slotMoves.first()
        move = moves[moveId]?.let { ShownMove.of(it, settings.position) } ?: ShownMove("Your move", false, "Any small move you like.", null)
        minRest = maxOf(60, programRest ?: 0)
        if (settings.cueVoice != CueVoice.SCREEN) speaker = Speaker(getApplication())
        publish()
        move.art?.let { path ->
            viewModelScope.launch(Dispatchers.IO) { art = loadTrimmedArt(getApplication(), path, 900); publish() }
        }
    }

    fun start() {
        if (run.step == CheckUpRun.Step.REST && rested < minRest) return
        run.start()
        spoken = -1
        publish()
        tick()
    }

    fun tap() = run.tap()

    fun away(on: Boolean) {
        away = on
        if (on) speaker?.stop()
    }

    /** One clock for everything. It stands still while the app is out of sight. */
    private fun tick() {
        clock?.cancel()
        rested = 0
        clock = viewModelScope.launch {
            while (run.step == CheckUpRun.Step.GOING || run.step == CheckUpRun.Step.REST) {
                delay(secondMs)
                if (away) continue
                if (run.step == CheckUpRun.Step.REST) rested++ else run.secondPassed()
                if (run.step == CheckUpRun.Step.RECALL) { picked = emptyList(); shown = false; showedMe = false }
                publish()
            }
        }
    }

    fun pick(id: Int) {
        if (shown || picked.size >= run.expected.size) return
        picked = picked + id
        if (picked.size == run.expected.size) shown = true
        publish()
    }

    fun undo() { picked = picked.dropLast(1); publish() }

    fun show() { showedMe = true; shown = true; publish() }

    fun goOn() {
        if (run.step != CheckUpRun.Step.RECALL || !shown) return
        // Whatever was picked before "Show me" counts as it is; nothing is made of it.
        run.recalled(Recall.share(run.expected, picked))
        result = run.result(LocalDate.now().toString(), moveId, System.currentTimeMillis())
        spoken = -1
        publish()
        tick()
    }

    private fun publish() {
        val item = run.item?.let { id -> choices.firstOrNull { it.id == id } }
        if (item != null && spoken != run.itemCount) {
            spoken = run.itemCount
            speaker?.say(item.words)
        }
        _ui.value = CheckUpUi(
            run.part, run.step, move, art, item,
            recall = if (run.step != CheckUpRun.Step.RECALL) null else RecallUi(
                Recall.question(Game.COUNT_RECALL, run.expected.size), choices, picked, run.expected.size, run.expected.takeIf { shown },
            ),
            rested = rested, minRest = minRest, result = result,
        )
    }

    override fun onCleared() { speaker?.shutdown() }

    companion object {
        /** Tests make the minutes pass quicker. */
        internal var secondMs = 1000L
    }
}

const val CHECK_CIRCLE = "check_circle"

/** The check-up, on the same dim, still stage as a session. */
@Composable
fun CheckUpScreen(vm: CheckUpViewModel, colorBlind: Boolean, onSave: (CheckUpResult) -> Unit, onLeave: () -> Unit) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val ui = state ?: return
    StageWindow()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) vm.away(true)
            if (e == Lifecycle.Event.ON_RESUME) vm.away(false)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(ui.result) { ui.result?.let(onSave) }
    BackHandler(onBack = onLeave)
    val config = LocalConfiguration.current
    val landscape = config.screenWidthDp > config.screenHeightDp
    val where = "Part ${ui.part.ordinal + 1} of ${CheckPart.entries.size}"
    val stop: @Composable () -> Unit = { StageLink(if (ui.step == CheckUpRun.Step.DONE) "Close" else "Stop here", onLeave) }

    Box(
        Modifier.fillMaxSize().background(Palette.CueStage).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        val card = ui.recall
        if (card != null) {
            RecallContent(card, where, colorBlind, landscape, stop, onPick = vm::pick, onUndo = vm::undo, onShow = vm::show, onContinue = vm::goOn)
            return@Box
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TopLine(if (ui.step == CheckUpRun.Step.DONE) "All three parts done" else where)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
            ) {
                when (ui.step) {
                    CheckUpRun.Step.READY -> Before(ui.part, ui.move)
                    CheckUpRun.Step.REST -> {
                        Words("Rest. Go on when you are ready.", big = true)
                        Words("Next: " + CheckPart.entries[ui.part.ordinal + 1].title)
                        Before(CheckPart.entries[ui.part.ordinal + 1], ui.move, title = false)
                    }
                    CheckUpRun.Step.DONE -> {
                        Words(ui.result?.let { TwoThings.sentence(it, "You") } ?: "That's all three parts", big = true)
                        ui.result?.let { r ->
                            Words("Moves in a minute: ${r.movesAlone} one at a time, ${r.movesTogether} both at once.")
                            Words("Numbers remembered: ${share(r.recallAlone)} one at a time, ${share(r.recallTogether)} both at once.")
                        }
                        Words("Most people slow down when they do two things at once. This is only for seeing your own change over time.")
                    }
                    else -> Going(ui, colorBlind, landscape, vm::tap)
                }
            }
            when (ui.step) {
                CheckUpRun.Step.READY -> StageButton("Start", vm::start)
                CheckUpRun.Step.REST -> {
                    val left = (ui.minRest - ui.rested).coerceAtLeast(0)
                    StageButton(if (left == 0) "I'm ready" else "Ready in ${DayAdjuster.formatClock(left)}", vm::start, enabled = left == 0)
                }
                CheckUpRun.Step.DONE -> StageButton("Done", onLeave)
                else -> Unit
            }
            if (ui.step != CheckUpRun.Step.DONE) stop()
        }
    }
}

private fun share(s: Double) = "${Math.round(s * 12)} of 12"

@Composable
private fun Words(text: String, big: Boolean = false) = Text(
    text,
    color = if (big) Palette.CueInk else Palette.MoonSoft,
    style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge,
    textAlign = TextAlign.Center,
    modifier = if (big) Modifier.fillMaxWidth().semantics { heading(); liveRegion = LiveRegionMode.Polite } else Modifier.fillMaxWidth(),
)

@Composable
private fun Before(part: CheckPart, move: ShownMove, title: Boolean = true) {
    if (title) Words(part.title, big = true)
    Words(part.detail)
    if (part != CheckPart.REMEMBER) Words("Your move: ${move.name}${if (move.seated) ", seated" else ""}. ${move.how}")
    Words("It lasts one minute. There's no hurry.")
}

@Composable
private fun Going(ui: CheckUpUi, colorBlind: Boolean, landscape: Boolean, onTap: () -> Unit) {
    val moving = ui.part != CheckPart.REMEMBER
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val screen = LocalConfiguration.current.screenHeightDp.dp
        val size = minOf(maxWidth, screen * if (landscape) 0.5f else 0.45f, 340.dp)
        val scene = ui.item?.let { CircleScene.Cue(listOf(it.face)) } ?: CircleScene.Move(Palette.StageLine, ui.art, ui.move.how)
        val says = listOfNotNull(ui.item?.words, if (moving) "Tap each time you finish one ${ui.move.name}" else null).joinToString(". ")
        Box(
            Modifier
                .testTag(CHECK_CIRCLE)
                .clip(CircleShape)
                .then(
                    if (moving) Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                        role = Role.Button, onClickLabel = "count one", onClick = onTap,
                    ) else Modifier,
                )
                .semantics { contentDescription = says; liveRegion = LiveRegionMode.Polite },
        ) { CrossfadingCircle(scene, colorBlind, size, CueFade.DEFAULT_MS) }
    }
    Words(
        when (ui.part) {
            CheckPart.MOVE -> "Tap the circle each time you finish one"
            CheckPart.REMEMBER -> "Just remember them, in order"
            CheckPart.BOTH -> "Keep moving and tapping, and remember the numbers"
        },
    )
}
