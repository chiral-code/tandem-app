package app.tandem.ui.screens

import app.tandem.ui.components.MicButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Position
import app.tandem.core.moves.Move
import app.tandem.data.Settings
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton

/** The exercise name for a slot, in its seated form when seated. */
fun moveNameFor(move: Move?, position: Position): String = when {
    move == null -> "Pick a move"
    position == Position.SEATED -> move.seatedOption.removePrefix("Seated: ").removePrefix("In a chair: ")
        .trimEnd('.').replaceFirstChar { it.uppercase() }
    else -> move.name
}

/** Game Room needs named spots, unless seated, where the spots become reaches. */
fun Settings.readyToPlay(): Boolean =
    game != Game.GAME_ROOM || position == Position.SEATED || gameOptions.namedSpots.size >= GameOptions.SPOTS.first

/** Two to four named spots for Game Room. */
@Composable
internal fun SpotsEditor(spots: List<String>, onChange: (List<String>) -> Unit) {
    // The typed text lives here and is saved in the background. Reading it back from
    // saved settings on every key would drop letters while a save is still on its way.
    var shown by rememberSaveable {
        mutableStateOf(if (spots.size < GameOptions.SPOTS.first) spots + List(GameOptions.SPOTS.first - spots.size) { "" } else spots)
    }
    fun update(next: List<String>) {
        shown = next
        onChange(next)
    }
    val examples = listOf("Window", "Couch", "Door", "Table")
    shown.forEachIndexed { i, name ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = name,
                onValueChange = { v ->
                    val next = shown.toMutableList()
                    next[i] = app.tandem.core.Letters.first(v, GameOptions.SPOT_NAME_MAX)
                    update(next)
                },
                label = { Text("Spot ${i + 1}") },
                trailingIcon = {
                    MicButton(name, { v -> update(shown.toMutableList().also { it[i] = app.tandem.core.Letters.first(v, GameOptions.SPOT_NAME_MAX) }) }, "Say the name of spot ${i + 1}", replace = true)
                },
                placeholder = { Text("For example, ${examples[i].lowercase()}") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f),
            )
            if (shown.size > GameOptions.SPOTS.first) {
                IconButton(onClick = { update(shown.filterIndexed { j, _ -> j != i }) }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Remove spot ${i + 1}")
                }
            }
        }
    }
    if (shown.size < GameOptions.SPOTS.last) {
        TextButton(onClick = { update(shown + "") }) { Text("Add a spot") }
    }
}

/** Before Game Room on the move: a quick look around. Every box must be ticked. */
@Composable
fun ClearPathScreen(onContinue: () -> Unit, onSeated: () -> Unit, onBack: () -> Unit) {
    val checks = listOf(
        "The path between spots is clear: no rugs, cords or clutter",
        "There's enough light to see the floor",
        "All the spots are on one floor, with no stairs",
        "There's something sturdy to hold near each spot",
    )
    var ticked by rememberSaveable { mutableStateOf(List(checks.size) { false }) }
    Page(
        title = "Before Game Room",
        subtitle = "A quick look around keeps moving between spots safe.",
        onBack = onBack,
        bottom = {
            PrimaryButton("All clear, continue", onContinue, enabled = ticked.all { it })
            SecondaryButton("Play seated today instead", onSeated)
        },
    ) {
        checks.forEachIndexed { i, text ->
            CheckRow(text, ticked[i]) { on -> ticked = ticked.toMutableList().also { it[i] = on } }
        }
        Note("Stop any time. If you feel dizzy or unsteady, sit down and rest. Rest is never counted against you.")
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .semantics { stateDescription = if (checked) "Checked" else "Not checked" },
        shape = MaterialTheme.shapes.large,
        color = if (checked) scheme.primaryContainer else scheme.surface,
        border = BorderStroke(if (checked) 3.dp else 1.dp, if (checked) scheme.primary else scheme.outline),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            app.tandem.ui.components.SelectMark(checked)
        }
    }
}
