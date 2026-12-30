package app.tandem.ui

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.log.LogPart
import app.tandem.core.log.RoundLine
import app.tandem.core.log.SessionRecord
import app.tandem.core.progress.CheckUpResult
import app.tandem.data.GameSetup
import app.tandem.data.SavedGames
import app.tandem.data.Settings
import app.tandem.data.SettingsRepository
import app.tandem.data.StorageProvider
import app.tandem.data.db.ActivityEntity
import app.tandem.data.db.LogMapping
import app.tandem.data.db.NextDayEntity
import app.tandem.data.db.StopEventEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** A fresh start: trying the app out shouldn't stay in anyone's record for good. */
@RunWith(AndroidJUnit4::class)
class ClearLogUiTest : UiTestBase() {

    private fun fill(id: Long) = runBlocking {
        val db = StorageProvider.get(context).db
        listOf(1L, 2L).forEach { d ->
            val day = LocalDate.now().minusDays(d).toString()
            db.log().upsertCheckIn(LogMapping.checkInRow(CheckIn(day, Energy.LOW, Fog.FOGGY, savedAtMillis = id * 10 + d), id))
            db.log().upsertSession(LogMapping.sessionRows(SessionRecord(day, 1, 1, 10, savedAtMillis = id * 10 + d, stoppedEarly = true, rounds = listOf(RoundLine(8, 0))), id))
            db.nextDay().put(NextDayEntity(id, day, Afterward.WORSE.name, 1))
        }
        db.log().insertStops(listOf(StopEventEntity(0, id, null, "SKIPPED_GATE", 9)))
        db.activities().put(ActivityEntity(0, id, LocalDate.now().toString(), "Gardening", 45, "EASY", id))
        db.checkUps().insert(LogMapping.checkUpRow(CheckUpResult(LocalDate.now().toString(), "march", 20, 18, 1.0, 0.5, id), id))
        SavedGames(db.savedGames(), id).save("Mine", GameSetup.from(Settings()))
    }

    /** How many check-ins, sessions, rounds, stops, next-day answers, activities, check-ups and saved games one person has. */
    private fun rows(id: Long): List<Int> = runBlocking {
        val db = StorageProvider.get(context).db
        listOf(
            db.log().checkIns(id).first().size, db.log().sessions(id).first().size, db.log().rounds(id).first().size, db.log().stops(id).first().size,
            db.nextDay().observe(id).first().size, db.activities().observe(id).first().size, db.checkUps().observe(id).first().size, db.savedGames().observe(id).first().size,
        )
    }

    private val mine get() = runBlocking { StorageProvider.get(context).profileId }

    @Test
    fun onlyThePickedPartsGo() {
        launch { ready(it).copy(protectEnergy = true, protectSince = "2026-01-01", paceSec = 7) }
        val id = mine; val other = id + 50
        fill(id); fill(other)
        val full = listOf(2, 2, 2, 3, 2, 1, 1, 1) // each session stopped early keeps its own stop
        assertEquals(full, rows(id))
        tap("Settings")
        waitFor("2 check-ins, 2 sessions, 1 activity and 1 check-up")
        tap("Clear my log")
        // The gardening was real, so it stays.
        rule.onNodeWithContentDescription("1 activity").performScrollTo().performClick()
        tap("Clear these")
        waitFor("This deletes 2 check-ins, 2 sessions and 1 check-up from this phone.", substring = true)
        assertTrue(exists("Protect my energy will count its quiet days again from today.", substring = true))
        // Changing your mind deletes nothing.
        tap("Keep my log")
        assertEquals(full, rows(id))
        tap("Clear these"); tap("Clear")
        waitFor("Cleared: 2 check-ins, 2 sessions and 1 check-up.")
        rule.waitUntil(5_000) { rows(id) == listOf(0, 0, 0, 0, 0, 1, 0, 1) }
        assertEquals("nobody else's log changes", full, rows(other))
        rule.waitUntil(5_000) { settings().protectSince == LocalDate.now().toString() }
        assertEquals("settings stay", 7, settings().paceSec)

        rule.onNodeWithContentDescription("1 activity").performScrollTo().performClick()
        node("Clear these").assertIsNotEnabled()
        rule.onNodeWithContentDescription("1 activity").performScrollTo().performClick()
        tap("Clear these"); tap("Clear")
        waitFor("Cleared: 1 activity.")
        tap("Clear my log")
        waitFor("Nothing in it")
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 0, 1), rows(id))
        tap("Log")
        waitFor("My check-ins")
    }

    @Test
    fun anEmptyLogSaysSo() {
        launch(::ready)
        tap("Settings"); tap("Clear my log")
        waitFor("Your log is empty. There is nothing to clear.")
        assertTrue(!exists("Clear these"))
        assertEquals(4, LogPart.entries.size)
    }

    private fun settings() = runBlocking { StorageProvider.get(context).let { SettingsRepository.read(it.db, it.profileId) } }
}
