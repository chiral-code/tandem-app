package app.tandem.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandem.core.Letters
import app.tandem.core.log.Activities
import app.tandem.core.log.ActivityRecord
import app.tandem.core.session.Rating
import app.tandem.ui.components.ChoiceCard
import app.tandem.ui.components.MicButton
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SectionTitle
import java.time.LocalDate

/** Notes something active done away from the games, or changes one already noted. Only the first answer is needed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityScreen(
    /** The one being changed, or null for a new one. */
    existing: ActivityRecord?,
    /** Everything added before, for the quick picks. */
    past: List<ActivityRecord>,
    onSave: (ActivityRecord) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit,
) {
    var what by rememberSaveable { mutableStateOf(existing?.what.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: LocalDate.now().toString()) }
    var minutes by rememberSaveable { mutableStateOf(existing?.minutes) }
    var rating by rememberSaveable { mutableStateOf(existing?.rating) }
    var askDelete by rememberSaveable { mutableStateOf(false) }
    // A second quick tap must not save it twice or go back twice.
    var left by remember { mutableStateOf(false) }
    fun leave(first: () -> Unit) {
        if (left) return
        left = true
        first()
        onBack()
    }
    val today = LocalDate.now()
    val day = LocalDate.parse(date)
    val ideas = remember(past) { Activities.ideas(past) }

    Page(
        title = if (existing == null) "Add an activity" else "Change this activity",
        subtitle = "Gardening, a roll or walk, housework: anything that got you moving.",
        onBack = onBack,
        bottomLine = true,
        bottom = {
            PrimaryButton(if (existing == null) "Add to my log" else "Save changes", {
                leave {
                    onSave(ActivityRecord(existing?.id ?: 0, date, what, minutes, rating, existing?.savedAtMillis ?: System.currentTimeMillis()))
                }
            }, enabled = what.isNotBlank())
        },
    ) {
        SectionTitle("What did you do?")
        OutlinedTextField(
            what, { what = Letters.first(it, Activities.WHAT_MAX) },
            label = { Text("Activity") },
            singleLine = true,
            trailingIcon = { MicButton(what, { what = Letters.first(it, Activities.WHAT_MAX) }, "Say what you did") },
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ideas.forEach { idea ->
                val picked = what.trim().equals(idea, ignoreCase = true)
                FilterChip(picked, { what = if (picked) "" else idea }, label = { Text(idea) }, leadingIcon = if (picked) {
                    { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else null)
            }
        }

        SectionTitle("Which day?")
        Stepper(
            Activities.dayWords(day, today),
            Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "The day before", { date = day.minusDays(1).toString() }, true,
            Icons.AutoMirrored.Outlined.KeyboardArrowRight, "The day after", { date = day.plusDays(1).toString() }, day.isBefore(today),
        )

        SectionTitle("About how long? (optional)")
        Stepper(
            Activities.minuteWords(minutes),
            Icons.Outlined.Remove, "Less time", { minutes = Activities.less(minutes) }, minutes != null,
            Icons.Outlined.Add, "More time", { minutes = Activities.more(minutes) }, (minutes ?: 0) < Activities.MOST_MINUTES,
        )

        SectionTitle("How did that feel? (optional)")
        Rating.entries.forEach { r ->
            ChoiceCard(r.word, rating == r, { rating = if (rating == r) null else r })
        }

        Note("Kept only on this phone. If you share a PDF with your care team, your words go in it, so it's best to leave out names.")
        if (existing != null) SecondaryButton("Delete this activity", { askDelete = true })
    }

    if (askDelete && existing != null) AlertDialog(
        onDismissRequest = { askDelete = false },
        title = { Text("Delete \u201c${existing.what}\u201d?") },
        text = { Text("This removes it from your log. It can't be undone.") },
        confirmButton = { TextButton(onClick = { leave { onDelete(existing.id) } }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Keep it") } },
    )
}

/** Words between two buttons. The words are read aloud when they change. */
@Composable
private fun Stepper(
    words: String,
    less: ImageVector, lessWords: String, onLess: () -> Unit, canLess: Boolean,
    more: ImageVector, moreWords: String, onMore: () -> Unit, canMore: Boolean,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedIconButton(onLess, Modifier.size(52.dp), enabled = canLess) { Icon(less, contentDescription = lessWords) }
        Text(
            words,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedIconButton(onMore, Modifier.size(52.dp), enabled = canMore) { Icon(more, contentDescription = moreWords) }
    }
}
