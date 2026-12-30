package app.tandem.ui.screens

import app.tandem.ui.components.MicButton
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import app.tandem.audio.Chime
import app.tandem.data.Accent
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.tandem.data.Companion
import app.tandem.data.Program
import app.tandem.ui.components.CompanionArt
import app.tandem.data.Settings
import app.tandem.ui.clinic.ProgramPanel
import app.tandem.data.ThemeChoice
import app.tandem.core.game.CueLook
import app.tandem.ui.components.ChoiceCard
import app.tandem.core.moves.MoveAbility
import app.tandem.ui.components.ColorCheck
import app.tandem.ui.components.FoldRow
import app.tandem.ui.components.HeartPanel
import app.tandem.ui.components.LookSamples
import app.tandem.ui.components.heartSummary
import app.tandem.ui.components.Pill
import app.tandem.ui.components.Pills
import app.tandem.ui.components.PanelHeading
import app.tandem.ui.components.PlainSwitchRow
import app.tandem.ui.components.rememberFoldGroup
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.core.log.LogData
import app.tandem.core.log.LogPart
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SectionTitle
import app.tandem.ui.components.SoftCard
import app.tandem.ui.theme.Palette
import app.tandem.ui.theme.accentColor
import kotlinx.coroutines.launch

/** The folded rows of Settings. The first group is about the person: what setup asks, kept here to change. */
private enum class SettingsRow(val title: String, val group: String) {
    MOVING("How you move best", "Made for you"),
    LEVEL("Starting level", "Made for you"),
    READING("Font and text size", "Made for you"),
    COLORS("Telling colors apart", "Made for you"),
    THEME("Theme", "Look, sound and sessions"),
    COMPANION("Companion", "Look, sound and sessions"),
    SOUND("Sound", "Look, sound and sessions"),
    SESSIONS("Games and sessions", "Look, sound and sessions"),
    PROTECT("Protect my energy", "Look, sound and sessions"),
    HEART("Heart rate", "Look, sound and sessions"),
    ABOUT("About you", "You and your data"),
    PROGRAM("Programs and clinicians", "You and your data"),
    COPY("Save or move your data", "You and your data"),
    CLEAR_LOG("Clear my log", "You and your data"),
    PRIVACY("Privacy", "You and your data"),
}

private val SETTINGS_KEYS = SettingsRow.entries.map { it.name }

@Composable
fun SettingsScreen(
    settings: Settings,
    moves: List<app.tandem.core.moves.Move>,
    onChange: ((Settings) -> Settings) -> Unit,
    onCredits: () -> Unit,
    onDeleteAll: () -> Unit,
    log: LogData = LogData(),
    onClearLog: (Set<LogPart>) -> Unit = {},
    onCueTour: (() -> Unit)? = null,
    onPrivacy: () -> Unit = {},
    onSetUpAgain: () -> Unit = {},
    program: Program? = null,
    onUseProgram: (app.tandem.core.program.ProgramLimits) -> Unit = {},
    onClinic: () -> Unit = {},
    onSaveCopy: () -> Unit = {},
    onBringBack: () -> Unit = {},
    /** Whether adding a minute is reasonable yet, in words. */
    protectNote: String? = null,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val folds = rememberFoldGroup(SETTINGS_KEYS, scroll)

    Page(title = "Settings", subtitle = "Tap a row to change it, any time.", scroll = scroll) {
        SettingsRow.entries.groupBy { it.group }.forEach { (group, rows) ->
            SectionTitle(group)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { row ->
                    FoldRow(
                        row.title,
                        if (row == SettingsRow.CLEAR_LOG) LogPart.words(LogPart.inside(log), log).ifEmpty { "Nothing in it" } else settingsSummary(row, settings, program),
                        folds.isOpen(row.name),
                        onToggle = { folds.toggle(row.name) },
                        modifier = folds.track(row.name),
                    ) {
                        when (row) {
                            SettingsRow.MOVING -> MoveAbilityContent(settings, onChange)
                            SettingsRow.LEVEL -> MoveLevelChoices(settings, moves, onChange)
                            SettingsRow.READING -> FontPickerContent(settings, onChange)
                            SettingsRow.COLORS -> ColorCheck(settings.colorBlindPalette) { on -> onChange { it.copy(colorBlindPalette = on) } }
                            SettingsRow.THEME -> ThemePanel(settings, onChange)
                            SettingsRow.COMPANION -> CompanionPanel(settings, onChange)
                            SettingsRow.SOUND -> SoundPanel(settings, onChange)
                            SettingsRow.SESSIONS -> SessionsPanel(settings, onChange)
                            SettingsRow.PROTECT -> app.tandem.ui.components.ProtectEnergyContent(settings, protectNote, onChange)
                            SettingsRow.HEART -> HeartPanel(settings, onChange)
                            SettingsRow.ABOUT -> AboutPanel(settings, onChange)
                            SettingsRow.PROGRAM -> ProgramPanel(program, moves, onUseProgram, onClinic)
                            SettingsRow.COPY -> BackupPanel(onSaveCopy, onBringBack)
                            SettingsRow.CLEAR_LOG -> ClearLogPanel(log, settings.protectEnergy, onClearLog, onSaveCopy)
                            SettingsRow.PRIVACY -> PrivacyPanel(onPrivacy, onCredits, onCueTour, onDelete = { confirmDelete = true })
                        }
                    }
                }
            }
            if (group == SettingsRow.MOVING.group) SecondaryButton("Go through setup again", onSetUpAgain)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete all your data?") },
            text = { Text("This removes your check-ins, sessions and settings from this phone. A copy you saved stays where you put it. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDeleteAll() }) { Text("Delete everything") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep my data") } },
        )
    }
}

