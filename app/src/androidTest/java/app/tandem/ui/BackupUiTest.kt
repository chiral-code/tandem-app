package app.tandem.ui

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.log.SessionRecord
import app.tandem.data.FontChoice
import app.tandem.data.LogRepository
import app.tandem.data.SettingsRepository
import app.tandem.data.StorageProvider
import app.tandem.data.TextSize
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The whole move: save a copy, lose everything, and bring it back from the first screen. The phone's file picker is stood in for. */
@RunWith(AndroidJUnit4::class)
class BackupUiTest : UiTestBase() {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val monitors = mutableListOf<Instrumentation.ActivityMonitor>()
    private val file = File(context.cacheDir, "test-copy.tandem")
    private val password = "quiet green river"

    @After
    fun tidyUp() {
        monitors.forEach(instrumentation::removeMonitor)
        file.delete()
    }

    /** Answers the next file picker of this kind with [picked], or as if someone backed out of it. */
    private fun pickerGives(action: String, picked: File?) {
        monitors.forEach(instrumentation::removeMonitor); monitors.clear()
        val filter = IntentFilter(action).apply { addCategory(Intent.CATEGORY_OPENABLE); addDataType("*/*"); addDataType("application/octet-stream") }
        val result = Instrumentation.ActivityResult(if (picked == null) Activity.RESULT_CANCELED else Activity.RESULT_OK, picked?.let { Intent().setData(Uri.fromFile(it)) })
        monitors += instrumentation.addMonitor(filter, result, true)
    }

    private fun type(label: String, text: String) {
        waitFor(label)
        rule.onNode(hasSetTextAction() and hasText(label)).performTextReplacement(text)
        closeKeyboard()
    }

    private fun addALittleLog() = runBlocking {
        val log = LogRepository(context)
        log.upsertCheckIn(CheckIn("2026-12-20", Energy.GOOD, null, savedAtMillis = 1))
        repeat(2) { log.upsertSession(SessionRecord("2026-12-2$it", 2, 5, 16, savedAtMillis = 5L + it)) }
    }

    private fun saveACopy() {
        tap("Settings"); tap("Save or move your data"); tap("Save a copy")
        type("New password, 8 or more", password)
        type("The same password again", password)
        pickerGives(Intent.ACTION_CREATE_DOCUMENT, file)
        tap("Choose where to save it")
        waitFor("Your copy is saved", 60_000)
    }

    @Test
    fun everythingComesBackAfterAFreshStart() {
        launch { ready(it).copy(name = "Robin", paceSec = 7) }
        addALittleLog()
        saveACopy()
        assertTrue(exists("2 sessions and 1 check-in, and your settings."))
        tap("Done")
        closeApp()

        launch() // everything wiped, as after deleting the app
        tap("I have a saved copy")
        pickerGives(Intent.ACTION_OPEN_DOCUMENT, file)
        tap("Choose the file")
        type("The password for this copy", "not this one")
        tap("Open it")
        waitFor("That password doesn't open this copy.", 60_000, substring = true)
        type("The password for this copy", password)
        tap("Open it")
        waitFor("Is this the right copy?", 60_000)
        assertTrue(exists("2 sessions and 1 check-in, and your settings."))
        assertTrue(exists("It takes the place of the settings here now."))
        tap("Bring it back")
        waitFor("Everything is back", 30_000)
        tap("Continue")
        waitFor("Start")
        runBlocking {
            val s = StorageProvider.get(context)
            val settings = SettingsRepository.read(s.db, s.profileId)
            assertEquals("Robin", settings.name)
            assertEquals(7, settings.paceSec)
        }
        tap("Log")
        waitFor("sessions", substring = true)
    }

    @Test
    fun nothingChangesUntilSomeoneSaysYes() {
        launch(::ready)
        addALittleLog()
        saveACopy()
        tap("Done")
        // Already in Settings: a wrong file, backing out of the picker, then not going through with it.
        tap("Bring back a copy")
        val other = File(context.cacheDir, "holiday.tandem").apply { writeText("just a note ".repeat(20)) }
        pickerGives(Intent.ACTION_OPEN_DOCUMENT, other)
        tap("Choose the file")
        waitFor("That file isn't a copy saved by Tandem.", substring = true)
        pickerGives(Intent.ACTION_OPEN_DOCUMENT, null)
        tap("Choose the file")
        assertFalse(exists("Open it"))
        pickerGives(Intent.ACTION_OPEN_DOCUMENT, file)
        tap("Choose the file")
        type("The password for this copy", password)
        tap("Open it")
        waitFor("It takes the place of what is here now: 2 sessions and 1 check-in, and your settings. That can't be undone.", 60_000)
        tap("Not now")
        waitFor("Save or move your data")
        other.delete()
    }

    @Test
    fun aPasswordIsCheckedBeforeTheFilePicker() {
        launch(::ready)
        tap("Settings"); tap("Save or move your data"); tap("Save a copy")
        type("New password, 8 or more", "short")
        tap("Choose where to save it")
        waitFor("Use at least 8 letters or numbers. A few words work well.")
        type("New password, 8 or more", password)
        type("The same password again", "quiet green rover")
        tap("Choose where to save it")
        waitFor("The two passwords don't match yet.")
        // Somewhere that can't be written to is said plainly.
        type("The same password again", password)
        pickerGives(Intent.ACTION_CREATE_DOCUMENT, File("/no/such/place.tandem"))
        tap("Choose where to save it")
        waitFor("That didn't save.", 60_000, substring = true)
    }

    @Test
    fun theWidestWordsFit() {
        launch { ready(it).copy(font = FontChoice.OPEN_DYSLEXIC, textSize = TextSize.LARGE) }
        saveACopy()
        tap("Done")
        tap("Bring back a copy")
        assertTrue(exists("Choose the file"))
    }
}
