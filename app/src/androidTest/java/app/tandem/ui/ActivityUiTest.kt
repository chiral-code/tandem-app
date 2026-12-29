package app.tandem.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.session.Rating
import app.tandem.data.StorageProvider
import app.tandem.data.db.ActivityEntity
import app.tandem.data.db.LogMapping
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Gardening counts too: something done away from the games goes in the Log without making a game. */
@RunWith(AndroidJUnit4::class)
class ActivityUiTest : UiTestBase() {

    private fun saved() = runBlocking { StorageProvider.get(context).let { s -> s.db.activities().observe(s.profileId).first().map(LogMapping::activity) } }

    private fun press(description: String, times: Int = 1) = repeat(times) {
        rule.onNodeWithContentDescription(description).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test
    fun anActivityIsAddedChangedAndDeleted() {
        launch(::ready)
        tap("Log"); tap("Add an activity")
        node("Add to my log").assertIsNotEnabled()
        tap("Gardening")
        rule.onNodeWithContentDescription("The day after").performScrollTo().assertIsNotEnabled() // nothing in the future
        press("The day before")
        waitFor("Yesterday")
        press("More time", 9)
        waitFor("45 minutes")
        tap("About right")
        // Two taps at once still add one.
        val add = node("Add to my log").assertIsEnabled().fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        rule.runOnUiThread { add(); add() }
        waitFor("My check-ins")
        rule.waitUntil(5_000) { saved().isNotEmpty() }
        val a = saved().single()
        val yesterday = LocalDate.now().minusDays(1)
        assertEquals(listOf(yesterday.toString(), "Gardening", 45, Rating.ABOUT_RIGHT), listOf(a.date, a.what, a.minutes, a.rating))
        assertTrue("not counted as a session", runBlocking { StorageProvider.get(context).let { it.db.log().sessions(it.profileId).first().isEmpty() } })

        // On the 1st, yesterday is on the page before.
        if (yesterday.month != LocalDate.now().month) press("Previous month")
        waitFor("Yesterday \u00b7 45 minutes \u00b7 About right")
        assertTrue(rule.onAllNodesWithContentDescription("an activity you added", substring = true).fetchSemanticsNodes().size == 1)

        tap("Gardening")
        waitFor("Change this activity")
        rule.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("Planting bulbs")
        closeKeyboard()
        press("Less time")
        tap("About right") // tapped again, so no answer
        tap("Save changes")
        rule.waitUntil(5_000) { saved().singleOrNull()?.what == "Planting bulbs" }
        assertEquals(a.copy(what = "Planting bulbs", minutes = 40, rating = null), saved().single())

        tap("Planting bulbs"); tap("Delete this activity"); tap("Keep it")
        assertEquals(1, saved().size)
        tap("Delete this activity"); tap("Delete")
        waitFor("My check-ins")
        rule.waitUntil(5_000) { saved().isEmpty() }
    }

    @Test
    fun onlyTheWordsAreNeededAndTurningThePhoneKeepsThem() {
        launch(::ready)
        tap("Log"); tap("Add an activity")
        rule.onNode(hasSetTextAction()).performTextInput("Feeding the hens")
        rotate(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        rotate(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        waitFor("Feeding the hens")
        tap("Add to my log")
        rule.waitUntil(5_000) { saved().singleOrNull()?.what == "Feeding the hens" }
        assertEquals(listOf<Any?>(LocalDate.now().toString(), null, null), saved().single().let { listOf(it.date, it.minutes, it.rating) })
        // Next time it is there to tap.
        tap("Add an activity")
        waitFor("Feeding the hens")
        back()
        waitFor("My check-ins")
    }

    @Test
    fun aBusyMonthStaysShortUntilAsked() {
        launch(::ready)
        runBlocking {
            val s = StorageProvider.get(context)
            for (i in 1L..8L) s.db.activities().put(ActivityEntity(0, s.profileId, LocalDate.now().toString(), "Thing $i", 5, null, i))
        }
        tap("Log")
        waitFor("Thing 8")
        assertTrue(exists("Thing 4") && !exists("Thing 3"))
        tap("Show all 8")
        waitFor("Thing 1")
        tap("Share with my care team")
        waitFor("Activities you added")
        assertTrue(exists("check them for names first", substring = true))
        tap("Cancel")
    }
}
