package app.tandem.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import app.tandem.MainActivity
import app.tandem.data.Settings
import app.tandem.data.SettingsRepository
import app.tandem.data.StorageProvider
import app.tandem.ui.session.CUE_CIRCLE
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule

/**
 * Starts the real app on fresh data. Each test wipes the database first (the same as
 * Delete all), writes any settings it needs, then opens the app.
 */
abstract class UiTestBase {

    @get:Rule
    val rule = createEmptyComposeRule()

    protected val context: Context = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    protected fun launch(setup: (Settings) -> Settings = { it }) = launchFrom(null, setup)

    /** [link] opens the app the way a camera or browser does, instead of from its icon. */
    protected fun launchFrom(link: String?, setup: (Settings) -> Settings) {
        runBlocking {
            StorageProvider.wipe(context)
            val s = StorageProvider.get(context)
            SettingsRepository.write(s.db, s.profileId, setup)
        }
        scenario = if (link == null) ActivityScenario.launch(MainActivity::class.java)
        else ActivityScenario.launch(Intent(Intent.ACTION_VIEW, Uri.parse(link), context, MainActivity::class.java))
        rule.waitForIdle()
    }

    /** Set up already, privacy page seen. */
    protected fun ready(s: Settings): Settings = s.copy(onboarded = true, privacySeen = true)

    @After
    fun closeApp() {
        rotate(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
        scenario?.close()
    }

    protected fun rotate(orientation: Int) {
        scenario?.onActivity { it.requestedOrientation = orientation }
        rule.waitForIdle()
    }

    /** Steps out of the app and back, as pressing Home does. */
    protected fun moveTo(state: androidx.lifecycle.Lifecycle.State) {
        scenario?.moveToState(state)
    }

    /** The system Back. */
    protected fun back() {
        scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    protected fun waitFor(text: String, timeoutMs: Long = 15_000, substring: Boolean = false) {
        rule.waitUntil(timeoutMs) { rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    protected fun exists(text: String, substring: Boolean = false): Boolean =
        rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

    /** The last node with this text (tabs come after the page in the tree), scrolled into view if it can be. */
    protected fun node(text: String, substring: Boolean = false): SemanticsNodeInteraction {
        waitFor(text, substring = substring)
        val n = rule.onAllNodesWithText(text, substring = substring).onLast()
        runCatching { n.performScrollTo() }
        return n
    }

    protected fun tap(text: String, substring: Boolean = false) {
        node(text, substring).performClick()
        rule.waitForIdle()
    }

    /** Puts the keyboard away after typing. While it slides in the page moves, and a tap can land beside its button. */
    protected fun closeKeyboard() {
        val ime = androidx.core.view.WindowInsetsCompat.Type.ime()
        fun up(): Boolean {
            var shows = false
            scenario?.onActivity { shows = androidx.core.view.ViewCompat.getRootWindowInsets(it.window.decorView)?.isVisible(ime) == true }
            return shows
        }
        // It comes up a moment after typing, or not at all on a device with its own keys.
        runCatching { rule.waitUntil(2_000) { up() } }
        scenario?.onActivity { androidx.core.view.WindowCompat.getInsetsController(it.window, it.window.decorView).hide(ime) }
        rule.waitUntil(5_000) { !up() }
        Thread.sleep(500)
        rule.waitForIdle()
    }

    protected fun hasTextNode(text: String) = hasText(text)

    /** The cue circle: both the cue and the Done button. */
    protected fun circle(): SemanticsNodeInteraction = rule.onNodeWithTag(CUE_CIRCLE)

    protected fun circleShows(): Boolean = rule.onAllNodesWithTag(CUE_CIRCLE).fetchSemanticsNodes().isNotEmpty()

    /** Between cues: the kind words are in the circle, where screen readers hear them. */
    protected fun betweenCues(): Boolean =
        rule.onAllNodesWithContentDescription("Nice. ", substring = true).fetchSemanticsNodes().isNotEmpty()

    protected fun tapCircle() {
        circle().performClick()
        rule.waitForIdle()
    }

    protected fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).close()
    }

    /** From Home to the first cue of the game in settings: no save prompt, no check-in answers. */
    protected fun startGameFromHome() {
        tap("Start")
        tap("Skip all")
        tap("Next")
        tap("Start the game")
        waitFor("Stop")
        tap("Start")
        waitFor("Skip this one")
    }
}
