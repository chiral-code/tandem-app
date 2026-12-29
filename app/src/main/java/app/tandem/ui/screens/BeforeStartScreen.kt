package app.tandem.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandem.core.checkin.AfterAsk
import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.DayShape
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.checkin.ProtectEnergy
import app.tandem.core.log.LogData
import app.tandem.core.session.SessionGoal
import app.tandem.core.session.Suggestion
import app.tandem.data.Settings
import app.tandem.ui.components.DayGlyph
import app.tandem.ui.components.FitText
import app.tandem.ui.components.Note
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.session.acceptText
import app.tandem.ui.session.suggestionText
import app.tandem.ui.theme.LocalHighlight
import app.tandem.ui.theme.Palette
import kotlinx.coroutines.delay
import java.time.LocalDate

/** Long enough to see the tick, short enough not to wait for. */
private const val TICK_MS = 450L

private enum class Step { AFTER, REPLY, ENERGY, FOG, AMOUNT }

/**
 * After Start on Home, one question to a screen: the day-after question when it is due, then
 * energy, brain fog and how much today. An answer ticks and moves on by itself. Each question
 * can be skipped, and "Skip all" goes straight to the games.
 */
@Composable
fun BeforeStartScreen(
    log: LogData,
    goal: SessionGoal?,
    onArriving: (Energy?, Fog?, List<Feeling>) -> Unit,
    onGoal: (SessionGoal?) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    nextDayDue: AfterAsk? = null,
    onNextDay: (AfterAsk, Afterward?) -> Suggestion = { _, _ -> Suggestion.None },
    onAcceptSuggestion: (Suggestion) -> Unit = {},
    /** "Protect my energy": the minutes for a session, or null when it is off. */
    protectMinutes: Int? = null,
    onSettings: ((Settings) -> Settings) -> Unit = {},
) {
    // Today's check-in, so answers given earlier today show as picked.
    val today = LocalDate.now().toString()
    val saved = log.checkIns.filter { it.date == today }.maxByOrNull { it.savedAtMillis }
    var energy by rememberSaveable(today) { mutableStateOf(saved?.energy) }
    var fog by rememberSaveable(today) { mutableStateOf(saved?.fog) }
    var feelings by remember(today, saved?.savedAtMillis) { mutableStateOf(saved?.feelings.orEmpty()) }
    // Skipping a question answered earlier today must not lose that answer.
    val hadEnergy = rememberSaveable(today) { saved?.energy != null }
    val hadFog = rememberSaveable(today) { saved?.fog != null }

    var step by rememberSaveable { mutableStateOf(if (nextDayDue != null) Step.AFTER else Step.ENERGY) }
    // Kept here, because answering it makes it no longer due.
    var ask by remember { mutableStateOf(nextDayDue) }
    LaunchedEffect(nextDayDue) {
        // The log can finish loading a moment after this opens.
        if (nextDayDue != null && ask == null) { ask = nextDayDue; if (step == Step.ENERGY) step = Step.AFTER }
    }
    var offer by remember { mutableStateOf<Suggestion>(Suggestion.None) }
    var worse by rememberSaveable { mutableStateOf(false) }
    // Kept here, so stepping back a question doesn't lose the number.
    var countingCues by rememberSaveable { mutableStateOf(goal !is SessionGoal.Minutes) }
    var minutes by rememberSaveable { mutableIntStateOf((goal as? SessionGoal.Minutes)?.count ?: SessionGoal.MINUTES_START) }
    var cues by rememberSaveable { mutableIntStateOf((goal as? SessionGoal.Cues)?.count ?: SessionGoal.CUES_START) }
    var pickingWords by rememberSaveable { mutableStateOf(false) }

    fun back() {
        when (step) {
            Step.AMOUNT -> step = Step.FOG
            Step.FOG -> step = Step.ENERGY
            else -> onBack()
        }
    }
    fun skipAll() {
        if (step == Step.AFTER) ask?.let { onNextDay(it, null) }
        onContinue()
    }
    BackHandler { back() }

    // A new question starts at its top, with nothing half-tapped left over.
    key(step) {
        when (step) {
            Step.AFTER -> QuestionPage(
                number = null, title = ask?.question.orEmpty(), onBack = ::back, onSkipAll = ::skipAll,
                bottom = { QuietButton("Skip this one") { ask?.let { onNextDay(it, null) }; step = Step.ENERGY } },
            ) { cardHeight ->
                Answers(Afterward.entries, null, { it.word }, cardHeight, { DayGlyph(it.shape, Color.Transparent, ink(), size = 44.dp, strokeWidth = 3.dp) }) { a ->
                    offer = ask?.let { onNextDay(it, a) } ?: Suggestion.None
                    worse = a == Afterward.WORSE
                    step = if (worse || offer != Suggestion.None) Step.REPLY else Step.ENERGY
                }
            }

            Step.REPLY -> ReplyPage(
                offer = offer,
                easing = protectMinutes?.takeIf { worse },
                onAccept = { onAcceptSuggestion(offer); step = Step.ENERGY },
                onShorter = {
                    onSettings { it.copy(protectMinutes = (it.protectMinutes - 1).coerceIn(ProtectEnergy.MINUTES)) }
                    step = Step.ENERGY
                },
                onRest = onBack,
                onNext = { step = Step.ENERGY },
                onBack = ::back,
                onSkipAll = ::skipAll,
            )

            Step.ENERGY -> QuestionPage(
                number = 1, title = "How is your energy?", onBack = ::back, onSkipAll = ::skipAll,
                bottom = {
                    QuietButton(if (hadEnergy) "Keep this answer" else "Skip this one") {
                        if (!hadEnergy && energy != null) { energy = null; onArriving(null, fog, feelings) }
                        step = Step.FOG
                    }
                },
            ) { cardHeight ->
                Answers(Energy.entries.reversed(), energy, { it.word }, cardHeight, { DayGlyph(it.shape, energyFill(it), ink(), size = 44.dp, strokeWidth = 3.dp) }) { e ->
                    if (e != energy) { energy = e; onArriving(e, fog, feelings) }
                    step = Step.FOG
                }
            }

            Step.FOG -> QuestionPage(
                number = 2, title = "Any brain fog?", onBack = ::back, onSkipAll = ::skipAll,
                bottom = {
                    QuietButton(if (hadFog) "Keep this answer" else "Skip this one") {
                        if (!hadFog && fog != null) { fog = null; onArriving(energy, null, feelings) }
                        step = Step.AMOUNT
                    }
                },
            ) { cardHeight ->
                Answers(Fog.entries.reversed(), fog, { it.word }, cardHeight, { FogGlyph(it) }) { f ->
                    if (f != fog) { fog = f; onArriving(energy, f, feelings) }
                    step = Step.AMOUNT
                }
                WordsLine(feelings) { pickingWords = true }
            }

            Step.AMOUNT -> AmountPage(
                countingCues = countingCues,
                onCountCues = { countingCues = it },
                minutes = minutes,
                onMinutes = { minutes = it },
                cues = cues,
                onCues = { cues = it },
                protectMinutes = protectMinutes,
                easingNote = if (protectMinutes != null) ProtectEnergy.easingNote(log.afterDays, LocalDate.now()) else null,
                onSettings = onSettings,
                onPick = { onGoal(it); onContinue() },
                onContinue = onContinue,
                onBack = ::back,
                onSkipAll = ::skipAll,
            )
        }
    }

    if (pickingWords) {
        WordsSheet(feelings) { words ->
            pickingWords = false
            if (words != feelings) { feelings = words; onArriving(energy, fog, words) }
        }
    }
}

