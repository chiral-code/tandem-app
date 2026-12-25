package app.tandem.ui.clinic

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.tandem.core.moves.Move
import app.tandem.core.program.ProgramCode
import app.tandem.core.program.ProgramLimits
import app.tandem.data.GameCode
import app.tandem.data.Program
import app.tandem.ui.components.Note
import app.tandem.ui.components.SecondaryButton
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** The limits of the program in use, so any control can stop at them and say why. */
val LocalLimits = compositionLocalOf { ProgramLimits.NONE }

/** Said wherever a program holds a choice back. */
@Composable
fun SetByProgram(what: String = "Set by your program.") {
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Note(what)
    }
}

/** Every limit, one plain line each. */
@Composable
fun LimitList(limits: ProgramLimits, moves: List<Move>) {
    val names = remember(moves) { moves.associate { it.id to it.name } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        limits.inWords(names::get).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}

/** Settings, "Programs and clinicians": what limits are on, a code of your own, and the way in for clinicians. */
@Composable
fun ProgramPanel(program: Program?, moves: List<Move>, onUse: (ProgramLimits) -> Unit, onClinic: () -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    if (program == null) {
        Note("No program. If a clinician gave you a program code, you can add it here. It sets limits like the most pairs or the least rest.")
    } else {
        Note("These limits are on. You can always do less, go slower, rest longer, sit down or stop.")
        LimitList(program.limits, moves)
        if (program.locked) SetByProgram("Set by a clinician on this device. Changing it needs their PIN.")
    }
    if (program?.locked != true) {
        SecondaryButton(if (program == null) "Add a program code" else "Use a different code", { adding = true })
        if (program != null) SecondaryButton("Remove this program", { onUse(ProgramLimits.NONE) })
    }
    SecondaryButton("For clinicians", onClinic)
    if (adding) AddCodeDialog(moves, onUse = { adding = false; onUse(it) }, onClose = { adding = false })
}

/** Paste or type a code, read what it does in plain words, then decide. */
@Composable
private fun AddCodeDialog(moves: List<Move>, onUse: (ProgramLimits) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val read = remember(text) { ProgramCode.decode(text) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (read == null) "Add a program code" else "This program sets") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (read == null) {
                    Note("Paste it, or type it. Spaces, dashes and small letters are all fine.")
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(4_000) },
                        label = { Text("Program code") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (GameCode.decode(text) != null) Note("That's a game code. Add it on the Games screen, with Add a game code.")
                    else if (text.isNotBlank()) Note("Not a whole code yet. It starts with TANDEM1. If it looks finished, check it for a missing or changed letter.")
                } else if (read.isOpen) {
                    Note("This code has no limits in it, so it would change nothing.")
                } else {
                    LimitList(read, moves)
                    Note("You can remove it any time.")
                }
            }
        },
        confirmButton = { if (read != null && !read.isOpen) TextButton(onClick = { onUse(read) }) { Text("Use this program") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Not now") } },
    )
}

/** A program as a code. */
@Composable
fun CodeView(limits: ProgramLimits) = CodePicture(
    code = remember(limits) { ProgramCode.encode(limits) },
    what = "program",
    holds = "The code holds the limits above and nothing else: no name, no profile code and no results.",
    whereToPaste = "Settings, Programs and clinicians, Add a program code",
)

/** A code as a QR picture and as text, to copy, share or read out. */
@Composable
fun CodePicture(
    code: String,
    what: String,
    holds: String,
    whereToPaste: String,
    /** What the picture holds, when a camera should open Tandem and not just show the code. */
    link: String? = null,
) {
    val qr = remember(code, link) { qrOf(link ?: code) }
    val context = LocalContext.current
    Note(holds)
    if (qr != null) {
        Canvas(
            Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(Color.White)
                .semantics { contentDescription = "QR picture of the $what code. The same code is written below." },
        ) {
            val cell = size.width / qr.width
            for (y in 0 until qr.height) for (x in 0 until qr.width) {
                // A hair wider than the cell, so no thin lines show between dark squares.
                if (qr[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
        Note(
            if (link != null) "Point another Android phone's camera at it, open the link it shows, and tap Open in Tandem. Or paste the code: $whereToPaste."
            else "Any phone's camera app can read it. Copy the text it shows, then paste it into Tandem: $whereToPaste.",
        )
    }
    SelectionContainer { Text(code, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)) }
    SecondaryButton("Copy the code", {
        val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip.setPrimaryClip(ClipData.newPlainText("Tandem $what code", code))
    })
    SecondaryButton("Share the code", {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code)
        context.startActivity(Intent.createChooser(send, "Share the $what code"))
    })
}

/** Null when a code is too long for one picture; the text still works. */
private fun qrOf(code: String): BitMatrix? = runCatching {
    QRCodeWriter().encode(
        code, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 4, EncodeHintType.QR_COMPACT to true),
    )
}.getOrNull()
