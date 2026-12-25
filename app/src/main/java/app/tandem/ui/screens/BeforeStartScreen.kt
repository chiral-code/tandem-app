package app.tandem.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.ProtectMinutes
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SoftCard
import app.tandem.ui.session.acceptText
import app.tandem.ui.session.suggestionText
import app.tandem.ui.theme.LocalCardTints
import app.tandem.ui.theme.Palette
import java.time.LocalDate

/**
 * After Start on Home: the day-after question (when due), "How are you arriving today?" and
 * "How much today?" (a time or a number of cues), then on to the games. Every answer is optional; Continue always works.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val tints = LocalCardTints.current
    val outline = MaterialTheme.colorScheme.onSurfaceVariant

    // Today's check-in, so answers given earlier today show as picked.
    val todayIso = LocalDate.now().toString()
    val saved = log.checkIns.filter { it.date == todayIso }.maxByOrNull { it.savedAtMillis }
    var energy by remember(todayIso, saved?.savedAtMillis) { mutableStateOf(saved?.energy) }
    var fog by remember(todayIso, saved?.savedAtMillis) { mutableStateOf(saved?.fog) }
    var feelings by remember(todayIso, saved?.savedAtMillis) { mutableStateOf(saved?.feelings.orEmpty()) }
    fun save() = onArriving(energy, fog, feelings)

    Page(
        title = "Before we begin",
        subtitle = "A few taps to fit today's session to you. Skip any of them.",
        onBack = onBack,
        bottom = { PrimaryButton("Continue", onContinue) },
    ) {
        // Protecting energy: feeling worse comes first, then one short time that ends the session by itself.
        if (protectMinutes != null) {
            NextDayCard(nextDayDue, onNextDay, onAcceptSuggestion, protectMinutes, onSettings, onRest = onBack)
            SoftCard {
                Text("How much today?", style = MaterialTheme.typography.titleLarge)
                ProtectMinutes(protectMinutes, onSettings)
                ProtectEnergy.easingNote(log.afterDays, LocalDate.now())?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                Note("Protect my energy is on. The session ends by itself after this, and you can stop any time.")
            }
        } else
        // A time or a number of cues, never both: picking one lets go of the other.
        // A gentle note shows when it is reached; nothing stops by itself.
        SoftCard {
            Text("How much today?", style = MaterialTheme.typography.titleLarge)
            Text("How long", style = MaterialTheme.typography.titleMedium)
            GoalChips(SessionGoal.MINUTES, goal, onGoal)
            Text("Or how many cues", style = MaterialTheme.typography.titleMedium)
            GoalChips(SessionGoal.CUES, goal, onGoal)
            CueStepper((goal as? SessionGoal.Cues)?.count, onGoal)
            Text(
                "Pick one, or skip both. Stop any time. A short session is a whole session.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // The day after a session: one tap, asked once, skippable.
        if (protectMinutes == null) NextDayCard(nextDayDue, onNextDay, onAcceptSuggestion)

        // How are you arriving today? Saved as you tap; skipping is fine.
        SoftCard(color = tints.butter) {
            Text("How are you arriving today?", style = MaterialTheme.typography.titleLarge)
            Text("Energy", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Energy.entries.reversed().forEach { e ->
                    PickChip(e.word, energy == e, { energy = if (energy == e) null else e; save() }) {
                        DayGlyph(e.shape, energyFill(e), outline, size = 16.dp)
                    }
                }
            }
            Text("Brain fog", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Fog.entries.reversed().forEach { f ->
                    PickChip(f.word, fog == f, { fog = if (fog == f) null else f; save() }) {
                        DayGlyph(
                            if (f == Fog.CLEAR) DayShape.CIRCLE else DayShape.DIAMOND,
                            if (f == Fog.CLEAR) Color.Transparent else Palette.Lavender.copy(alpha = if (f == Fog.FOGGY) 1f else 0.45f),
                            outline,
                            size = 16.dp,
                        )
                    }
                }
            }
            Text("Any words that fit (optional)", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Feeling.entries.forEach { w ->
                    PickChip(w.word, w in feelings, {
                        feelings = if (w in feelings) feelings - w else feelings + w
                        save()
                    })
                }
            }
            Text(
                if (saved != null) "Saved for today. Only you see this, on this phone." else "Only you see this. It stays on this phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The exact number of cues, one at a time. Before anything is picked it shows a dash, and either button starts it off. */
