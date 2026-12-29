package app.tandem.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.tandem.core.checkin.DayShape
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.session.AdjustedPlan
import app.tandem.ui.components.ChoiceCard
import app.tandem.ui.components.DayGlyph
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SectionTitle
import app.tandem.ui.components.SoftCard
import app.tandem.ui.components.SwitchRow
import app.tandem.ui.theme.Palette

@Composable
fun CheckInScreen(onContinue: (Energy?, Fog?) -> Unit, onBack: () -> Unit) {
    var energy by rememberSaveable { mutableStateOf<Energy?>(null) }
    var fog by rememberSaveable { mutableStateOf<Fog?>(null) }
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    Page(
        title = "Quick check-in",
        subtitle = "Two taps. There are no wrong answers, and skipping is fine.",
        onBack = onBack,
        bottom = {
            PrimaryButton("Continue", { onContinue(energy, fog) })
            SecondaryButton("Skip today", { onContinue(null, null) })
        },
    ) {
        SectionTitle("Energy today")
        Energy.entries.forEach { e ->
            ChoiceCard(
                title = e.word,
                selected = energy == e,
                onClick = { energy = if (energy == e) null else e },
                leading = { DayGlyph(e.shape, energyFill(e), outline, size = 24.dp) },
            )
        }
        SectionTitle("Brain fog today")
        Fog.entries.forEach { f ->
            ChoiceCard(
                title = f.word,
                selected = fog == f,
                onClick = { fog = if (fog == f) null else f },
                leading = {
                    DayGlyph(
                        if (f == Fog.CLEAR) DayShape.CIRCLE else DayShape.DIAMOND,
                        if (f == Fog.CLEAR) Color.Transparent else Palette.Lavender.copy(alpha = if (f == Fog.FOGGY) 1f else 0.45f),
                        outline,
                        size = 24.dp,
                    )
                },
            )
        }
        Note("Low energy or fog never counts against you. The session adjusts to fit the day.")
    }
}

fun energyFill(e: Energy): Color = when (e) {
    Energy.GOOD -> Palette.Sage
    Energy.SOME -> Palette.Periwinkle
    Energy.LOW -> Palette.Butter
}

@Composable
fun AdjustedScreen(
    today: AdjustedPlan,
    onStart: (useUsual: Boolean, addReps: Boolean, lighterGame: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var useUsual by rememberSaveable { mutableStateOf(false) }
    var addReps by rememberSaveable { mutableStateOf(false) }
    var lighter by rememberSaveable { mutableStateOf(false) }
    val gentler = today.changes.isNotEmpty()
    Page(
        title = if (gentler) "Adjusted for today" else "Feeling sharp today",
        subtitle = if (gentler) "Today's session is gentler to fit how you feel." else "Your usual session is ready.",
        onBack = onBack,
        bottom = { PrimaryButton("Start session", { onStart(useUsual, addReps, lighter) }) },
    ) {
        if (gentler) {
            today.changes.forEach { c ->
                SoftCard {
                    Text(c.knob, style = MaterialTheme.typography.titleMedium)
                    Text(c.today, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SwitchRow(
                "Use my usual settings instead",
                useUsual,
                { useUsual = it },
                detail = "You can change any of this. Nothing here counts against you.",
            )
        }
        today.lighterGame?.let { g ->
            SwitchRow(
                "A lighter game today? Play ${g.title}",
                lighter,
                { lighter = it },
                detail = "Only if you'd like. Your usual game stays as it is.",
            )
        }
        if (today.offerMoreChallenge && !today.plan.repsChallenge) {
            SwitchRow(
                "Add the reps challenge today",
                addReps,
                { addReps = it },
                detail = "Only if you'd like a little more. Purple 2 means do it twice.",
            )
        }
    }
}