/** What a folded row says is set now. */
private fun settingsSummary(row: SettingsRow, s: Settings, program: Program?): String = when (row) {
    SettingsRow.CLEAR_LOG -> "" // counted from the log itself
    SettingsRow.HEART -> heartSummary(s, program?.limits ?: app.tandem.core.program.ProgramLimits.NONE)
    SettingsRow.PROGRAM -> if (program == null) "No limits set" else "A program sets some limits"
    SettingsRow.MOVING -> abilitiesSummary(s.moveAbilities)
    SettingsRow.LEVEL -> s.moveLevel.title
    SettingsRow.READING -> "${s.font.title} \u00b7 ${app.tandem.data.TextSize.forFont(s.font, s.textSize).title}"
    SettingsRow.COLORS -> if (s.colorBlindPalette) "Color-blind palette on" else "Standard colors"
    SettingsRow.THEME -> if (s.theme == ThemeChoice.CUSTOM) "Custom \u00b7 ${s.customAccent.title}" else s.theme.title
    SettingsRow.COMPANION -> s.homeCompanion.title
    SettingsRow.SOUND -> when {
        s.chime && s.affirmation -> "Chime and spoken affirmation on"
        s.chime -> "Chime on"
        s.affirmation -> "Spoken affirmation on"
        else -> "Off"
    }
    SettingsRow.SESSIONS -> "What cues show, pace and brightness"
    SettingsRow.PROTECT -> if (s.protectEnergy) "On \u00b7 ${app.tandem.core.checkin.ProtectEnergy.minuteWords(s.protectMinutes)} a session" else "Off"
    SettingsRow.ABOUT -> s.name.trim().ifEmpty { "Name and pronouns, both optional" }
    SettingsRow.COPY -> "A locked file you keep"
    SettingsRow.PRIVACY -> "Everything stays on this phone"
}

internal fun abilitiesSummary(picked: Set<MoveAbility>): String = when {
    picked.isEmpty() -> "Not set yet, so every move shows"
    MoveAbility.PICK_MYSELF in picked -> "You pick moves yourself"
    else -> MoveAbility.entries.filter { it in picked }.joinToString(", ") { it.title.lowercase() }.replaceFirstChar { it.uppercase() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    ThemeChoice.entries.forEach { t ->
        ChoiceCard(t.title, settings.theme == t, { onChange { it.copy(theme = t) } })
    }
    if (settings.theme == ThemeChoice.CUSTOM) {
        Note("Your color takes the place of the gold everywhere, and in the app's icon once you leave Tandem. Cue colors stay the same, so their matched brightness holds.")
        Accent.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { a -> Swatch(a, settings.customAccent == a, Modifier.weight(1f)) { onChange { it.copy(customAccent = a) } } }
            }
        }
        PlainSwitchRow("Dark base", settings.customDark, { on -> onChange { it.copy(customDark = on) } })
    }
}

