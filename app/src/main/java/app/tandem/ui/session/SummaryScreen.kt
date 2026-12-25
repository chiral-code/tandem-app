package app.tandem.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tandem.audio.Chime
import app.tandem.audio.Speaker
import app.tandem.core.session.ProgressionAdvisor
import app.tandem.core.session.Rating
import app.tandem.core.session.Suggestion
import app.tandem.data.GentleSteps
import app.tandem.data.Settings
import app.tandem.data.allowed
import app.tandem.ui.clinic.LocalLimits
import app.tandem.ui.clinic.SetByProgram
import app.tandem.ui.components.ChoiceCard
import app.tandem.ui.components.CompanionArt
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SectionTitle
import app.tandem.ui.components.SoftCard

private fun countWord(n: Int): String = when (n) {
    1 -> "one"; 2 -> "two"; 3 -> "three"; 4 -> "four"; 5 -> "five"; 6 -> "six"
    else -> n.toString()
}

/** One short, warm line about effort. Never about scores, never shaming. */
fun cheerLine(roundsDone: Int, cuesDone: Int, stoppedEarly: Boolean, feltWorse: Boolean, name: String, goalMet: Boolean = false): String {
    val hi = if (name.isBlank()) "" else ", ${name.trim()}"
    return when {
        feltWorse -> "Good call to stop there$hi. Rest well."
        cuesDone == 0 -> "You showed up today$hi. That counts."
        goalMet -> "Nice work$hi. You did what you picked for today."
        stoppedEarly && cuesDone > 0 -> "Good call to stop there$hi. You did $cuesDone ${if (cuesDone == 1) "cue" else "cues"} today."
        stoppedEarly -> "Good call to stop there$hi."
        roundsDone == 1 -> "Nice work$hi, that's one round done."
        else -> "Nice work$hi, that's ${countWord(roundsDone)} rounds done."
    }
}

