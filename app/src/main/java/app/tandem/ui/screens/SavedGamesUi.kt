package app.tandem.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.Move
import app.tandem.core.program.CodeText
import app.tandem.core.program.ProgramCode
import app.tandem.data.DesignedGame
import app.tandem.data.GameCode
import app.tandem.data.GameStory
import app.tandem.ui.clinic.CodePicture
import app.tandem.ui.clinic.LocalLimits
import app.tandem.ui.components.Note
import app.tandem.ui.components.MicButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.tandem.core.game.Face
import app.tandem.core.game.GameFormatter
import app.tandem.data.GameSetup
import app.tandem.data.SavedGame
import app.tandem.core.Letters
import app.tandem.data.SavedGames
import app.tandem.ui.components.FaceInk
import app.tandem.ui.components.KeyFace
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SoftCard
import app.tandem.ui.components.wideText

/** The game and how many pairs, on one line. */
fun GameSetup.summary(): String = "${game.title} \u00b7 $pairs pairs"

/** How many tiles show before "See all". */
private const val TILES = 6
private const val TILES_PER_ROW = 3

/** Saved games as pictures, one tap to play. Edit swaps them for a list with Rename and Delete. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedGamesSection(
    games: List<SavedGame>,
    colorBlind: Boolean,
    onPlay: (SavedGame) -> Unit,
    onRename: (id: Long, name: String) -> Unit,
    onDelete: (id: Long) -> Unit,
) {
    var sharing by rememberSaveable { mutableStateOf<Long?>(null) }
    var renaming by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Your saved games",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            LinkButton(if (editing) "Done" else "Edit", if (editing) "Done editing saved games" else "Edit saved games") { editing = !editing }
        }
        if (editing) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                games.forEach { g -> EditCard(g, colorBlind, onRename = { renaming = g.id }, onDelete = { deleting = g.id }, onShare = { sharing = g.id }) }
            }
        } else {
            val shown = if (all) games else games.take(TILES)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Wide words get wide tiles, so names break between words and not inside them.
                val perRow = if (wideText()) 1 else TILES_PER_ROW
                shown.chunked(perRow).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { g -> PlayTile(g, colorBlind, Modifier.weight(1f)) { onPlay(g) } }
                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (games.size > TILES) LinkButton(if (all) "Show fewer" else "See all ${games.size}") { all = !all }
        }
    }

    games.firstOrNull { it.id == sharing }?.let { g ->
        AlertDialog(
            onDismissRequest = { sharing = null },
            title = { Text(g.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (GameCode.leavesMovesBehind(g.setup)) Note("A move you wrote yourself stays on this phone. A gentle one goes along in its place.")
                    val code = remember(g) { GameCode.encode(DesignedGame(g.name, g.setup)) }
                    CodePicture(
                        code = code,
                        link = app.tandem.data.GameLink.forQr(code),
                        what = "game",
                        holds = "The code holds this game's name and setup, and nothing about you.",
                        whereToPaste = "Games, Add a game code",
                    )
                }
            },
            confirmButton = { TextButton(onClick = { sharing = null }) { Text("Close") } },
        )
    }

    games.firstOrNull { it.id == renaming }?.let { g ->
        var name by rememberSaveable(g.id) { mutableStateOf(g.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename this game") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = SavedGames.clip(it) },
                    label = { Text("Name") },
                    supportingText = { NameRoom(name, ifBlank = "It needs a name. Cancel keeps the old one.") },
                    trailingIcon = { MicButton(name, { name = SavedGames.clip(it) }, "Say a new name", replace = true) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { renaming = null; onRename(g.id, name) }) { Text("Save name") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }

    games.firstOrNull { it.id == deleting }?.let { g ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \u201c${g.name}\u201d?") },
            text = { Text("This removes the saved game. Your log and your current setup stay as they are.") },
            confirmButton = { TextButton(onClick = { deleting = null; onDelete(g.id) }) { Text("Delete game") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep it") } },
        )
    }
}

/** How long a name can be, said before anyone runs into it. */
@Composable
private fun NameRoom(name: String, ifBlank: String) {
    val letters = Letters.count(name)
    Text(
        when {
            name.isBlank() -> ifBlank
            letters >= SavedGames.NAME_MAX -> "That's the longest a name can be."
            else -> "$letters of ${SavedGames.NAME_MAX} letters"
        },
    )
}

@Composable
private fun LinkButton(text: String, spoken: String = text, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(vertical = 8.dp),
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken },
    ) {
        Text(text, color = MaterialTheme.colorScheme.onBackground, textDecoration = TextDecoration.Underline)
    }
}

