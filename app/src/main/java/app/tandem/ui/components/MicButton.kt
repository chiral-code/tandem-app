package app.tandem.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.tandem.audio.Dictation

/**
 * A microphone at the end of a text box: tap, say it, and the words appear. While it listens the
 * microphone turns into a stop square and stays still. Speech is turned into text on the phone.
 */
@Composable
fun MicButton(
    text: String,
    onText: (String) -> Unit,
    /** What the box is for, for screen readers: "Say what to search for". */
    spoken: String,
    /** A search starts over; other boxes add to what is there. */
    replace: Boolean = false,
) {
    val context = LocalContext.current
    val dictation = remember { Dictation(context.applicationContext) }
    val now by rememberUpdatedState(text)
    val send by rememberUpdatedState(onText)
    var listening by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { dictation.stop() } }

    fun listen() {
        val before = now
        listening = true
        dictation.listen(
            onText = { heard -> send(Dictation.fill(before, heard, replace)) },
            onEnd = { end ->
                listening = false
                problem = when (end) {
                    Dictation.End.HEARD -> null
                    Dictation.End.NOTHING_HEARD -> "Nothing came through that time. Tap the microphone to try again, or type instead."
                    Dictation.End.NOT_ON_THIS_PHONE ->
                        "This phone can't turn speech into text by itself, and Tandem never sends sound anywhere else. " +
                            "The microphone on your keyboard may still work. It belongs to the keyboard's maker, so it may use the internet."
                }
            },
        )
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else problem = "Without the microphone permission, Tandem can't listen. You can allow it in your phone's settings for Tandem, or type instead."
    }

    IconButton(
        onClick = {
            when {
                listening -> { dictation.stop(); listening = false }
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
                else -> ask.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            if (listening) Icons.Outlined.Stop else Icons.Outlined.Mic,
            contentDescription = if (listening) "Listening. Tap to stop" else spoken,
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
    problem?.let { words ->
        AlertDialog(
            onDismissRequest = { problem = null },
            title = { Text("Voice to text") },
            text = { Text(words) },
            confirmButton = { TextButton(onClick = { problem = null }) { Text("OK") } },
        )
    }
}