@Composable
fun SummaryScreen(
    vm: SessionViewModel,
    settings: Settings,
    onSave: (app.tandem.core.log.SessionRecord) -> Unit,
    onAcceptSuggestion: (Suggestion) -> Unit,
    onDone: () -> Unit,
    played: Set<app.tandem.core.game.Game> = emptySet(),
    /** Earlier sessions, to know what someone is used to. */
    history: List<app.tandem.core.log.SessionRecord> = emptyList(),
) {
    StageWindow()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val state = ui?.state ?: return
    val plan = ui!!.plan
    val context = LocalContext.current

    var rating by rememberSaveable { mutableStateOf<Rating?>(null) }
    var suggestionAnswered by rememberSaveable { mutableStateOf(false) }

    val cuesDone = state.results.sumOf { it.done }
    val line = cheerLine(state.fullRounds, cuesDone, state.stoppedEarly, state.feltWorse, settings.name, state.goalMet)

    // Completion cheer: chime and spoken line are separate switches. Both off = text only.
    val speaker = remember { if (settings.affirmation) Speaker(context) else null }
    LaunchedEffect(vm.sessionId) {
        // Saved right away so nothing is lost; the answer below is added when it's tapped.
        if (vm.cheered) return@LaunchedEffect
        vm.cheered = true
        vm.record(null)?.let(onSave)
        if (settings.chime) Chime.play()
        if (speaker != null) {
            kotlinx.coroutines.delay(600)
            speaker.say(line)
        }
    }
    DisposableEffect(Unit) {
        onDispose { speaker?.shutdown() }
    }

    // Ideas for next time come only after the person says how it felt.
    // Worked out once per rating, so saying yes (which changes the settings) can't change the question.
    val limits = LocalLimits.current
    val suggestion = remember(rating) {
        if (rating == null || (state.stoppedEarly && state.feltWorse)) {
            Suggestion.None
        } else {
            val before = history.filter { it.savedAtMillis != vm.sessionId }
            val own = settings.game == plan.game
            val beats = before.count { it.beatSec != null } + if (plan.onABeat) 1 else 0
            val idea = ProgressionAdvisor.suggest(
                plan.game, plan.repsChallenge, state.results, rating,
                played + plan.game + app.tandem.core.game.Game.entries.filterNot(limits::allows),
                ratingBefore = before.lastOrNull { it.game == plan.game.name }?.rating,
                // Protecting energy never offers more, only gentler.
                hardDay = plan.gentleness > 0 || plan.protectEnergy,
                stepUp = if (own) GentleSteps.suggest(settings, up = true, beatSessions = beats)?.takeIf { limits.allowed(it, settings) == it } else null,
                stepDown = if (own) GentleSteps.suggest(settings, up = false) else null,
            )
            limits.allowed(idea, settings)
        }
    }
    var taken by rememberSaveable { mutableStateOf<Boolean?>(null) }
    fun save() {
        vm.record(rating, suggestionText(suggestion).ifEmpty { null }, if (suggestion == Suggestion.None) null else taken ?: false)?.let(onSave)
    }
    // Saved as it is tapped, so leaving any other way than Done keeps it too.
    LaunchedEffect(rating, taken) { if (rating != null) save() }

    Page(
        title = if (state.stoppedEarly) "Session ended" else "Session done",
        bottom = {
            PrimaryButton("Done", onClick = {
                save()
                onDone()
            })
        },
    ) {
        val config = androidx.compose.ui.platform.LocalConfiguration.current
        val landscape = config.screenWidthDp > config.screenHeightDp
        val recap: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CompanionArt(settings.homeCompanion, Modifier.size(if (landscape) 72.dp else 96.dp))
                Text(line, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            }
            SoftCard {
                // "2 of 5 rounds" would read as unfinished when the picked time or cues were done.
                val picked = plan.goal?.takeIf { state.goalMet }
                Text(
                    when {
                        plan.protectEnergy && vm.endedByCap -> "That's your ${app.tandem.core.checkin.ProtectEnergy.minuteWords(plan.maxMinutes ?: settings.protectMinutes)}"
                        plan.protectEnergy -> if (state.fullRounds == 1) "1 round" else "${state.fullRounds} rounds"
                        picked != null -> "You picked ${picked.words}"
                        else -> "${state.fullRounds} of ${plan.rounds} rounds"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (cuesDone == 0) "Showing up is the first step. Rest days count too." else "$cuesDone ${if (cuesDone == 1) "cue" else "cues"} done",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (vm.endedByCap && !plan.protectEnergy) SetByProgram("That's the time in your program for one session.")
            }
        }
        val feel: @Composable () -> Unit = {
            SectionTitle("How did that feel?")
            Rating.entries.forEach { r ->
                ChoiceCard(title = r.word, selected = rating == r, onClick = { rating = r })
            }

            if (suggestion != Suggestion.None && !suggestionAnswered) {
                SectionTitle("An idea for next time")
                SoftCard {
                    Text(suggestionText(suggestion), style = MaterialTheme.typography.bodyLarge)
                    Note("The app never changes your game on its own.")
                }
                PrimaryButton(acceptText(suggestion), onClick = {
                    onAcceptSuggestion(suggestion)
                    taken = true
                    suggestionAnswered = true
                })
                SecondaryButton("Keep it as it is", onClick = { suggestionAnswered = true })
            }
        }
        if (landscape) {
            // Two panes: what you did on the left, how it felt on the right.
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) { recap() }
                androidx.compose.foundation.layout.Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) { feel() }
            }
        } else {
            recap()
            feel()
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
    }
}

fun suggestionText(s: Suggestion): String = when (s) {
    is Suggestion.TryNewGame -> "Try something new? ${s.game.title}: ${s.game.detail}"
    Suggestion.TryRepsChallenge -> "Want to add the reps challenge next time? Teal 2 means do it twice."
    is Suggestion.LighterGame -> "A lighter game next time? ${s.game.title} is a fine choice."
    Suggestion.RepsOff -> "Want to turn the reps challenge off next time? One rep per cue is a fine choice."
    is Suggestion.Step -> GentleSteps.words(s)
    Suggestion.None -> ""
}

fun acceptText(s: Suggestion): String = when (s) {
    is Suggestion.TryNewGame -> "Play ${s.game.title} next time"
    Suggestion.TryRepsChallenge -> "Add reps challenge next time"
    is Suggestion.LighterGame -> "Play ${s.game.title} next time"
    Suggestion.RepsOff -> "Turn reps challenge off"
    is Suggestion.Step -> GentleSteps.accept(s)
    Suggestion.None -> ""
}
