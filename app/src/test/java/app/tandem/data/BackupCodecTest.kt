package app.tandem.data

import app.tandem.data.db.CheckInEntity
import app.tandem.data.db.CustomMoveEntity
import app.tandem.data.db.SessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupCodecTest {

    /**
     * A copy exactly as the first version saved it. It must open forever, so never edit it: if this
     * fails, a new column needs a default.
     */
    private val first = """{"format":1,"savedAt":1766600000000,"settings":"{\"onboarded\":true,\"paceSec\":6}",
        "levelOptions":[{"profileId":1,"level":"GENTLE","stance":"SEATED","jumping":false,"library":"REHAB_ONLY","equipment":"HOME"}],
        "savedGames":[{"id":3,"profileId":1,"name":"Evening","setup":"{}","created":5,"updated":6}],
        "customMoves":[{"id":4,"profileId":1,"name":"Wave","line":"Wave.","seated":false,"effort":"LOWER","seatedLine":"","created":7}],
        "checkIns":[{"id":1,"profileId":1,"date":"2026-12-20","energy":"LOW","fog":null,"feelings":"[]","savedAt":8}],
        "sessions":[{"id":9,"profileId":1,"savedAt":10,"date":"2026-12-20","game":"COLORS","cueLevel":"","roundsDone":2,"roundsPlanned":3,"cuesDone":16,"stoppedEarly":false,"feltWorse":false,"rating":null,"moves":"[]","minutes":4,"minutesPicked":null}],
        "rounds":[{"id":11,"profileId":1,"sessionId":9,"number":1,"rating":null,"cues":8,"done":8,"skipped":0}],
        "stops":[{"id":12,"profileId":1,"sessionId":9,"kind":"STOPPED_EARLY","atMillis":13}],
        "nextDays":[{"profileId":1,"sessionDate":"2026-12-20","answer":"FINE","savedAt":14}],
        "checkUps":[{"id":15,"profileId":1,"date":"2026-12-20","savedAt":16,"moveId":"custom_4","movesAlone":20,"movesTogether":18,"recallAlone":1.0,"recallTogether":0.5}],
        "program":{"id":17,"profileId":1,"name":"Program","setup":"{}","created":18},
        "somethingLater":[1,2,3]}"""

    @Test
    fun theFirstCopiesAlwaysOpen() {
        val b = BackupCodec.decode(first.toByteArray())!!
        assertEquals(6, SettingsCodec.decode(b.settings!!).paceSec)
        assertEquals(1, b.nextDays.single().dayAfter)
        assertEquals("1 session, 1 check-in, 1 check-up, 1 saved game and 1 move of your own", b.words)
        assertEquals(b, BackupCodec.decode(BackupCodec.encode(b)))
    }

    @Test
    fun whatIsntACopyIsRefused() {
        assertNull(BackupCodec.decode("{}".toByteArray()))
        assertNull(BackupCodec.decode("not one".toByteArray()))
    }

    @Test
    fun theWordsCountWhatIsThere() {
        fun session(i: Long) = SessionEntity(i, 1, i, "2026-12-20", "COLORS", "", 1, 1, 8, false, false, null, "[]", 1, null)
        assertNull(Backup(savedAt = 1).words)
        assertEquals("2 sessions", Backup(savedAt = 1, sessions = listOf(session(1), session(2))).words)
        assertEquals(
            "1 session and 2 moves of your own",
            Backup(savedAt = 1, sessions = listOf(session(1)), customMoves = List(2) { CustomMoveEntity(it.toLong(), 1, "a", "b", false, "LOWER", "", 1) }).words,
        )
        assertEquals("1 activity", Backup(savedAt = 1, activities = listOf(app.tandem.data.db.ActivityEntity(1, 1, "2026-12-20", "Gardening", 45, null, 1))).words)
        assertEquals("1 check-in", Backup(savedAt = 1, checkIns = listOf(CheckInEntity(1, 1, "2026-12-20", null, null, "[]", 1))).words)
    }
}
