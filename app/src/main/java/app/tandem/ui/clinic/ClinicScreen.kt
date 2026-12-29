package app.tandem.ui.clinic

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tandem.BuildConfig
import app.tandem.core.game.Game
import app.tandem.core.game.GameGroup
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Reps
import app.tandem.core.moves.Move
import app.tandem.core.program.Pin
import app.tandem.core.program.ProgramLimits
import app.tandem.data.Clinic
import app.tandem.data.ClinicState
import app.tandem.data.StorageProvider
import app.tandem.ui.components.CheckCard
import app.tandem.ui.components.ChoiceCard
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PlainSwitchRow
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SectionTitle
import app.tandem.ui.components.SoftCard

/**
 * The clinician area: profiles, programs and program codes, behind a PIN. It locks as soon as it
 * leaves the screen, and after a few minutes without a touch.
 */
@Composable
fun ClinicScreen(vm: ClinicViewModel, moves: List<Move>, onSwitch: (Long) -> Unit, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) { vm.open() }
    DisposableEffect(lifecycle) {
        val activity = context as? android.app.Activity
        // Profiles never show in the phone's list of recent apps, or in a screenshot.
        if (!BuildConfig.DEBUG) activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activity?.isChangingConfigurations != true) vm.lock()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (!BuildConfig.DEBUG) activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    val leave = { vm.lock(); onBack() }
    val back = { if (!ui.unlocked || !vm.back()) leave() }
    BackHandler(onBack = back)

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // Sees every touch without taking it from the buttons underneath.
            awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); vm.touched() }
        },
    ) {
        when {
            !ui.unlocked && !s.hasPin -> MakePin(ui, first = true, vm::makePin, back)
            !ui.unlocked -> EnterPin(ui, vm::enter, back)
            else -> when (val p = ui.page) {
                ClinicPage.Profiles -> ProfilesPage(ui, s, vm, back)
                ClinicPage.NewPin -> MakePin(ui, first = false, vm::makePin, back)
                is ClinicPage.OneProfile -> ProfilePage(ui, s, p.id, moves, vm, onSwitch, back)
                is ClinicPage.Edit -> EditProgram(ui, p.id, moves, vm, back)
                is ClinicPage.Code -> Page(title = "Program code", onBack = back) {
                    ui.program?.let { program ->
                        SoftCard { LimitList(program.limits, moves) }
                        CodeView(program.limits)
                    }
                }
            }
        }
    }
}