/** A picture of the game with a small play mark, and its name underneath. The whole tile plays it. */
@Composable
private fun PlayTile(g: SavedGame, colorBlind: Boolean, modifier: Modifier, onPlay: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(role = Role.Button, onClickLabel = "play", onClick = onPlay)
            .semantics(mergeDescendants = true) { contentDescription = "Play ${g.name}. ${g.setup.summary().replace(" \u00b7 ", ", ")}" },
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(width = 85.dp, height = 81.dp)) {
            Surface(
                Modifier.size(76.dp),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surface,
                border = BorderStroke(1.dp, scheme.outline),
            ) { Box(contentAlignment = Alignment.Center) { GamePicture(g, colorBlind) } }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(28.dp)
                    .background(scheme.background, CircleShape)
                    .padding(2.dp)
                    .background(scheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp)) }
        }
        Text(
            g.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onBackground,
            maxLines = 4,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun GamePicture(g: SavedGame, colorBlind: Boolean) {
    val face = GameFormatter.icon(g.setup.game, g.setup.gameOptions, g.setup.cueLook)
    // The wide ones are drawn smaller so they stay inside the tile.
    val size = when (face) {
        is Face.InkWord -> 32.dp
        is Face.Swatch -> if (face.plain) 46.dp else 44.dp
        else -> 46.dp
    }
    KeyFace(face, colorBlind, size, FaceInk.card())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditCard(g: SavedGame, colorBlind: Boolean, onRename: () -> Unit, onDelete: () -> Unit, onShare: () -> Unit) {
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) { GamePicture(g, colorBlind) }
            Column(Modifier.weight(1f)) {
                Text(g.name, style = MaterialTheme.typography.titleMedium)
                Text(g.setup.summary(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Each button names its game for screen readers, since every card has the same two.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LinkButton("Rename", "Rename ${g.name}", onRename)
                    LinkButton("Share", "Share ${g.name} as a code", onShare)
                    LinkButton("Delete", "Delete ${g.name}", onDelete)
                }
            }
        }
    }
}

/** A game someone designed, on the webpage or another phone: paste its code, read what it is, then decide. */
@Composable
fun AddGameCode(moves: Map<String, Move>, saved: List<SavedGame>, onSave: (DesignedGame) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    LinkButton("Add a game code") { text = ""; open = true }
    if (!open) return
    val game = remember(text) { GameCode.decode(text) }
    val fresh = game?.newMoves(moves).orEmpty()
    val already = game?.takeIf { fresh.isEmpty() }?.on(moves)?.let { here -> saved.firstOrNull { it.setup.same(here) } }
    val programPicks = LocalLimits.current.moves != null
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(game?.name ?: "Add a game code") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (game == null) {
                    Note("For a game designed on the Tandem webpage or shared from another phone. Paste its link or code, or type the code. Spaces, dashes and small letters are all fine.")
                    OutlinedTextField(text, { text = it.take(CodeText.MAX_TEXT) }, label = { Text("Game code") }, maxLines = 5, modifier = Modifier.fillMaxWidth())
                    if (ProgramCode.decode(text) != null) Note("That's a program code. Add it in Settings, under Programs and clinicians.")
                    else if (text.isNotBlank()) Note("Not a whole code yet. It starts with TANDEMG1. If it looks finished, check it for a missing or changed letter.")
                } else {
                    val written = game.ownMoves
                    GameStory.tell(game.setup) { id -> (written[id] ?: moves[id])?.name }.forEach { Text(it.text, style = MaterialTheme.typography.bodyLarge) }
                    if (fresh.isNotEmpty() && !programPicks) WrittenForIt("Saving it also adds these to your own moves:", fresh)
                    if (already != null) Text(
                        "You already have this game. It's in your saved games as \u201c${already.name}\u201d.",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    ) else Note("It goes with your saved games. A foggy or low-energy day, or your program, may still make it gentler.")
                }
            }
        },
        confirmButton = { if (game != null && already == null) TextButton(onClick = { open = false; onSave(game) }) { Text("Save this game") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text(if (already != null) "Close" else "Not now") } },
    )
}

/** Exercises someone wrote for a game, with how to do each one. */
@Composable
internal fun WrittenForIt(intro: String, own: List<CustomMove>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(intro, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        own.forEach { Text("${it.name}: ${it.line}", style = MaterialTheme.typography.bodyLarge) }
        Note("Whoever made this game wrote them. Check new moves with your clinician.")
    }
}

/** Asked on the way to the check-in when the setup isn't saved yet. */
@Composable
fun SaveGamePrompt(defaultName: String, onSave: (String) -> Unit, onNotNow: () -> Unit) {
    var name by rememberSaveable(defaultName) { mutableStateOf(defaultName) }
    SoftCard {
        Text("Save this game for next time?", style = MaterialTheme.typography.titleMedium)
        Text(
            "Saved games keep the game, your pairs and the pace. Your check-in still fits each session to the day.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = SavedGames.clip(it) },
            label = { Text("Name") },
            supportingText = { NameRoom(name, ifBlank = "Left blank, it will be called \u201c$defaultName\u201d.") },
            trailingIcon = { MicButton(name, { name = SavedGames.clip(it) }, "Say a name", replace = true) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    PrimaryButton("Save", { onSave(name) })
    SecondaryButton("Not now", onNotNow)
}
