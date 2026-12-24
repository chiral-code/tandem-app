package app.tandem.ui.session

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandem.core.game.Game
import app.tandem.core.game.GameCueGenerator
import app.tandem.core.game.GameGroup
import app.tandem.core.game.PairLine
import app.tandem.core.game.Reps
import app.tandem.core.moves.ShownMove
import app.tandem.ui.components.CueDisc
import app.tandem.ui.theme.Palette

/** The exercise for a line of the pairs list. The hold cue has none: you stay still. */
private fun moveFor(ui: SessionUi, i: Int): ShownMove =
    if (ui.plan.game == Game.GO_HOLD && i == GameCueGenerator.holdSlot(ui.pairs.lines.size)) ShownMove.HOLD
    else ui.moves.getOrElse(i) { ShownMove("Your exercise", false, "", null) }

/**
 * Before the first cue: each cue as it will look, and the exercise that goes with it. The key's
 * name is not written, because its circle is right there. Screen readers say it.
 */
@Composable
internal fun PairsContent(
    ui: SessionUi,
    art: Map<String, ImageBitmap>,
    landscape: Boolean,
    note: @Composable () -> Unit,
    stop: @Composable () -> Unit,
    onStart: () -> Unit,
) {
    val round = "Round ${ui.state.round} of ${ui.plan.rounds}"
    val scroll = rememberScrollState()
    var viewport by remember { mutableIntStateOf(0) }
    // Where each pair's row ends in the list, to say how many are still below.
    val ends = remember { mutableStateMapOf<Int, Int>() }
    val slack = with(LocalDensity.current) { 24.dp.roundToPx() }
    val below by remember { derivedStateOf { ends.values.count { it - slack > scroll.value + viewport } } }

    val heading: @Composable () -> Unit = {
        Text(
            if (ui.plan.game == Game.COUNT_RECALL) "Here is your move" else "Here are your pairs",
            color = Palette.CueInk,
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
        // Spotting games are just what you see and what you do. The others have a rule worth a reminder.
        if (ui.plan.game.group != GameGroup.SPOTTING) {
            Text(
                ui.plan.game.detail,
                color = Palette.MoonSoft,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    val beat: @Composable () -> Unit = {
        ui.plan.beatSec?.let {
            Text(
                "A new cue every $it seconds. No need to tap.",
                color = Palette.CueInk, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    val list: @Composable () -> Unit = {
        if (ui.pairs.links.isNotEmpty()) Links(ui)
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            val label = MaterialTheme.typography.titleSmall
            Text(
                if (ui.pairs.links.isEmpty()) "When you see" else "It goes with",
                Modifier.width(124.dp), color = Palette.MoonSoft, style = label, textAlign = TextAlign.Center,
            )
            Text("You do", Modifier.weight(1f), color = Palette.MoonSoft, style = label, textAlign = TextAlign.Center)
        }
        ui.pairs.lines.forEachIndexed { i, line ->
            PairRow(
                line, moveFor(ui, i), art, ui.colorBlind,
                Modifier.onGloballyPositioned { ends[i] = it.positionInParent().y.toInt() + it.size.height },
            )
        }
        ui.pairs.note?.let {
            Text(it, color = Palette.MoonSoft, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
    val more: @Composable () -> Unit = {
        if (scroll.maxValue > slack) MoreBelow(below, ui.pairs.lines.size)
    }

    if (!landscape) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopLine(round, trailing = "Take your time")
            note()
            Column(
                Modifier.weight(1f).fillMaxWidth().onSizeChanged { viewport = it.height }.verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                heading()
                beat()
                list()
            }
            more()
            StageButton("Start", onStart)
            stop()
        }
    } else {
        // The pairs get the whole left side, where the cue will be, so there is room to see them.
        TwoPanes(
            left = {
                Column(
                    Modifier.weight(1f).fillMaxWidth().onSizeChanged { viewport = it.height }.verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { list() }
            },
            right = {
                TopLine(round, trailing = "Take your time")
                note()
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    heading()
                    beat()
                }
                more()
                StageButton("Start", onStart)
                stop()
            },
        )
    }
}

/** The cue on the left, just as it will look in the game. The exercise on the right. */
@Composable
private fun PairRow(line: PairLine, move: ShownMove, art: Map<String, ImageBitmap>, colorBlind: Boolean, modifier: Modifier) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(color = Palette.StageLine)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.width(124.dp).semantics { contentDescription = line.label }, contentAlignment = Alignment.Center) {
                CueDisc(line.face, colorBlind, 112.dp, edge = Palette.MoonSoft)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().heightIn(min = 128.dp), contentAlignment = Alignment.Center) {
                    val drawing = move.art?.let(art::get)
                    if (drawing != null) {
                        Image(drawing, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(109.dp))
                    } else {
                        Text(move.how, color = Palette.MoonSoft, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    }
                }
                MoveName(move, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/** Remember the Pair: which color belongs with which letter or shape, side by side. */
@Composable
private fun Links(ui: SessionUi) {
    Text("These go together", color = Palette.MoonSoft, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ui.pairs.links.forEach { link ->
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = link.label },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            ) {
                CueDisc(link.face, ui.colorBlind, 72.dp, edge = Palette.MoonSoft)
                Icon(Icons.Outlined.Link, contentDescription = null, tint = Palette.MoonSoft)
                link.partner?.let { CueDisc(it, ui.colorBlind, 72.dp, edge = Palette.MoonSoft) }
            }
        }
    }
}

/** Says when pairs are out of view. Start always works, whether or not they have been seen. */
@Composable
private fun MoreBelow(below: Int, total: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(if (below > 0) "$below more below" else if (total == 1) "That\u2019s the move" else "That\u2019s all $total", color = Palette.CueInk, style = MaterialTheme.typography.titleSmall)
        if (below > 0) Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = Palette.CueInk)
    }
}

/** A short reminder of the pairs while resting: small circles and the exercise names. */
@Composable
internal fun PairsReminder(ui: SessionUi) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Palette.StageLine, MaterialTheme.shapes.large)
            .background(Palette.StageCard, MaterialTheme.shapes.large)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Your pairs", color = Palette.CueInk, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        ui.pairs.links.forEach { link ->
            Row(
                Modifier.semantics(mergeDescendants = true) { contentDescription = link.label },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CueDisc(link.face, ui.colorBlind, 40.dp, edge = Palette.MoonSoft)
                Icon(Icons.Outlined.Link, contentDescription = null, tint = Palette.MoonSoft)
                link.partner?.let { CueDisc(it, ui.colorBlind, 40.dp, edge = Palette.MoonSoft) }
            }
        }
        if (ui.pairs.links.isNotEmpty()) HorizontalDivider(color = Palette.StageLine)
        ui.pairs.lines.forEachIndexed { i, line ->
            val move = moveFor(ui, i)
            Row(
                Modifier.semantics(mergeDescendants = true) { },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.semantics { contentDescription = line.label }) { CueDisc(line.face, ui.colorBlind, 48.dp, edge = Palette.MoonSoft) }
                Column(Modifier.weight(1f)) {
                    Text(if (move.seated) "${move.name}, seated" else move.name, color = Palette.CueInk, style = MaterialTheme.typography.bodyLarge)
                    if (move.reps > 1) Text(Reps.words(move.reps), color = Palette.MoonSoft, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
