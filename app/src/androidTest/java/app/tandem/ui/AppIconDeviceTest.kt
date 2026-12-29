package app.tandem.ui

import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import app.tandem.data.Accent
import app.tandem.data.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppIconDeviceTest : UiTestBase() {

    /** What the phone's home screen would show. There must always be exactly one, or the app could vanish from it. */
    private fun icons(): List<String> = context.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0)
        .map { it.activityInfo.name.substringAfterLast('.') }

    private fun waitForIcon(name: String) {
        val until = System.currentTimeMillis() + 20_000
        while (icons() != listOf(name) && System.currentTimeMillis() < until) Thread.sleep(200)
        assertEquals(listOf(name), icons())
    }

    private fun leaveAndReturn() {
        moveTo(Lifecycle.State.CREATED)
        Thread.sleep(1_500)
        moveTo(Lifecycle.State.RESUMED)
    }

    @Test
    fun theIconFollowsTheColorAndThereIsAlwaysExactlyOne() {
        launch { ready(it).copy(theme = ThemeChoice.CUSTOM, customAccent = Accent.PEACH) }
        waitFor("Start")
        assertEquals("only one, before anything changes", 1, icons().size)
        leaveAndReturn()
        waitForIcon("IconPeach")
        waitFor("Start")
        tap("Settings"); tap("Theme"); tap("Teal")
        leaveAndReturn()
        waitForIcon("IconTeal")
        tap("Dark")
        leaveAndReturn()
        waitForIcon("IconGold")
        waitFor("Theme")
    }

    @Test
    fun leavingInTheMiddleOfASessionNeverEndsItToChangeTheIcon() {
        launch { ready(it).copy(askToSaveGames = false, game = Game.COLORS, theme = ThemeChoice.CUSTOM, customAccent = Accent.SAGE) }
        startGameFromHome()
        val before = icons()
        leaveAndReturn()
        waitFor("Cue 1 of 40", substring = true)
        assertEquals("not during a session", before, icons())
        tap("Stop"); tap("End session")
        waitFor("Done")
        tap("Done")
        leaveAndReturn()
        waitForIcon("IconSage")
        tap("Settings"); tap("Theme"); tap("Dark")
        leaveAndReturn()
        waitForIcon("IconGold")
        assertTrue(icons().size == 1)
    }
}
