package app.tandem.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandem.core.moves.LevelDefaults
import app.tandem.core.moves.LevelOptions
import app.tandem.core.moves.Equipment
import app.tandem.core.moves.LibraryScope
import app.tandem.core.moves.Move
import app.tandem.core.moves.MoveFilter
import app.tandem.core.moves.MoveLevel
import app.tandem.core.moves.Stance
import app.tandem.data.Settings
import app.tandem.ui.components.ChoiceCard
import app.tandem.ui.components.Note
import app.tandem.ui.components.SelectMark
import app.tandem.ui.components.SwitchRow

/** The four starting levels, each with its own "More options". Used in setup and in Settings. */
@Composable
fun MoveLevelChoices(settings: Settings, moves: List<Move>, onChange: ((Settings) -> Settings) -> Unit) {
    MoveLevel.entries.forEach { level ->
        LevelCard(
            level = level,
            options = settings.levelOptions[level] ?: LevelDefaults.forLevel(level),
            selected = settings.moveLevel == level,
            moves = moves,
            onSelect = { onChange { it.withLevel(level) } },
            onOptions = { o -> onChange { it.withOptions(level, o) } },
        )
    }
    Note("The app may suggest a next level when you're ready. It never moves you up or changes these options on its own.")
}

/**
 * One level: tap the top to choose it, open "More options" to fine-tune it.
 * Opening is instant, with no animation, and the state is written out in words.
 */
@Composable
private fun LevelCard(
    level: MoveLevel,
    options: LevelOptions,
    selected: Boolean,
    moves: List<Move>,
    onSelect: () -> Unit,
    onOptions: (LevelOptions) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var expanded by rememberSaveable(level.name) { mutableStateOf(false) }
    val customized = LevelDefaults.isCustomized(level, options)
    val count = remember(moves, level, options) { MoveFilter.count(moves, level, options) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (selected) scheme.primaryContainer else scheme.surface,
        contentColor = scheme.onSurface,
        border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) scheme.primary else scheme.outline),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                    .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(level.title, style = MaterialTheme.typography.titleMedium)
                    Text(summary(options, count), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    if (customized) CustomizedTag()
                }
                SelectMark(selected)
            }
            HorizontalDivider(color = scheme.outline)
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics {
                        stateDescription = if (expanded) "Open" else "Closed"
                        contentDescription = (if (expanded) "Fewer options for " else "More options for ") + level.title
                    },
            ) {
                Text(if (expanded) "Fewer options" else "More options", style = MaterialTheme.typography.labelLarge)
                Icon(
                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            if (expanded) {
                OptionsPanel(level, options, customized, moves, onOptions)
            }
        }
    }
}

/** One plain line that says what the level does right now, custom or not. The count tells Intermediate from Expert. */
private fun summary(o: LevelOptions, count: Int): String {
    val jumps = if (o.jumping) "jumping allowed" else "no jumping"
    val stance = when (o.stance) {
        Stance.ON_THE_MOVE -> "roll or walk"
        Stance.SEATED -> "seated"
        Stance.BOTH -> "roll, walk or seated"
    }
    val kit = when (o.equipment) {
        Equipment.NONE -> "no equipment"
        Equipment.HOME -> "home equipment"
        Equipment.GYM -> "gym equipment"
    }
    val line = "$stance, $jumps, $kit".replaceFirstChar { it.uppercase() }
    return if (count > 0) "$line. $count moves" else line // none yet while the moves are being read
}

@Composable
private fun CustomizedTag() {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
            Text("Customized", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionsPanel(
    level: MoveLevel,
    o: LevelOptions,
    customized: Boolean,
    moves: List<Move>,
    onOptions: (LevelOptions) -> Unit,
) {
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Seated or on the move
        OptionHeading("How you move")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Stance.entries.forEach { s -> Chip(s.title, o.stance == s) { onOptions(o.copy(stance = s)) } }
        }
        Note(o.stance.detail)

        // Jumping
        SwitchRow(
            "Jumping moves",
            o.jumping,
            { on -> onOptions(o.copy(jumping = on)) },
            detail = if (o.jumping) "Jump in and jump out can be picked for a box." else "Jumps swap to step in and step out.",
        )

        // Equipment
        OptionHeading("Equipment")
        Equipment.entries.forEach { kit ->
            val count = MoveFilter.count(moves, level, o.copy(equipment = kit))
            ChoiceCard(
                title = kit.title,
                selected = o.equipment == kit,
                onClick = { onOptions(o.copy(equipment = kit)) },
                detail = "${kit.detail}. $count moves",
            )
        }

        // Library
        OptionHeading("Move library")
        LibraryScope.entries.forEach { scope ->
            val count = MoveFilter.count(moves, level, o.copy(library = scope))
            ChoiceCard(
                title = scope.title,
                selected = o.library == scope,
                onClick = { onOptions(o.copy(library = scope)) },
                detail = "${scope.detail}. $count moves",
            )
        }

        if (customized) {
            TextButton(onClick = { onOptions(LevelDefaults.forLevel(level)) }) {
                Text("Back to this level's defaults", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun OptionHeading(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
}

/** A choice chip whose selection shows as a check mark and is read out, not color alone. */
@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else null,
        modifier = Modifier.semantics { stateDescription = if (selected) "Selected" else "Not selected" },
    )
}