@Composable
private fun CueStepper(count: Int?, onPick: (SessionGoal?) -> Unit) {
    fun step(by: Int) = onPick(SessionGoal.Cues(if (count == null) SessionGoal.CUES_START else (count + by).coerceIn(SessionGoal.CUE_RANGE)))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton({ step(-1) }, enabled = count != SessionGoal.CUE_RANGE.first, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Outlined.Remove, contentDescription = "One cue fewer")
        }
        Text(
            count?.let { SessionGoal.Cues(it).words } ?: "\u2013",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics {
                contentDescription = count?.let { "${SessionGoal.Cues(it).words} picked" } ?: "No number of cues picked"
                liveRegion = LiveRegionMode.Polite
            },
        )
        OutlinedIconButton({ step(1) }, enabled = count != SessionGoal.CUE_RANGE.last, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = "One cue more")
        }
    }
}

/** One row of times or cue counts. Wraps at large text, so no label is cut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalChips(choices: List<SessionGoal>, picked: SessionGoal?, onPick: (SessionGoal?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        choices.forEach { g -> PickChip(g.words, picked == g, { onPick(if (picked == g) null else g) }) }
    }
}

/** A choice chip: a tick and a word when picked, so picked never relies on color. */
@Composable
private fun PickChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: (@Composable () -> Unit)? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.titleSmall) },
        leadingIcon = if (selected || glyph != null) {
            {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selected) Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    glyph?.invoke()
                }
            }
        } else null,
        modifier = modifier.heightIn(min = 48.dp),
    )
}

/**
 * "How did yesterday's session sit with you?" After an answer it may offer something
 * gentler for next time, which only changes anything if the person says yes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextDayCard(
    due: AfterAsk?,
    onAnswer: (AfterAsk, Afterward?) -> Suggestion,
    onAccept: (Suggestion) -> Unit,
    protectMinutes: Int? = null,
    onSettings: ((Settings) -> Settings) -> Unit = {},
    onRest: () -> Unit = {},
) {
    var easeOff by rememberSaveable { mutableStateOf(false) }
    var offer by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Suggestion>(Suggestion.None) }
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    if (due != null) {
        SoftCard {
            Text(due.question, style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Afterward.entries.forEach { a ->
                    PickChip(a.word, false, {
                        val s = onAnswer(due, a)
                        if (protectMinutes != null && a == Afterward.WORSE) { easeOff = true; return@PickChip }
                        pending = s
                        offer = when {
                            s != Suggestion.None -> suggestionText(s)
                            a == Afterward.FINE -> "Good to hear. Thanks for telling me."
                            else -> "Thanks for telling me. Rest counts too, and you can pick a slower pace any time."
                        }
                    }) {
                        DayGlyph(a.shape, Color.Transparent, outline, size = 16.dp)
                    }
                }
            }
            TextButton(onClick = { onAnswer(due, null) }) { Text("Skip") }
        }
    } else if (easeOff) {
        // Felt worse while protecting energy: less, or nothing at all, today. Said once, kindly.
        SoftCard {
            Text("Thanks for telling me. Let's do less for now.", style = MaterialTheme.typography.titleLarge)
            Text("A rest day counts, and so does a shorter session.", style = MaterialTheme.typography.bodyLarge)
            PrimaryButton("Rest today", { easeOff = false; onRest() })
            if (protectMinutes != null && protectMinutes > ProtectEnergy.MINUTES.first) {
                SecondaryButton("Make sessions 1 minute shorter", {
                    onSettings { it.copy(protectMinutes = (it.protectMinutes - 1).coerceIn(ProtectEnergy.MINUTES)) }
                    easeOff = false
                })
            }
            TextButton(onClick = { easeOff = false }) { Text("Close") }
        }
    } else if (offer != null) {
        SoftCard {
            Text(offer!!, style = MaterialTheme.typography.bodyLarge)
            if (pending != Suggestion.None) {
                Note("Nothing changes unless you say yes.")
                PrimaryButton(acceptText(pending), { onAccept(pending); pending = Suggestion.None; offer = null })
                SecondaryButton("Keep it as it is", { pending = Suggestion.None; offer = null })
            } else {
                TextButton(onClick = { offer = null }) { Text("Close") }
            }
        }
    }
}
