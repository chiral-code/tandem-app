package app.tandem.ui

import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.game.Game
import app.tandem.core.log.SessionRecord
import app.tandem.data.FontChoice
import app.tandem.data.Settings
import app.tandem.data.SettingsRepository
import app.tandem.data.StorageProvider
import app.tandem.data.TextSize
import app.tandem.data.db.LogMapping
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ProtectEnergyUiTest : UiTestBase() {

    private fun protecting(s: Settings) = ready(s).copy(askToSaveGames = false).withProtect(true, LocalDate.now().minusDays(3).toString())

    private fun saved(): Settings = runBlocking { StorageProvider.get(context).let { SettingsRepository.read(it.db, it.profileId) } }

    private fun sessionDaysAgo(days: Long) = runBlocking {
        val s = StorageProvider.get(context)
        val r = SessionRecord(LocalDate.now().minusDays(days).toString(), 2, 2, 8, game = "COLORS", savedAtMillis = System.currentTimeMillis() - days * 86_400_000)
        s.db.log().upsertSession(LogMapping.sessionRows(r, s.profileId))
    }

    @Test
    fun setupOffersItAndSettingsTurnsItOff() {
        launch()
        tap("Set up"); tap("Got it")
        repeat(2) { tap("Continue") }
        tap("Skip for now"); tap("Continue")
        waitFor("Do you sometimes feel much worse a day or more after doing too much?")
        assertFalse("nothing is offered until someone says yes", exists("Protect my energy"))
        tap("Yes")
        tap("Protect my energy")
        waitFor("2 minutes")
        tap("Start using Tandem")
        waitFor("MOVE & REMEMBER")
        assertTrue(saved().protectEnergy)
        tap("Settings")
        waitFor("On \u00b7 2 minutes a session")
        tap("Protect my energy")
        rule.onNodeWithContentDescription("One minute longer").performScrollTo().performClick()
        waitFor("3 minutes")
        node("Very short, seated sessions", substring = true).performClick()
        rule.waitUntil(5_000) { !saved().protectEnergy }
    }

    @Test
    fun feelingWorseTwoDaysLaterSuggestsLess() {
        launch(::protecting)
        sessionDaysAgo(2)
        tap("Start")
        waitFor("How have you felt since", substring = true)
        tap("Worse than usual")
        waitFor("Thanks for telling me. Let's do less for now.")
        tap("Make sessions 1 minute shorter")
        tap("Skip this one"); tap("Skip this one")
        waitFor("How much today?")
        assertTrue(exists("1") && exists("minute"))
        assertFalse("always minutes, always set", exists("Cues") || exists("No set amount"))
        assertTrue(exists("You felt worse today.", substring = true))
        assertEquals(1, saved().protectMinutes)
        val rows = runBlocking { StorageProvider.get(context).let { it.db.nextDay().observe(it.profileId).first() } }
        assertEquals(listOf(2 to "WORSE"), rows.map { it.dayAfter to it.answer })
        repeat(3) { back() }
        tap("Log")
        waitFor("Day you felt worse")
        rule.onAllNodesWithContentDescription("a day you felt worse", substring = true).fetchSemanticsNodes().let { assertEquals(1, it.size) }
    }

    @Test
    fun theDayAfterIsAskedOnceAndOnlyOffersSomethingGentler() {
        launch { ready(it).copy(game = Game.ONE_BACK) }
        sessionDaysAgo(1)
        tap("Start")
        waitFor("How did yesterday's session sit with you?")
        tap("A bit tired")
        waitFor("Nothing changes unless you say yes.")
        tap("Keep it as it is")
        waitFor("How is your energy?")
        assertEquals(Game.ONE_BACK, saved().game)
        back()
        waitFor("MOVE & REMEMBER")
        tap("Start")
        waitFor("How is your energy?")
        assertFalse(exists("How did yesterday's session sit with you?"))
    }

    @Test
    fun skippingAllSkipsTheDayAfterTooAndFineMovesStraightOn() {
        launch(::ready)
        sessionDaysAgo(1)
        tap("Start")
        waitFor("How did yesterday's session sit with you?")
        tap("Skip all")
        waitFor("Pick a game")
        repeat(2) { back() }
        tap("Start")
        waitFor("How is your energy?")
    }

    @Test
    fun restTodayGoesHome() {
        launch(::protecting)
        sessionDaysAgo(1)
        tap("Start"); tap("Worse than usual"); tap("Rest today")
        waitFor("MOVE & REMEMBER")
    }

    @Test
    fun theSessionEndsByItselfAndOffersNothingHarder() {
        launch { protecting(it).copy(game = Game.COLORS, paceSec = 1, protectMinutes = 1) }
        startGameFromHome()
        assertTrue("the rounds aren't counted down", exists("Round 1 \u00b7 ", substring = true) && !exists("Round 1 of", substring = true))
        val end = System.currentTimeMillis() + 110_000
        while (System.currentTimeMillis() < end && !exists("Session done")) {
            if (exists("I'm ready")) runCatching { tap("I'm ready") }
            if (circleShows() && !betweenCues()) runCatching { tapCircle() }
            Thread.sleep(400)
        }
        waitFor("Session done")
        assertTrue(exists("That's your 1 minute"))
        tap("Easy")
        assertFalse(exists("An idea for next time"))
        tap("Done")
        waitFor("MOVE & REMEMBER")
    }

    @Test
    fun theWidestWordsStillFit() {
        launch { protecting(it).copy(font = FontChoice.OPEN_DYSLEXIC, textSize = TextSize.LARGE) }
        sessionDaysAgo(3)
        tap("Start")
        node("How have you felt since", substring = true)
        repeat(3) { tap("Skip this one") }
        node("Protect my energy is on.", substring = true)
        node("Continue")
        repeat(3) { back() }
        tap("Settings"); tap("Protect my energy")
        node("Tandem can't tell when you've done too much", substring = true)
        rule.onAllNodesWithContentDescription("One minute shorter").fetchSemanticsNodes().let { assertEquals(1, it.size) }
    }
}
