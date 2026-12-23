package app.tandem.data

import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.log.LogData
import app.tandem.core.log.RoundLine
import app.tandem.core.log.SessionRecord
import app.tandem.core.session.Rating
import app.tandem.data.db.LogMapping
import app.tandem.data.db.RoundEntity
import app.tandem.data.db.StopKind
import app.tandem.data.legacy.LegacyLogFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator

/**
 * The one-time move from the version 1 log file into the database, checked with
 * a sample file in the old format (sealed the way the old app sealed it).
 */
class LegacyMigrationTest {

    private val sampleJson = javaClass.getResource("/legacy/log-v1-sample.json")!!.readText()
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val sample: LogData = LegacyLogFormat.decode(LegacyLogFormat.encodeJson(sampleJson, key), key)

    @Test
    fun sampleFileReadsWithEveryField() {
        assertEquals(4, sample.checkIns.size)
        assertEquals(3, sample.sessions.size)
        val dec19 = sample.checkIns.first { it.date == "2026-12-19" }
        assertEquals(Energy.GOOD, dec19.energy)
        assertEquals(Fog.CLEAR, dec19.fog)
        assertEquals(listOf(Feeling.RESTED, Feeling.CALM), dec19.feelings)
        val old = sample.sessions.first()
        assertEquals("EASY", old.cueLevel)
        assertEquals("", old.game)
        val recent = sample.sessions[1]
        assertEquals(listOf("Marching in place", "Side steps", "Heel raises"), recent.moves)
        assertEquals(11, recent.minutes)
        assertEquals(10, recent.minutesPicked)
    }

    @Test
    fun aWrongKeyIsRefusedNotMisread() {
        val other = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val sealed = LegacyLogFormat.encodeJson(sampleJson, key)
        val failure = runCatching { LegacyLogFormat.decode(sealed, other) }.exceptionOrNull()
        assertTrue(failure is AEADBadTagException)
    }

    @Test
    fun everyCheckInAndSessionSurvivesTheMoveToRows() {
        val profile = 1L
        val checkIns = sample.checkIns.map { LogMapping.checkInRow(it, profile) }
        val sessions = sample.sessions.map { LogMapping.sessionRows(it, profile) }
        assertTrue(checkIns.all { it.profileId == profile })
        assertTrue(sessions.all { it.session.profileId == profile })
        // Give the sessions ids, as the database would, and read everything back.
        val withIds = sessions.mapIndexed { i, rows -> rows.session.copy(id = i + 1L) }
        val back = LogMapping.logData(checkIns, withIds, emptyList())
        assertEquals(sample.checkIns, back.checkIns)
        assertEquals(sample.sessions, back.sessions)
    }

    @Test
    fun stopsAreRecordedForTheClinicianView() {
        val rows = sample.sessions.map { LogMapping.sessionRows(it, 1L) }
        assertEquals(listOf(StopKind.STOPPED_EARLY.name), rows[0].stops.map { it.kind })
        assertTrue(rows[1].stops.isEmpty())
        assertEquals(listOf(StopKind.STOPPED_EARLY.name, StopKind.FELT_WORSE.name), rows[2].stops.map { it.kind })
    }

    @Test
    fun roundsRoundTrip() {
        val record = SessionRecord(
            date = "2026-12-21", roundsDone = 2, roundsPlanned = 5, cuesDone = 13, game = "PATTERNS",
            savedAtMillis = 42L, rounds = listOf(RoundLine(8, 0), RoundLine(5, 1, Rating.EASY)),
        )
        val rows = LogMapping.sessionRows(record, 1L)
        assertEquals(listOf(8, 6), rows.rounds.map { it.cues })
        assertEquals(listOf(1, 2), rows.rounds.map { it.number })
        val session = rows.session.copy(id = 9)
        val rounds: List<RoundEntity> = rows.rounds.map { it.copy(sessionId = 9) }.reversed()
        assertEquals(record, LogMapping.session(session, rounds))
    }

    @Test
    fun howCuesCameAndWhatWasRememberedAreKept() {
        val r = SessionRecord(
            "2026-12-22", 2, 5, 18, game = "COUNT_RECALL", savedAtMillis = 5,
            heartCeiling = 110, gatesSkipped = 2,
            beatSec = 3, roundSec = 45, suggestion = "Want to try lists of 4 next time?", suggestionTaken = true,
            rounds = listOf(RoundLine(9, 0, recall = 1.0, recallLength = 3, peakHeart = 124), RoundLine(9, 0, recall = 1.0 / 3, recallLength = 3), RoundLine(3, 0)),
        )
        val rows = LogMapping.sessionRows(r, 1L)
        assertEquals(r, LogMapping.logData(emptyList(), listOf(rows.session), rows.rounds, rows.stops).sessions.single())
        val shared = app.tandem.core.log.CareReport.build(app.tandem.core.log.LogData(sessions = listOf(r)), java.time.LocalDate.parse("2026-12-01"), java.time.LocalDate.parse("2026-12-31")).sessions.single()
        assertEquals("Highest heart rate 124, ceiling 110", shared.heart)
        assertEquals(2, shared.gatesSkipped)
        assertEquals("Recall 2 of 3", app.tandem.core.log.CareReport.recallWords(r.rounds))
        assertEquals(null, app.tandem.core.log.CareReport.recallWords(listOf(RoundLine(8, 0))))
    }

    @Test
    fun unknownNamesReadAsNotNoted() {
        val row = LogMapping.checkInRow(sample.checkIns[0], 1L).copy(energy = "VERY_LOW", feelings = "[\"RESTED\",\"GONE\"]")
        val back = LogMapping.checkIn(row)
        assertNull(back.energy)
        assertEquals(listOf(Feeling.RESTED), back.feelings)
    }
}
