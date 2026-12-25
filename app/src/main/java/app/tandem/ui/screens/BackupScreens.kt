package app.tandem.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tandem.BuildConfig
import app.tandem.core.backup.CopyPassword
import app.tandem.data.Backup
import app.tandem.ui.BackupViewModel
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.PlainSwitchRow
import app.tandem.ui.components.PrimaryButton
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SoftCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What Settings says about copies, with the way to each. */
@Composable
fun BackupPanel(onSave: () -> Unit, onBringBack: () -> Unit) {
    Note("Deleting Tandem deletes your log. A saved copy lets you bring everything back, here or on another phone.")
    SecondaryButton("Save a copy", onSave)
    SecondaryButton("Bring back a copy", onBringBack)
}

@Composable
fun SaveCopyScreen(vm: BackupViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream"), vm::saveTo)
    // Plain remember: a password is never written to the phone's saved state.
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    KeepOutOfRecents()

    ui.saved?.let { b ->
        Page(title = "Your copy is saved", onBack = onBack, bottom = { PrimaryButton("Done", onBack) }) {
            Said("Tandem opened it again to check, and everything is there.")
            CopyCard(b)
            Note("Keep the password somewhere safe. The copy won't change as you use Tandem, so save a new one when you want one.")
        }
        return
    }
    Page(
        title = "Save a copy",
        subtitle = "One locked file with your log, settings, saved games and your own moves.",
        onBack = onBack,
        bottom = {
            PrimaryButton(if (ui.busy) "One moment" else "Choose where to save it", {
                val problem = CopyPassword.problem(password, again)
                if (problem != null) vm.say(problem) else {
                    vm.usePassword(password)
                    runCatching { picker.launch("tandem-${LocalDate.now()}.tandem") }
                        .onFailure { vm.say("This phone has no file picker to save with.") }
                }
            }, enabled = !ui.busy)
        },
    ) {
        PasswordField(password, "New password, 8 or more", show) { password = it }
        PasswordField(again, "The same password again", show) { again = it }
        PlainSwitchRow("Show the password", show, { show = it })
        ui.message?.let { Said(it) }
        Note("Write the password down. Nobody can open the copy without it, and it can't be reset.")
        Note("The file goes only where you put it. A folder that syncs online, such as a cloud drive, would send the locked file there.")
    }
}

@Composable
fun BringBackScreen(vm: BackupViewModel, onDone: () -> Unit, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), vm::pick)
    val choose = {
        // Any type: file managers rarely know what a .tandem file is.
        runCatching { picker.launch(arrayOf("*/*")) }.onFailure { vm.say("This phone has no file picker to open with.") }
        Unit
    }
    var password by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    KeepOutOfRecents()

    val opened = ui.opened
    when {
        ui.broughtBack -> {
            // Going back would land on a page about data that is no longer here.
            androidx.activity.compose.BackHandler(onBack = onDone)
            Page(title = "Everything is back", bottom = { PrimaryButton("Continue", onDone) }) {
                Said("Your log and settings are in place.")
                opened?.let { CopyCard(it) }
            }
        }
        opened != null -> Page(
            title = "Is this the right copy?",
            onBack = onBack,
            bottom = { PrimaryButton(if (ui.busy) "One moment" else "Bring it back", vm::bringBack, enabled = !ui.busy) },
        ) {
            CopyCard(opened)
            Text(
                ui.replaces?.let { "It takes the place of what is here now: $it, and your settings. That can't be undone." }
                    ?: "It takes the place of the settings here now.",
                style = MaterialTheme.typography.bodyLarge,
            )
            if (ui.programStays) Note("The program set behind the PIN stays as it is.")
            ui.message?.let { Said(it) }
            SecondaryButton("Not now", onBack)
        }
        else -> Page(
            title = "Bring back a copy",
            subtitle = "Pick the file Tandem saved. Its name ends in .tandem.",
            onBack = onBack,
            bottom = {
                if (ui.picked) PrimaryButton(if (ui.busy) "One moment" else "Open it", { vm.open(password) }, enabled = !ui.busy && password.isNotBlank())
                else PrimaryButton(if (ui.busy) "One moment" else "Choose the file", choose, enabled = !ui.busy)
            },
        ) {
            if (ui.picked) {
                PasswordField(password, "The password for this copy", show) { password = it }
                PlainSwitchRow("Show the password", show, { show = it })
            }
            ui.message?.let { Said(it) }
            if (ui.picked) SecondaryButton("Choose another file", choose, enabled = !ui.busy)
            else Note("Nothing changes until you've seen what is in it and said yes.")
        }
    }
}

@Composable
private fun CopyCard(b: Backup) {
    val day = Instant.ofEpochMilli(b.savedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    SoftCard {
        Text("Copy from ${day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))}", style = MaterialTheme.typography.titleMedium)
        Text(b.words?.let { "$it, and your settings." } ?: "Your settings. There is nothing in the log yet.", style = MaterialTheme.typography.bodyLarge)
    }
}

/** No microphone here: a password is never said out loud. */
@Composable
private fun PasswordField(value: String, label: String, show: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(200)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Said(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/** A password shown on the screen stays out of screenshots and the list of recent apps. */
@Composable
private fun KeepOutOfRecents() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        if (!BuildConfig.DEBUG) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!BuildConfig.DEBUG) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