@Composable
private fun PinField(value: String, label: String, enabled: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it in '0'..'9' }.take(Pin.LENGTH.last)) },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Said(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun MakePin(ui: ClinicUi, first: Boolean, onMake: (String, String) -> Unit, onBack: () -> Unit) {
    // Plain remember: a PIN is never written to the phone's saved state.
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    Page(
        title = if (first) "For clinicians" else "Change the PIN",
        subtitle = if (first) "Set limits for a session, and keep people on a shared device apart. If you use Tandem on your own, you don't need this." else null,
        onBack = onBack,
        bottom = { PrimaryButton(if (ui.busy) "One moment" else "Set this PIN", { onMake(pin, again) }, enabled = !ui.busy) },
    ) {
        PinField(pin, "New PIN, 4 to 8 numbers") { pin = it }
        PinField(again, "The same PIN again") { again = it }
        ui.message?.let { Said(it) }
        Note("Write it down somewhere safe. A forgotten PIN can't be reset, because a reset would open other people's records. The only way past it is to remove Tandem from the phone, which deletes everything in it.")
    }
}

@Composable
private fun EnterPin(ui: ClinicUi, onEnter: (String) -> Unit, onBack: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    val waiting = ui.wait > 0
    Page(
        title = "For clinicians",
        subtitle = "This part needs the clinician PIN.",
        onBack = onBack,
        bottom = { PrimaryButton(if (ui.busy) "One moment" else "Open", { onEnter(pin); pin = "" }, enabled = !ui.busy && !waiting && Pin.isValid(pin)) },
    ) {
        PinField(pin, "PIN", enabled = !waiting) { pin = it }
        if (waiting) {
            // Only the first line is read out; a countdown read every second would be too much.
            Said("Too many tries. You can try again soon.")
            Note(if (ui.wait >= 60) "Ready in ${ui.wait / 60}:${"%02d".format(ui.wait % 60)}" else "Ready in ${ui.wait} seconds")
        } else {
            ui.message?.let { Said(it) }
        }
    }
}

@Composable
private fun ProfilesPage(ui: ClinicUi, s: ClinicState, vm: ClinicViewModel, onBack: () -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    Page(title = "Profiles", subtitle = "One for each person who uses this device. Nobody sees anyone else's.", onBack = onBack) {
        s.profiles.forEach { p ->
            ChoiceCard(
                title = p.code,
                selected = p.id == s.inUse,
                onClick = { vm.go(ClinicPage.OneProfile(p.id)) },
                detail = if (p.id == s.inUse) "In use now" else null,
            )
        }
        if (adding) {
            SoftCard {
                CodeField(code) { code = it }
                ui.message?.let { Said(it) }
                PrimaryButton("Add this profile", { vm.addProfile(code); code = "" }, enabled = Clinic.cleanCode(code).isNotEmpty())
                SecondaryButton("Not now", { adding = false })
            }
        } else {
            SecondaryButton("Add a profile", { adding = true })
        }
        SecondaryButton("Change the PIN", { vm.go(ClinicPage.NewPin) })
        Note("This area locks when you leave it, and after 3 minutes without a touch.")
    }
}

@Composable
private fun CodeField(value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(Clinic.CODE_MAX)) },
        label = { Text("Code or initials") },
        supportingText = { Text("No names, please. Up to ${Clinic.CODE_MAX} letters.") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ProfilePage(ui: ClinicUi, s: ClinicState, id: Long, moves: List<Move>, vm: ClinicViewModel, onSwitch: (Long) -> Unit, onBack: () -> Unit) {
    val p = s.profiles.firstOrNull { it.id == id } ?: return
    var deleting by rememberSaveable { mutableStateOf(false) }
    // Closes by itself once the new code is saved; stays open if that code is taken.
    var renaming by rememberSaveable(p.code) { mutableStateOf(false) }
    var code by rememberSaveable(p.code) { mutableStateOf(p.code) }
    val inUse = id == s.inUse
    Page(title = p.code, subtitle = if (inUse) "In use on this device now." else null, onBack = onBack) {
        if (!inUse) PrimaryButton("Switch to ${p.code}", { vm.lock(); onSwitch(id) })
        SectionTitle("Program")
        SoftCard {
            val program = ui.program
            if (program == null) Note("No limits. Every game, move and setting is open.") else LimitList(program.limits, moves)
        }
        SecondaryButton(if (ui.program == null) "Make a program" else "Change the program", { vm.go(ClinicPage.Edit(id)) })
        if (ui.program != null) {
            SecondaryButton("Show the program code", { vm.go(ClinicPage.Code(id)) })
            SecondaryButton("Remove the program", { vm.removeProgram(id) })
        }
        SectionTitle("Profile")
        if (renaming) {
            CodeField(code) { code = it }
            ui.message?.let { Said(it) }
            PrimaryButton("Save the code", { vm.rename(id, code) }, enabled = Clinic.cleanCode(code).isNotEmpty())
            SecondaryButton("Not now", { renaming = false })
        } else {
            SecondaryButton("Change the code", { renaming = true })
        }
        when {
            id == StorageProvider.ME -> Note("The first profile can't be deleted. Its records can be, in Settings, while it is in use.")
            inUse -> Note("To delete this profile, switch to another one first.")
            else -> SecondaryButton("Delete this profile", { deleting = true })
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${p.code}?") },
            text = { Text("This removes their check-ins, sessions, saved games, own moves, settings and program from this device. It can't be undone.") },
            confirmButton = { TextButton(onClick = { deleting = false; vm.delete(id) }) { Text("Delete this profile") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Keep it") } },
        )
    }
}

/** Every limit is off until it is switched on, and starts at its gentlest useful value. */
@Composable
private fun EditProgram(ui: ClinicUi, id: Long, moves: List<Move>, vm: ClinicViewModel, onBack: () -> Unit) {
    val l = ui.draft
    val set = vm::edit
    val names = remember(moves) { moves.associate { it.id to it.name } }
    Page(
        title = "Program",
        subtitle = "Switch on only the limits you want. The person can always do less, go slower, rest longer, sit down or stop.",
        onBack = onBack,
        bottomLine = true,
        bottom = { PrimaryButton("Save the program", { vm.saveProgram(id) }) },
    ) {
        SectionTitle("Thinking")
        Limit("Most pairs", l.maxPairs, ProgramLimits.PAIRS, 1, 2, { "$it pairs" }) { v -> set { it.copy(maxPairs = v) } }
        Limit("Longest list to remember", l.maxList, ProgramLimits.LIST, 1, 3, { "$it at a time" }, "Sequence, and Count and Recall.") { v -> set { it.copy(maxList = v) } }
        Limit("One Back", l.maxBack, GameOptions.HOW_FAR_BACK, 1, 1, { if (it == 1) "One cue back" else "Up to two back" }) { v -> set { it.copy(maxBack = v) } }
        Limit("Least time between cues", l.minPaceSec, ProgramLimits.PACE, 1, 5, { app.tandem.core.session.Pace.words(it) }) { v -> set { it.copy(minPaceSec = v) } }
        Limit("Quickest beat", l.minBeatSec, ProgramLimits.BEAT, 1, 5, { "A cue every $it seconds" }) { v -> set { it.copy(minBeatSec = v) } }

        SectionTitle("Moving")
        PlainSwitchRow("Seated only", l.seatedOnly, { on -> set { it.copy(seatedOnly = on) } })
        Limit("Most reps per cue", l.maxReps, Reps.MIN..Reps.MAX, 1, 5, { Reps.words(it) }) { v -> set { it.copy(maxReps = v) } }
        PlainSwitchRow("Allow the reps challenge", l.repsChallenge, { on -> set { it.copy(repsChallenge = on) } }, detail = "Some cues show a number, up to 2, to do instead.")

        SectionTitle("Rounds and rest")
        Limit("Least rest between rounds", l.minRestSec, ProgramLimits.REST, 15, 90, { "%d:%02d".format(it / 60, it % 60) }) { v -> set { it.copy(minRestSec = v) } }
        Limit("Most rounds", l.maxRounds, ProgramLimits.ROUNDS, 1, 3, { if (it == 1) "1 round" else "$it rounds" }, "A round is about 8 cues, or the time set on a beat, and then a rest.") { v -> set { it.copy(maxRounds = v) } }
        Limit("Longest round on a beat", l.maxRoundSec, ProgramLimits.ROUND_SEC, 5, 30, { "$it seconds" }) { v -> set { it.copy(maxRoundSec = v) } }
        Limit("Longest session", l.maxSessionMin, ProgramLimits.SESSION_MIN, 5, 15, { "$it minutes" }, "The round in progress is finished first, then the session ends.") { v -> set { it.copy(maxSessionMin = v) } }
        Limit("Sessions planned", l.sessionsPerWeek, ProgramLimits.PER_WEEK, 1, 3, { if (it == 1) "1 a week" else "$it a week" }, "For your report only. The person never sees a count of missed sessions.") { v -> set { it.copy(sessionsPerWeek = v) } }

        Limit("Heart-rate ceiling", l.heartCeiling, ProgramLimits.HEART, 5, 110, { "$it beats a minute" }, "Used on the rest screen when a heart-rate sensor is connected. This is your number to choose. Tandem doesn't suggest one.") { v -> set { it.copy(heartCeiling = v) } }

        SectionTitle("Games allowed")
        PlainSwitchRow("Choose which games", l.games != null, { on -> set { it.copy(games = if (on) Game.entries.filter { g -> g.group == GameGroup.SPOTTING }.toSet() else null) } })
        l.games?.let { picked ->
            Game.entries.forEach { g ->
                CheckCard(g.title, g in picked, {
                    val next = if (g in picked) picked - g else picked + g
                    // At least one game always stays.
                    if (next.isNotEmpty()) set { it.copy(games = next) }
                })
            }
        }

        SectionTitle("Exercises allowed")
        PlainSwitchRow("Choose which exercises", l.moves != null, { on -> set { it.copy(moves = if (on) app.tandem.core.moves.SlotDefaults.moves.toSet() else null) } }, detail = "From the moves written for Tandem. Pick at least four, so every key can have its own.")
        l.moves?.let { picked ->
            ProgramLimits.SHARED_MOVES.forEach { m ->
                CheckCard(names[m] ?: m, m in picked, {
                    val next = if (m in picked) picked - m else picked + m
                    if (next.isNotEmpty()) set { it.copy(moves = next) }
                })
            }
        }
    }
}

/** One limit: a switch, and once it is on, minus and plus. */
@Composable
private fun Limit(
    title: String,
    value: Int?,
    range: IntRange,
    step: Int,
    start: Int,
    words: (Int) -> String,
    detail: String? = null,
    onChange: (Int?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PlainSwitchRow(title, value != null, { on -> onChange(if (on) start else null) }, detail = detail)
        if (value != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedIconButton({ onChange((value - step).coerceIn(range)) }, enabled = value > range.first, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Less: $title")
                }
                Text(
                    words(value),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                OutlinedIconButton({ onChange((value + step).coerceIn(range)) }, enabled = value < range.last, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "More: $title")
                }
            }
        }
    }
}