/** A character for Home, or none. None comes first: it is what everyone starts with. */
@Composable
private fun CompanionPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Note("A character takes the logo's place on Home, and waves once when you open Tandem. With your phone's animations off, it stays still.")
    val all = listOf(Companion.NONE) + (Companion.entries - Companion.NONE)
    all.forEach { c ->
        ChoiceCard(
            c.title, settings.homeCompanion == c, { onChange { it.copy(homeCompanion = c) } }, detail = c.description,
            leading = if (c == Companion.NONE) null else ({ Box(Modifier.clearAndSetSemantics { }) { CompanionArt(c, Modifier.size(56.dp)) } }),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    val scope = rememberCoroutineScope()
    Note("Sound is off to start. Volume follows your phone.")
    PlainSwitchRow(
        "Chime",
        settings.chime,
        { on -> onChange { it.copy(chime = on) } },
        detail = "A soft, warm chime when the first cue appears, and when a session ends.",
    )
    if (settings.chime) {
        TextButton(onClick = { scope.launch { Chime.play() } }) { Text("Play the chime once") }
    }
    PlainSwitchRow(
        "Spoken affirmation",
        settings.affirmation,
        { on -> onChange { it.copy(affirmation = on) } },
        detail = "A short spoken line, using an on-device voice. With both off, a line of text shows.",
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionsPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    PanelHeading("What cues show")
    Pills {
        CueLook.entries.forEach { look ->
            Pill(look.title, settings.cueLook == look, { onChange { it.copy(cueLook = look) } }, leading = { LookSamples(look, settings.colorBlindPalette, 24.dp) })
        }
    }
    Note(settings.cueLook.detail)
    if (settings.cueLook == CueLook.JUST_COLOR) {
        Note("Colored Shapes, Colored Letters, Patterns, Pictures and Rule Switch always show what they need. For a plain color game, pick Colors.")
    }

    PanelHeading("Pace")
    app.tandem.ui.components.PaceControl(settings.paceSec, inRow = true) { sec -> onChange { it.copy(paceSec = sec) } }

    PanelHeading("On the session screen")
    val cap = settings.sessionBrightness
    var shownCap by rememberSaveable(cap) { mutableStateOf(cap.toFloat()) }
    Text(
        "Brightness cap: " + if (shownCap.toInt() >= app.tandem.core.session.BrightnessCap.NONE) "off, follows your phone" else "${shownCap.toInt()}%",
        style = MaterialTheme.typography.titleMedium,
    )
    androidx.compose.material3.Slider(
        value = shownCap,
        onValueChange = { shownCap = (Math.round(it / 10f) * 10).toFloat() },
        onValueChangeFinished = { onChange { it.copy(sessionBrightness = shownCap.toInt()) } },
        valueRange = app.tandem.core.session.BrightnessCap.RANGE.first.toFloat()..app.tandem.core.session.BrightnessCap.RANGE.last.toFloat(),
        steps = (app.tandem.core.session.BrightnessCap.RANGE.last - app.tandem.core.session.BrightnessCap.RANGE.first) / app.tandem.core.session.BrightnessCap.STEP - 1,
        modifier = Modifier.semantics { stateDescription = if (shownCap.toInt() >= 100) "Off" else "${shownCap.toInt()} percent" },
    )
    Note("The session screen is never brighter than this. Other screens follow your phone.")
    PlainSwitchRow(
        "Cue as a centered card",
        settings.cueAsCard,
        { on -> onChange { it.copy(cueAsCard = on) } },
        detail = "A plain, still card behind the cue circle.",
    )

    PanelHeading("Saving games")
    PlainSwitchRow(
        "Ask to save new games",
        settings.askToSaveGames,
        { on -> onChange { it.copy(askToSaveGames = on) } },
        detail = "On the way to the check-in, offer to save a game you haven't saved yet.",
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutPanel(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Note("Both optional, change them any time. They stay on this phone.")
    var name by rememberSaveable(settings.name) { mutableStateOf(settings.name) }
    var pronouns by rememberSaveable(settings.pronouns) { mutableStateOf(settings.pronouns) }
    OutlinedTextField(
        value = name,
        onValueChange = { v -> name = app.tandem.core.Letters.first(v, 40); onChange { it.copy(name = app.tandem.core.Letters.first(v, 40)) } },
        label = { Text("Name") },
        trailingIcon = { MicButton(name, { v -> name = app.tandem.core.Letters.first(v, 40); onChange { it.copy(name = app.tandem.core.Letters.first(v, 40)) } }, "Say your name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = pronouns,
        onValueChange = { v -> pronouns = app.tandem.core.Letters.first(v, 40); onChange { it.copy(pronouns = app.tandem.core.Letters.first(v, 40)) } },
        label = { Text("Pronouns, in your own words") },
        trailingIcon = { MicButton(pronouns, { v -> pronouns = app.tandem.core.Letters.first(v, 40); onChange { it.copy(pronouns = app.tandem.core.Letters.first(v, 40)) } }, "Say your pronouns") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacyPanel(onPrivacy: () -> Unit, onCredits: () -> Unit, onCueTour: (() -> Unit)?, onDelete: () -> Unit) {
    Note("No account, no internet access, no analytics. Your log is encrypted on this device, and is copied only if you save a copy yourself.")
    SecondaryButton("Read the privacy page", onPrivacy)
    SecondaryButton("Credits and licenses", onCredits)
    // Debug builds only: for screen recordings that go through a flash checker.
    if (onCueTour != null) SecondaryButton("Cue tour (debug build)", onCueTour)
    SecondaryButton("Delete all my data", onDelete)
}

/** Clears the log, or only parts of it. Asks once more first, with what will go and how much. */
@Composable
private fun ClearLogPanel(log: LogData, protecting: Boolean, onClear: (Set<LogPart>) -> Unit, onSaveCopy: () -> Unit) {
    val inside = LogPart.inside(log)
    var kept by rememberSaveable { mutableStateOf(listOf<String>()) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var cleared by rememberSaveable { mutableStateOf("") }
    val picked = inside.filter { it.name !in kept }
    if (cleared.isNotEmpty()) Text(cleared, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (inside.isEmpty()) {
        if (cleared.isEmpty()) Note("Your log is empty. There is nothing to clear.")
        return
    }
    Note("For a fresh start, such as after trying Tandem out. Pick what to clear. Your games, exercises and settings stay.")
    Pills {
        inside.forEach { p ->
            Pill("${p.title} (${p.count(log)})", p in picked, { cleared = ""; kept = if (p.name in kept) kept - p.name else kept + p.name }, spoken = LogPart.words(listOf(p), log))
        }
    }
    SecondaryButton("Save a copy first", onSaveCopy)
    SecondaryButton("Clear these", { asking = true }, enabled = picked.isNotEmpty())

    if (asking && picked.isNotEmpty()) {
        val words = LogPart.words(picked, log)
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Clear this from your log?") },
            text = {
                Text(
                    "This deletes $words from this phone. It can't be undone. A copy you saved stays where you put it." +
                        if (protecting && LogPart.SESSIONS in picked) " Protect my energy will count its quiet days again from today." else "",
                )
            },
            confirmButton = { TextButton(onClick = { asking = false; cleared = "Cleared: $words."; kept = emptyList(); onClear(picked.toSet()) }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Keep my log") } },
        )
    }
}

/** An accent swatch with its name written under it. */
@Composable
private fun Swatch(accent: Accent, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(accentColor(accent), CircleShape)
                .border(if (selected) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Outlined.Check, contentDescription = null, tint = Palette.Ink)
        }
        app.tandem.ui.components.FitText(accent.title, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun CreditsScreen(onBack: () -> Unit) {
    Page(title = "Credits and licenses", onBack = onBack) {
        Credit("Inter", "Default font. SIL Open Font License 1.1. The Inter Project Authors.")
        Credit("Atkinson Hyperlegible", "Font by the Braille Institute of America. SIL Open Font License 1.1.")
        Credit("OpenDyslexic", "Font by Abbie Gonzalez. SIL Open Font License 1.1.")
        Credit("free-exercise-db", "Exercise names and steps from yuhonas/free-exercise-db, released into the public domain under The Unlicense. Its photos are not used.")
        Credit("ZXing", "Draws program codes as QR pictures. Apache License 2.0. The ZXing authors.")
        Credit("Pictures", "Move pictures are simple placeholder icons for now.")
        Note("Full license texts ship inside the app's assets/licenses folder.")
    }
}

@Composable
private fun Credit(title: String, body: String) {
    SoftCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