@Composable
private fun ink(): Color = MaterialTheme.colorScheme.onBackground

/** Back, where you are, Skip all, one large question, and what is under it. [number] is null before the three questions. */
@Composable
private fun QuestionPage(
    number: Int?,
    title: String,
    onBack: () -> Unit,
    onSkipAll: () -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.(cardHeight: Dp) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            // Screen readers say the new question when the page changes by itself.
            .semantics { paneTitle = title },
    ) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val room = maxHeight
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = room)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth().offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = scheme.onBackground) }
                    Text(
                        if (number == null) "Before we begin" else "$number of 3",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    TextButton(
                        onClick = onSkipAll,
                        modifier = Modifier.heightIn(min = 48.dp).offset(x = 12.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = scheme.onBackground),
                    ) { Text("Skip all", style = MaterialTheme.typography.titleSmall) }
                }
                // The words above say the same, so this is only for the eye.
                if (number != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { i ->
                            Box(
                                Modifier.weight(1f).height(5.dp)
                                    .background(if (i < number) LocalHighlight.current.color else scheme.outline, RoundedCornerShape(3.dp)),
                            )
                        }
                    }
                }
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = scheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp, bottom = 6.dp).semantics { heading() },
                )
                // Three answers fill a tall phone and still fit a short one; with large text the page scrolls.
                content(((room - 276.dp) / 3).coerceIn(84.dp, 146.dp))
            }
        }
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = bottom,
        )
    }
}

