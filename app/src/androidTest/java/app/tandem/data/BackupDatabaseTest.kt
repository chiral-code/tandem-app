package app.tandem.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.log.RoundLine
import app.tandem.core.log.SessionRecord
import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.Effort
import app.tandem.core.moves.MoveLevel
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.program.ProgramLimits
import app.tandem.data.db.LogMapping
import app.tandem.data.db.NextDayEntity
import app.tandem.data.db.StopEventEntity
import app.tandem.data.db.TandemDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A copy leaves one database and arrives in another with everything in it, and nobody else is touched. */
@RunWith(AndroidJUnit4::class)
class BackupDatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var old: TandemDatabase
    private lateinit var fresh: TandemDatabase
    private val me = StorageProvider.ME

    @Before
    fun open() = runBlocking<Unit> {
        old = TandemDatabase.inMemory(context, "one".toByteArray())
        fresh = TandemDatabase.inMemory(context, "two".toByteArray())
        listOf(old, fresh).forEach { StorageProvider.ensureProfile(it) }
    }

    @After
    fun close() { old.close(); fresh.close() }

    /** One of everything, with a game, a key and a check-up that all use a move they wrote. Returns that move's id. */
    private suspend fun fill(db: TandemDatabase, id: Long, locked: Boolean = false): String {
        val wave = CustomMoveStore(db.customMoves(), id).add(CustomMove(0, "Wave $id", "Wave.", false, Effort.LOWER))!!
        for (day in 1..3) {
            db.log().upsertCheckIn(LogMapping.checkInRow(CheckIn("2026-12-0$day", Energy.LOW, null, savedAtMillis = id * 100 + day), id))
            db.log().upsertSession(
                LogMapping.sessionRows(SessionRecord("2026-12-0$day", 2, 5, 8, savedAtMillis = id * 100 + day, stoppedEarly = day == 2, rounds = listOf(RoundLine(8, 0), RoundLine(6, day))), id),
            )
        }
        db.log().insertStops(listOf(StopEventEntity(0, id, null, "SKIPPED_GATE", 9)))
        SettingsRepository.write(db, id) {
            it.copy(name = "p$id", paceSec = 7, onboarded = true, slotMoves = listOf(wave) + it.slotMoves.drop(1)).withOptions(MoveLevel.BEGINNER, it.options)
        }
        SavedGames(db.savedGames(), id).save("Game $id", GameSetup.from(SettingsRepository.read(db, id)))
        db.nextDay().put(NextDayEntity(id, "2026-12-01", "WORSE", 1, dayAfter = 2))
        db.nextDay().put(NextDayEntity(id, "2026-12-02", null, 1))
        db.checkUps().insert(LogMapping.checkUpRow(CheckUpResult("2026-12-01", wave, 20, 18, 1.0, 0.3333333333333333, id), id))
        db.activities().put(app.tandem.data.db.ActivityEntity(0, id, "2026-12-01", "Gardening", 45, "EASY", id))
        Clinic(db).setProgram(id, ProgramLimits(maxPairs = 2), locked)
        return wave
    }

    /** Rows per table with a profileId, asked of the database, so a table added later can't be forgotten. */
    private fun rowsOf(db: TandemDatabase, id: Long): Map<String, Int> {
        val sql = db.openHelper.readableDatabase
        val tables = mutableListOf<String>()
        sql.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c -> while (c.moveToNext()) tables += c.getString(0) }
        return tables.filter { t -> sql.query("PRAGMA table_info(`$t`)").use { c -> generateSequence { if (c.moveToNext()) c.getString(1) else null }.any { it == "profileId" } } }
            .associateWith { t -> sql.query("SELECT COUNT(*) FROM `$t` WHERE profileId = $id").use { c -> c.moveToFirst(); c.getInt(0) } }
    }

    private suspend fun log(db: TandemDatabase, id: Long) = db.log().let { d ->
        LogMapping.logData(d.checkIns(id).first(), d.sessions(id).first(), d.rounds(id).first(), d.stops(id).first())
    }

    private suspend fun copyOf(db: TandemDatabase, id: Long) = BackupCodec.decode(BackupCodec.encode(Backups(db).read(id)))!!

    @Test
    fun everythingArrives() = runBlocking<Unit> {
        fill(old, me)
        val before = rowsOf(old, me)
        assertTrue("every table is covered by this test: $before", before.values.all { it > 0 })
        Backups(fresh).bringBack(me, copyOf(old, me))
        assertEquals(before, rowsOf(fresh, me))
        assertEquals(log(old, me), log(fresh, me))
        assertEquals(SettingsRepository.read(old, me), SettingsRepository.read(fresh, me))
        assertEquals(SavedGames(old.savedGames(), me).all().map { it.name to it.setup }, SavedGames(fresh.savedGames(), me).all().map { it.name to it.setup })
        assertEquals(old.nextDay().observe(me).first(), fresh.nextDay().observe(me).first())
        assertEquals(Clinic(old).program(me), Clinic(fresh).program(me))
        assertEquals(old.activities().observe(me).first().map(LogMapping::activity), fresh.activities().observe(me).first().map(LogMapping::activity))
    }

    /** On a shared device the row numbers are already taken, so everything is renumbered and still points the right way. */
    @Test
    fun itFitsInBesideSomeoneElse() = runBlocking<Unit> {
        val wave = fill(old, me)
        val clinic = Clinic(fresh)
        val a = clinic.addProfile("A.B.")!!
        val b = clinic.addProfile("C7")!!
        fill(fresh, a); fill(fresh, b)
        val others = copyOf(fresh, a)
        Backups(fresh).bringBack(b, copyOf(old, me))
        assertEquals("nobody else is touched", others.copy(savedAt = 0), copyOf(fresh, a).copy(savedAt = 0))
        assertEquals(log(old, me), log(fresh, b))
        val move = app.tandem.core.moves.CustomMoves.idFor(fresh.backup().customMoves(b).single().id)
        assertTrue("it has a new number here", move != wave)
        assertEquals(move, SettingsRepository.read(fresh, b).slotMoves.first())
        assertEquals(move, SavedGames(fresh.savedGames(), b).all().single().setup.moves.first())
        assertEquals(move, fresh.checkUps().observe(b).first().single().moveId)
    }

    @Test
    fun bringingItBackTwiceAddsNothingTwice() = runBlocking<Unit> {
        fill(old, me)
        val copy = copyOf(old, me)
        repeat(2) { Backups(fresh).bringBack(me, copy) }
        assertEquals(rowsOf(old, me), rowsOf(fresh, me))
    }

    @Test
    fun aProgramSetBehindThePinStays() = runBlocking<Unit> {
        fill(old, me)
        Clinic(fresh).setProgram(me, ProgramLimits(maxPairs = 3), locked = true)
        Backups(fresh).bringBack(me, copyOf(old, me))
        assertEquals(3, Clinic(fresh).program(me)!!.limits.maxPairs)
        assertTrue(Clinic(fresh).program(me)!!.locked)
    }

    @Test
    fun aCopyThatFailsHalfwayChangesNothing() = runBlocking<Unit> {
        fill(old, me); fill(fresh, me)
        val before = copyOf(fresh, me)
        // Makes the very last step fail, once everything else has been replaced.
        fresh.openHelper.writableDatabase.execSQL("CREATE TRIGGER no_more BEFORE INSERT ON check_up BEGIN SELECT RAISE(ABORT, 'no'); END")
        assertTrue(runCatching { Backups(fresh).bringBack(me, copyOf(old, me).copy(checkIns = emptyList())) }.isFailure)
        assertEquals(before.copy(savedAt = 0), copyOf(fresh, me).copy(savedAt = 0))
    }
}
