package app.tandem.ui

import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.data.FontChoice
import app.tandem.data.HeartSensor
import app.tandem.data.TextSize
import app.tandem.data.ThemeChoice
import app.tandem.core.game.Game
import app.tandem.core.game.GameGroup
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opens every folded row in Settings and on the Games page, plain and with the widest words there are. */
@RunWith(AndroidJUnit4::class)
class EveryRowTest : UiTestBase() {

    private val settingsRows = listOf(
        "How you move best", "Starting level", "Font and text size", "Telling colors apart", "Theme", "Companion", "Sound",
        "Games and sessions", "Protect my energy", "Heart rate", "About you", "Programs and clinicians", "Save or move your data", "Clear my log", "Privacy",
    )
    private val gamesRows = listOf("Your pairs", "How cues come", "Pace", "How you move and count", "Extras")

    private fun openEverything() {
        tap("Settings")
        settingsRows.forEach { tap(it) }
        tap("Home"); tap("Start"); tap("Skip all")
        // Every game in every row, and then its own options on the next screen.
        GameGroup.entries.forEach { group ->
            tap(group.title)
            Game.entries.filter { it.group == group }.forEach { tap(it.title) }
        }
        tap("Next"); tap("Game options")
        gamesRows.forEach { tap(it) }
        assertTrue(exists("Start the game"))
    }

    @Test
    fun everyRowOpens() {
        launch { ready(it).copy(theme = ThemeChoice.CUSTOM, heartCeiling = 110) }
        openEverything()
    }

    @Test
    fun everyRowOpensWithTheWidestWords() {
        launch { ready(it).copy(theme = ThemeChoice.CUSTOM, heartCeiling = 110, font = FontChoice.OPEN_DYSLEXIC, textSize = TextSize.LARGE) }
        openEverything()
    }

    @Test
    fun aCompanionIsOnlyThereWhenPickedAndWavesOnce() {
        launch(::ready)
        waitFor("Start")
        assertTrue("the logo, for everyone who hasn't picked one", rule.onAllNodesWithContentDescription("Tandem").fetchSemanticsNodes().isNotEmpty())
        tap("Settings"); tap("Companion"); tap("Sprout"); tap("Home")
        fun says(text: String) = rule.onAllNodesWithContentDescription("sprout in overalls, $text", substring = true).fetchSemanticsNodes().isNotEmpty()
        rule.waitUntil(10_000) { says("waving hello") || says("smiling") }
        moveTo(androidx.lifecycle.Lifecycle.State.CREATED)
        moveTo(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.waitUntil(10_000) { says("waving hello") }
        rule.waitUntil(10_000) { says("smiling") }
        // Once, and then still.
        val until = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < until) { assertTrue(says("smiling")); Thread.sleep(100) }
    }

    @Test
    fun theRestScreenSaysWhenTheHeartRateHasSettled() {
        launch { ready(it).copy(askToSaveGames = false, game = Game.COLORS, paceSec = 2, heartCeiling = 110) }
        HeartSensor.reading(124)
        startGameFromHome()
        repeat(8) {
            rule.waitUntil(20_000) { exists("Skip this one") && !betweenCues() }
            HeartSensor.reading(124)
            tap("Skip this one")
        }
        waitFor("Rest. Start when you are ready.")
        HeartSensor.reading(124)
        waitFor("Heart rate 124")
        assertTrue(exists("Resting down to 110."))
        // Under the ceiling for half a minute opens the button before the minimum rest is over.
        val until = System.currentTimeMillis() + 50_000
        while (System.currentTimeMillis() < until && !exists("You're under 110. Start when you're ready.")) {
            HeartSensor.reading(98)
            Thread.sleep(900)
        }
        waitFor("I'm ready")
        assertTrue(exists("Heart rate 98"))
        HeartSensor.disconnect()
        waitFor("Rest so far")
        rule.waitUntil(5_000) { !exists("Heart rate", substring = true) }
    }

    @Test
    fun everyWordBoxHasAMicrophoneAndSecretOnesDoNot() {
        launch(::ready)
        fun mics(text: String) = rule.onAllNodesWithContentDescription(text).fetchSemanticsNodes().size
        tap("Moves")
        waitFor("Search moves")
        assertTrue(mics("Say what to search for") == 1)
        tap("Add a move of your own")
        waitFor("Seated way (optional)")
        assertTrue(mics("Say the name") == 1 && mics("Say how to do it") == 1 && mics("Say the seated way") == 1)
        tap("Cancel")
        tap("Settings"); tap("About you")
        assertTrue(mics("Say your name") == 1 && mics("Say your pronouns") == 1)
        tap("Programs and clinicians"); tap("For clinicians")
        waitFor("New PIN, 4 to 8 numbers")
        assertTrue("a PIN is never said out loud", rule.onAllNodesWithContentDescription("Say ", substring = true).fetchSemanticsNodes().isEmpty())
    }
}