/** Large answer cards. A tap shows its tick, and a moment later [onAnswer] moves on. Only the first tap counts. */
@Composable
private fun <T> Answers(
    choices: List<T>,
    picked: T?,
    word: (T) -> String,
    minHeight: Dp,
    glyph: @Composable (T) -> Unit,
    onAnswer: (T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var tapped by remember { mutableStateOf<T?>(null) }
    val answer by rememberUpdatedState(onAnswer)
    LaunchedEffect(tapped) {
        tapped?.let { delay(TICK_MS); answer(it) }
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        choices.forEach { c ->
            val on = c == (tapped ?: picked)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = on, role = Role.RadioButton, onClick = { if (tapped == null) tapped = c })
                    .semantics { stateDescription = if (on) "Selected" else "Not selected" },
                shape = RoundedCornerShape(24.dp),
                color = if (on) scheme.primaryContainer else scheme.surface,
                contentColor = scheme.onSurface,
                border = BorderStroke(if (on) 2.dp else 1.dp, if (on) scheme.primary else scheme.outline),
            ) {
                Row(
                    Modifier.heightIn(min = minHeight).padding(horizontal = 26.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    glyph(c)
                    Text(word(c), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (on) Icon(Icons.Outlined.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

@Composable
private fun FogGlyph(f: Fog) = DayGlyph(
    if (f == Fog.CLEAR) DayShape.CIRCLE else DayShape.DIAMOND,
    if (f == Fog.CLEAR) Color.Transparent else Palette.Lavender.copy(alpha = if (f == Fog.FOGGY) 1f else 0.45f),
    ink(),
    size = 44.dp,
    strokeWidth = 3.dp,
)

@Composable
private fun QuietButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onBackground),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

/** "Add a word about today", or the words already picked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordsLine(feelings: List<Feeling>, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = ButtonDefaults.textButtonColors(contentColor = scheme.onBackground)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        if (feelings.isEmpty()) {
            TextButton(onOpen, Modifier.heightIn(min = 48.dp), colors = colors) { Text("Add a word about today", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) }
        } else {
            Text(
                buildAnnotatedString {
                    append(if (feelings.size == 1) "Your word: " else "Your words: ")
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(feelings.joinToString(", ") { it.word }) }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onBackground,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            TextButton(onOpen, Modifier.heightIn(min = 48.dp), colors = colors) { Text("Change", style = MaterialTheme.typography.titleSmall) }
        }
    }
}

/** Closing it any way keeps what was picked. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun WordsSheet(feelings: List<Feeling>, onDone: (List<Feeling>) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var words by rememberSaveable { mutableStateOf(feelings) }
    // Fog has its own question. The word still shows for a day that was saved with it.
    val choices = Feeling.entries.filter { it != Feeling.FOGGY || it in feelings }
    ModalBottomSheet(
        onDismissRequest = { onDone(words) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surface,
        contentColor = scheme.onSurface,
        dragHandle = null,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Any words that fit?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text("Pick any number, or none.", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                choices.forEach { w ->
                    val on = w in words
                    FilterChip(
                        selected = on,
                        onClick = { words = if (on) words - w else words + w },
                        label = { Text(w.word, style = MaterialTheme.typography.titleSmall) },
                        leadingIcon = if (on) ({ Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Note("Only you see this. It stays on this phone.")
            PrimaryButton("Done", { onDone(words) })
        }
    }
}

/**
 * How much today: minutes or cues, never both, one at a time. A gentle note shows when it is reached;
 * only "Protect my energy" ends a session by itself, so there it is always minutes and always set.
 */
@Composable
private fun AmountPage(
    countingCues: Boolean,
    onCountCues: (Boolean) -> Unit,
    minutes: Int,
    onMinutes: (Int) -> Unit,
    cues: Int,
    onCues: (Int) -> Unit,
    protectMinutes: Int?,
    easingNote: String?,
    onSettings: ((Settings) -> Settings) -> Unit,
    onPick: (SessionGoal?) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    onSkipAll: () -> Unit,
) {
    val protecting = protectMinutes != null
    QuestionPage(
        number = 3, title = "How much today?", onBack = onBack, onSkipAll = onSkipAll,
        bottom = {
            PrimaryButton("Continue", {
                if (protecting) onContinue() else onPick(if (countingCues) SessionGoal.Cues(cues) else SessionGoal.Minutes(minutes))
            }, Modifier.heightIn(min = 64.dp))
            if (!protecting) QuietButton("No set amount") { onPick(null) }
        },
    ) {
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(30.dp)) {
            if (protectMinutes != null) {
                BigStepper(protectMinutes, ProtectEnergy.MINUTES, if (protectMinutes == 1) "minute" else "minutes", "One minute shorter", "One minute longer") { by ->
                    onSettings { it.copy(protectMinutes = (it.protectMinutes + by).coerceIn(ProtectEnergy.MINUTES)) }
                }
                if (easingNote != null) CenteredWords(easingNote, MaterialTheme.colorScheme.onBackground)
                CenteredWords("Protect my energy is on. The session ends by itself after this, and you can stop any time.")
            } else {
                MinutesOrCues(countingCues, onCountCues)
                // Each keeps its own number while someone looks at the other.
                key(countingCues) {
                    if (countingCues) {
                        BigStepper(cues, SessionGoal.CUE_RANGE, if (cues == 1) "cue" else "cues", "One cue fewer", "One cue more") { by ->
                            onCues((cues + by).coerceIn(SessionGoal.CUE_RANGE))
                        }
                    } else {
                        BigStepper(minutes, SessionGoal.MINUTE_RANGE, if (minutes == 1) "minute" else "minutes", "One minute less", "One minute more") { by ->
                            onMinutes((minutes + by).coerceIn(SessionGoal.MINUTE_RANGE))
                        }
                    }
                }
                CenteredWords("Stop any time. A short session is a whole session.")
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun CenteredWords(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    // Lines of about the same length, so no word is left alone.
    Text(text, style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading), color = color, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
}

@Composable
private fun MinutesOrCues(cues: Boolean, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val pill = RoundedCornerShape(24.dp)
    Surface(shape = pill, color = scheme.surface, contentColor = scheme.onSurface, border = BorderStroke(1.dp, scheme.outline)) {
        Row(Modifier.selectableGroup()) {
            listOf("Minutes" to false, "Cues" to true).forEach { (word, value) ->
                val on = cues == value
                Box(
                    Modifier
                        .background(if (on) scheme.primaryContainer else Color.Transparent, pill)
                        .selectable(selected = on, role = Role.RadioButton, onClick = { onChange(value) })
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(word, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal))
                }
            }
        }
    }
}

/** One large number between minus and plus. A tap is one step; holding keeps going at an even, unhurried pace. */
@Composable
private fun BigStepper(count: Int, range: IntRange, unit: String, less: String, more: String, onStep: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        StepButton(less, count > range.first, { onStep(-1) }) { Icon(Icons.Outlined.Remove, contentDescription = less, modifier = Modifier.size(34.dp)) }
        Column(
            Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Already as large as fits, so it stays this size whatever the text size.
            val (size, line) = with(LocalDensity.current) { 104.dp.toSp() to 116.dp.toSp() }
            FitText("$count", style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = line, color = scheme.onBackground))
            Text(unit, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        }
        StepButton(more, count < range.last, { onStep(1) }) { Icon(Icons.Outlined.Add, contentDescription = more, modifier = Modifier.size(34.dp)) }
    }
}

@Composable
private fun StepButton(name: String, enabled: Boolean, onStep: () -> Unit, icon: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val touches = remember { MutableInteractionSource() }
    val held by touches.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    val canStep by rememberUpdatedState(enabled)
    // Lifting the finger after a hold is also a click, and that one must not count again.
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(held) {
        if (!held) return@LaunchedEffect
        repeated = false
        delay(600)
        while (canStep) { repeated = true; step(); delay(250) }
        // At the end of the range the button is off, so no click follows.
        repeated = false
    }
    OutlinedIconButton(
        onClick = { if (repeated) repeated = false else step() },
        enabled = enabled,
        modifier = Modifier.size(76.dp),
        shape = CircleShape,
        border = BorderStroke(1.5.dp, if (enabled) scheme.onSurfaceVariant else scheme.outline),
        colors = IconButtonDefaults.outlinedIconButtonColors(containerColor = scheme.surface, contentColor = scheme.onSurface),
        interactionSource = touches,
        content = icon,
    )
}

/**
 * After a harder day: thanks, and something gentler that only happens on a yes.
 * While energy is protected it is about doing less, or nothing at all, today.
 */
@Composable
private fun ReplyPage(
    offer: Suggestion,
    /** The minutes a session lasts, after a worse day while protecting energy. Null otherwise. */
    easing: Int?,
    onAccept: () -> Unit,
    onShorter: () -> Unit,
    onRest: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkipAll: () -> Unit,
) {
    val offering = easing == null && offer != Suggestion.None
    QuestionPage(
        number = null,
        title = if (easing != null) "Thanks for telling me. Let's do less for now." else "Thanks for telling me.",
        onBack = onBack,
        onSkipAll = onSkipAll,
        bottom = {
            when {
                easing != null -> {
                    PrimaryButton("Rest today", onRest)
                    if (easing > ProtectEnergy.MINUTES.first) SecondaryButton("Make sessions 1 minute shorter", onShorter)
                    QuietButton("Carry on as it is", onNext)
                }
                offering -> {
                    PrimaryButton(acceptText(offer), onAccept)
                    SecondaryButton("Keep it as it is", onNext)
                }
                else -> PrimaryButton("Continue", onNext)
            }
        },
    ) {
        val color = MaterialTheme.colorScheme.onBackground
        when {
            easing != null -> Text("A rest day counts, and so does a shorter session.", style = MaterialTheme.typography.bodyLarge, color = color)
            offering -> {
                Text(suggestionText(offer), style = MaterialTheme.typography.bodyLarge, color = color)
                Note("Nothing changes unless you say yes.")
            }
            else -> Text("Rest counts too, and you can pick a slower pace any time.", style = MaterialTheme.typography.bodyLarge, color = color)
        }
    }
}
