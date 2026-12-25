package app.tandem.ui.screens

import app.tandem.ui.components.MicButton
import androidx.compose.ui.semantics.contentDescription
import app.tandem.core.game.Face
import app.tandem.ui.components.KeyFace
import app.tandem.ui.components.FaceInk
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.CustomMoves
import app.tandem.core.moves.Effort
import app.tandem.core.moves.Equipment
import app.tandem.core.moves.LevelDefaults
import app.tandem.core.moves.LevelOptions
import app.tandem.core.moves.Move
import app.tandem.core.moves.MoveAbility
import app.tandem.core.moves.MoveFit
import app.tandem.core.moves.MoveFilter
import app.tandem.core.moves.MoveLevel
import app.tandem.core.moves.MoveSource
import app.tandem.ui.components.MoveArt
import app.tandem.ui.clinic.LocalLimits
import app.tandem.ui.clinic.SetByProgram
import app.tandem.ui.components.Note
import app.tandem.ui.theme.LocalCardTints

/**
 * The move library. With [pickFor] set, tapping a move offers to use it for that key.
 * The level filter starts at the person's own level; Gentle bodyweight by default.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    moves: List<Move>,
    startLevel: MoveLevel,
    levelOptions: Map<MoveLevel, LevelOptions>,
    /** "How do you move best?" answers; when set, a chip (on to start) keeps to moves that fit. */
    abilities: Set<MoveAbility>,
    /** The key being given an exercise, such as "Teal circle". */
    pickFor: String?,
    /** That key's picture. It is shown in place of its name, which screen readers still say. */
    pickFace: Face? = null,
    colorBlind: Boolean = false,
    onPick: (Move) -> Unit,
    onBack: (() -> Unit)?,
    /** Their own moves: add and delete. Null hides the buttons. */
    onAddMove: ((CustomMove) -> Unit)? = null,
    onDeleteMove: ((Long) -> Unit)? = null,
) {
    var level by rememberSaveable { mutableStateOf(startLevel) }
    val options = levelOptions[level] ?: LevelDefaults.forLevel(level)
    var seated by rememberSaveable { mutableStateOf((levelOptions[startLevel] ?: LevelDefaults.forLevel(startLevel)).showSeated) }
    var kit by rememberSaveable { mutableStateOf((levelOptions[startLevel] ?: LevelDefaults.forLevel(startLevel)).equipment) }
    var query by rememberSaveable { mutableStateOf("") }
    val canMatch = MoveFit.active(abilities)
    var matchOnly by rememberSaveable { mutableStateOf(true) }
    var open by remember { mutableStateOf<Move?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Move?>(null) }

    // Each level's own "More options" (jumping, library scope) shape what it shows.
    // When a program lists the exercises, that list is what counts, whatever the level.
    val listed = pickFor != null && LocalLimits.current.moves != null
    val shown = moves.filter { listed || MoveFilter.allows(it, level, options.copy(equipment = kit)) }
        .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        .filter { !canMatch || !matchOnly || MoveFit.fits(it, abilities) }
    val own = shown.filter { it.source == MoveSource.CUSTOM }
    val rehab = shown.filter { it.source == MoveSource.TANDEM }
    val more = shown.filter { it.source == MoveSource.FREE_EXERCISE_DB }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                }
                if (pickFor != null && pickFace != null) {
                    FlowRow(
                        Modifier.semantics(mergeDescendants = true) { heading(); contentDescription = "Pick a move for $pickFor" },
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Pick a move for", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.CenterVertically))
                        KeyFace(pickFace, colorBlind, 44.dp, FaceInk.card())
                    }
                } else Text(
                    "Moves",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                if (pickFor != null && LocalLimits.current.moves != null) SetByProgram("Your program has these exercises.")
                // A program's own list isn't filtered, so there is nothing more to say about it.
                Note((if (listed) "" else MoveFilter.inWords(level, options.copy(equipment = kit)) + " ") + "Every move has a seated option.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoveLevel.entries.forEach { l ->
                        FilterChip(
                            selected = level == l,
                            onClick = { level = l },
                            label = { Text(l.title) },
                            leadingIcon = if (level == l) {
                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                        )
                    }
                    FilterChip(
                        selected = seated,
                        onClick = { seated = !seated },
                        label = { Text("Show seated versions") },
                        leadingIcon = { Icon(if (seated) Icons.Outlined.Check else Icons.Outlined.Chair, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    if (canMatch) {
                        FilterChip(
                            selected = matchOnly,
                            onClick = { matchOnly = !matchOnly },
                            label = { Text(if (matchOnly) "Matches how you move" else "Showing every move") },
                            leadingIcon = if (matchOnly) {
                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Equipment.entries.forEach { e ->
                        FilterChip(
                            selected = kit == e,
                            onClick = { kit = e },
                            label = { Text(e.title) },
                            leadingIcon = if (kit == e) {
                                { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                        )
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search moves") },
                    trailingIcon = { MicButton(query, { query = it }, "Say what to search for", replace = true) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (own.isNotEmpty() || onAddMove != null) {
            item { Header("Your moves") }
            items(own, key = { it.id }) { m -> MoveRow(m, seated) { open = m } }
            if (onAddMove != null) item { TextButton(onClick = { adding = true }) { Text("Add a move of your own") } }
        }
        if (rehab.isNotEmpty()) {
            item { Header("Tandem rehab set") }
            items(rehab, key = { it.id }) { m -> MoveRow(m, seated) { open = m } }
        }
        if (more.isNotEmpty()) {
            item { Header(if (kit == Equipment.NONE) "More bodyweight moves" else "More moves") }
            item { Note("From free-exercise-db (The Unlicense). Written for gym training, not yet reviewed for rehab: check with your clinician.") }
            items(more, key = { it.id }) { m -> MoveRow(m, seated) { open = m } }
        }
        if (shown.isEmpty()) {
            item { Note(if (canMatch && matchOnly) "No moves match. Try another level or search, or turn off Matches how you move." else "No moves match. Try another level or search.") }
        }
    }

    open?.let { m ->
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(m.name) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    m.art?.let { path ->
                        MoveArt(
                            path,
                            description = "Drawing of ${m.name}: start position, then end position",
                            maxWidthPx = 900,
                            modifier = Modifier.fillMaxWidth().height(170.dp),
                        )
                    }
                    Text(m.line, style = MaterialTheme.typography.bodyLarge)
                    Text("${m.position} · ${m.effort.word}", style = MaterialTheme.typography.bodyMedium)
                    Text("Seated option", style = MaterialTheme.typography.titleSmall)
                    m.seatedArt?.let { path ->
                        MoveArt(
                            path,
                            description = "Drawing of ${m.name}, seated: start position, then end position",
                            maxWidthPx = 900,
                            modifier = Modifier.fillMaxWidth().height(170.dp),
                        )
                    }
                    Text(m.seatedOption, style = MaterialTheme.typography.bodyMedium)
                    if (m.instructions.size > 1) {
                        Text("Steps", style = MaterialTheme.typography.titleSmall)
                        m.instructions.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyMedium) }
                    }
                    m.clinicianNote?.let {
                        Text("For your clinician", style = MaterialTheme.typography.titleSmall)
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(m.source.credit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (m.source == MoveSource.CUSTOM && onDeleteMove != null) {
                        TextButton(onClick = { open = null; deleting = m }) { Text("Delete this move") }
                    }
                }
            },
            confirmButton = {
                if (pickFor != null) {
                    TextButton(onClick = { open = null; onPick(m) }) {
                        if (pickFace == null) Text("Use for $pickFor") else Row(
                            Modifier.semantics(mergeDescendants = true) { contentDescription = "Use for $pickFor" },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Use for")
                            KeyFace(pickFace, colorBlind, 32.dp, FaceInk.card())
                        }
                    }
                } else {
                    TextButton(onClick = { open = null }) { Text("Close") }
                }
            },
            dismissButton = if (pickFor != null) {
                { TextButton(onClick = { open = null }) { Text("Close") } }
            } else null,
        )
    }

    if (adding && onAddMove != null) AddMoveDialog(onAddMove) { adding = false }

    deleting?.let { m ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \u201c${m.name}\u201d?") },
            text = { Text("This removes the move from your list. Any key using it goes back to its starting move.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    m.id.removePrefix(CustomMoves.PREFIX).toLongOrNull()?.let { onDeleteMove?.invoke(it) }
                }) { Text("Delete move") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep it") } },
        )
    }
}

/** Write a move: a name, one line, standing or seated, effort, and an optional seated way. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddMoveDialog(onAdd: (CustomMove) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var line by rememberSaveable { mutableStateOf("") }
    var seatedMove by rememberSaveable { mutableStateOf(false) }
    var effort by rememberSaveable { mutableStateOf(Effort.LOWER) }
    var seatedLine by rememberSaveable { mutableStateOf("") }
    val ok = name.isNotBlank() && line.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a move of your own") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = app.tandem.core.Letters.first(it, CustomMoves.NAME_MAX) }, label = { Text("Name") }, singleLine = true, trailingIcon = { MicButton(name, { name = app.tandem.core.Letters.first(it, CustomMoves.NAME_MAX) }, "Say the name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(line, { line = app.tandem.core.Letters.first(it, CustomMoves.LINE_MAX) }, label = { Text("How to do it, in one line") }, trailingIcon = { MicButton(line, { line = app.tandem.core.Letters.first(it, CustomMoves.LINE_MAX) }, "Say how to do it") }, modifier = Modifier.fillMaxWidth())
                Text("Done", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "Standing", true to "Seated").forEach { (v, label) ->
                        FilterChip(seatedMove == v, { seatedMove = v }, label = { Text(label) }, leadingIcon = if (seatedMove == v) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null)
                    }
                }
                Text("Effort", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Effort.entries.forEach { e ->
                        FilterChip(effort == e, { effort = e }, label = { Text(e.word) }, leadingIcon = if (effort == e) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null)
                    }
                }
                OutlinedTextField(
                    seatedLine, { seatedLine = app.tandem.core.Letters.first(it, CustomMoves.LINE_MAX) },
                    label = { Text("Seated way (optional)") },
                    placeholder = { Text(CustomMoves.defaultSeatedLine(seatedMove)) },
                    trailingIcon = { MicButton(seatedLine, { seatedLine = app.tandem.core.Letters.first(it, CustomMoves.LINE_MAX) }, "Say the seated way") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Note("Every move has a seated way. Left blank, it reads: ${CustomMoves.defaultSeatedLine(seatedMove)}")
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(CustomMove(0, name, line, seatedMove, effort, seatedLine)); onDismiss() }, enabled = ok) { Text("Add move") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(top = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun MoveRow(m: Move, seated: Boolean, onClick: () -> Unit) {
    val tints = LocalCardTints.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // A still drawing when the move has one (the seated one when training seated);
            // otherwise a line icon on a soft tile. Never animated.
            val pic = if (seated) m.seatedArt ?: m.art else m.art
            if (pic != null) {
                MoveArt(
                    pic,
                    description = if (pic == m.seatedArt) "Drawing of ${m.name}, seated" else "Drawing of ${m.name}",
                    maxWidthPx = 320,
                    modifier = Modifier.width(96.dp).height(64.dp),
                )
            } else Box(
                Modifier
                    .size(56.dp)
                    .background(if (m.source == MoveSource.TANDEM) tints.sage else tints.periwinkle, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (seated) Icons.Outlined.Chair else Icons.Outlined.Accessibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(m.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (seated) m.seatedOption else "${m.position} · ${m.effort.word}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        }
    }
}
