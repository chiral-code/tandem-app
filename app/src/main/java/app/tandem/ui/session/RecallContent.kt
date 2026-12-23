package app.tandem.ui.session

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandem.core.game.Recall
import app.tandem.core.game.RecallChoice
import app.tandem.ui.components.CueDisc
import app.tandem.ui.theme.Palette

/** The recall card as it stands: what has been picked so far, and the answer once it may be seen. */
data class RecallUi(
    val question: String,
    val choices: List<RecallChoice>,
    val picked: List<Int>,
    /** How many places there are to fill. */
    val places: Int,
    /** In order. Null until every place is filled or "Show me" is tapped. */
    val answer: List<Int>? = null,
    val listening: Boolean = false,
    /** One of the cues asked for was skipped, so the card says those are in the list too. */
    val includesSkipped: Boolean = false,
)

/**
 * "What were they, in order?" It waits as long as anyone needs. The answer is always one tap away,
 * nothing says right or wrong, and no number is ever shown.
 */
@Composable
internal fun RecallContent(
    card: RecallUi,
    where: String,
    colorBlind: Boolean,
    landscape: Boolean,
    stop: @Composable () -> Unit,
    onPick: (Int) -> Unit,
    onUndo: () -> Unit,
    onShow: () -> Unit,
    onContinue: () -> Unit,
) {
    val title: @Composable () -> Unit = {
        Text(
            if (card.answer == null) card.question else "Thanks. Here they are.",
            color = Palette.CueInk,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
    }
    val body: @Composable () -> Unit = {
        if (card.answer == null) {
            Places(card.choices, card.picked, card.places, colorBlind)
            Choices(card, colorBlind, onPick)
            Text(
                if (card.listening) "Tap them, or say them out loud." else "Tap them in order. Take your time.",
                color = Palette.MoonSoft,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Places(card.choices, card.answer, card.places, colorBlind)
        }
        if (card.includesSkipped) {
            Text(
                Recall.SKIPPED_NOTE,
                color = Palette.MoonSoft,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    val actions: @Composable () -> Unit = {
        if (card.answer == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)) {
                if (card.picked.isNotEmpty()) StageLink("Undo", onUndo)
                StageLink("Show me", onShow)
            }
        } else {
            StageButton("Continue", onContinue)
        }
    }
    if (!landscape) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopLine(where, trailing = "No rush")
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            ) {
                title()
                body()
            }
            actions()
            stop()
        }
    } else {
        TwoPanes(
            left = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) { body() }
            },
            right = {
                TopLine(where, trailing = "No rush")
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                ) { title() }
                actions()
                stop()
            },
        )
    }
}

/** The places to fill, in order, sized so up to seven fit side by side. */
@Composable
private fun Places(choices: List<RecallChoice>, filled: List<Int>, count: Int, colorBlind: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val gap = 6.dp
        val size = minOf((maxWidth - gap * (count - 1)) / count, 72.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(count) { i ->
                val choice = filled.getOrNull(i)?.let { id -> choices.firstOrNull { it.id == id } }
                Box(
                    Modifier
                        .size(size)
                        .border(2.dp, Palette.MoonSoft, CircleShape)
                        .semantics(mergeDescendants = true) { contentDescription = "Place ${i + 1}: ${choice?.words ?: "empty"}" },
                    contentAlignment = Alignment.Center,
                ) {
                    // An empty place stays blank: a number in it could be taken for part of the answer.
                    if (choice != null) CueDisc(choice.face, colorBlind, size)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(card: RecallUi, colorBlind: Boolean, onPick: (Int) -> Unit) {
    val size = if (card.choices.size <= 4) 76.dp else 60.dp
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        card.choices.forEach { c ->
            Box(
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "put it next") { onPick(c.id) }
                    .semantics(mergeDescendants = true) { contentDescription = c.words },
            ) { CueDisc(c.face, colorBlind, size, edge = Palette.MoonSoft) }
        }
    }
}
