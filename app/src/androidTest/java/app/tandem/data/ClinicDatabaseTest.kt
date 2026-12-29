package app.tandem.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.game.Game
import app.tandem.core.log.RoundLine
import app.tandem.core.log.SessionRecord
import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.Effort
import app.tandem.core.program.PinTries
import app.tandem.core.program.ProgramLimits
import app.tandem.data.db.LogMapping
import app.tandem.data.db.NextDayEntity
import app.tandem.data.db.TandemDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ClinicDatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: TandemDatabase
    private var clock = 1_000_000L
    private val clinic by lazy { Clinic(db) { clock } }
    private val me = StorageProvider.ME

    @Before
    fun open() = runBlocking<Unit> {
        db = TandemDatabase.inMemory(context, "test-passphrase".toByteArray())
        StorageProvider.ensureProfile(db)
    }

    @After
    fun close() = db.close()

    /** One of everything a person can make. */
    private suspend fun fill(id: Long, day: String) {
        db.log().upsertCheckIn(LogMapping.checkInRow(CheckIn(day, Energy.LOW, null, savedAtMillis = id), id))
        db.log().upsertSession(LogMapping.sessionRows(SessionRecord(day, 1, 5, 8, savedAtMillis = id, stoppedEarly = true, rounds = listOf(RoundLine(8, 0))), id))
        SettingsRepository.write(db, id) { it.copy(name = "p$id", paceSec = 7).withOptions(app.tandem.core.moves.MoveLevel.BEGINNER, it.options) }
        SavedGames(db.savedGames(), id).save("Game $id", GameSetup.from(Settings()))
        CustomMoveStore(db.customMoves(), id).add(CustomMove(0, "Wave $id", "Wave.", false, Effort.LOWER))
        db.nextDay().put(NextDayEntity(id, day, null, 1))
        db.checkUps().insert(LogMapping.checkUpRow(app.tandem.core.progress.CheckUpResult(day, "march", 20, 18, 1.0, 0.5, id), id))
        db.activities().put(app.tandem.data.db.ActivityEntity(0, id, day, "Gardening", 45, "EASY", id))
        clinic.setProgram(id, ProgramLimits(maxPairs = 2), locked = true)
    }

    /** Rows per table that belong to a profile, found by asking the database which tables have a profileId. */
    private fun rowsOf(id: Long): Map<String, Int> {
        val sql = db.openHelper.readableDatabase
        val tables = mutableListOf<String>()
        sql.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c -> while (c.moveToNext()) tables += c.getString(0) }
        return tables.filter { t ->
            sql.query("PRAGMA table_info(`$t`)").use { c -> generateSequence { if (c.moveToNext()) c.getString(1) else null }.any { it == "profileId" } }
        }.associateWith { t -> sql.query("SELECT COUNT(*) FROM `$t` WHERE profileId = $id").use { c -> c.moveToFirst(); c.getInt(0) } }
    }

    @Test
    fun deletingAProfileLeavesNothingOfItAndTouchesNobodyElse() = runBlocking<Unit> {
        val a = clinic.addProfile("A.B.")!!
        val b = clinic.addProfile("C7")!!
        fill(a, "2026-12-20")
        fill(b, "2026-12-21")
        val before = rowsOf(b)
        assertTrue("every table is covered by this test: $before", before.values.all { it > 0 })
        assertTrue(clinic.deleteProfile(a))
        assertTrue("left behind: ${rowsOf(a)}", rowsOf(a).values.all { it == 0 })
        assertEquals(before, rowsOf(b))
        assertEquals(listOf(me, b), db.profiles().all().map { it.id })
        // The number is never handed out again.
        clinic.deleteProfile(b)
        assertTrue(clinic.addProfile("New")!! > b)
    }

    @Test
    fun clearingAProfileKeepsItsProgram() = runBlocking<Unit> {
        fill(me, "2026-12-20")
        clinic.clear(me)
        assertEquals(mapOf("program" to 1), rowsOf(me).filterValues { it > 0 })
    }

    @Test
    fun theFirstProfileAndTheOneInUseCannotBeDeleted() = runBlocking<Unit> {
        val a = clinic.addProfile("A")!!
        clinic.remember(a)
        assertFalse(clinic.deleteProfile(a))
        assertFalse(clinic.deleteProfile(me))
        assertNull("taken, whatever the case", clinic.addProfile(" a "))
        assertNull(clinic.addProfile("   "))
        assertFalse(clinic.rename(a, "ME"))
        assertTrue(clinic.rename(a, "a"))
    }

    @Test
    fun thePinOpensAndWrongTriesWait() = runBlocking<Unit> {
        assertFalse(clinic.setPin("12"))
        assertFalse(clinic.hasPin())
        assertTrue(clinic.setPin("4821"))
        assertEquals(PinCheck.Right, clinic.check("4821"))
        repeat(PinTries.FREE_TRIES - 1) { assertEquals(PinCheck.Wrong, clinic.check("0000")) }
        assertEquals(PinCheck.Wait(30), clinic.check("0000"))
        assertEquals("even the right PIN waits", PinCheck.Wait(30), clinic.check("4821"))
        clock += 30_000
        assertEquals(PinCheck.Right, clinic.check("4821"))
        assertEquals("a right PIN starts the count again", PinCheck.Wrong, clinic.check("0000"))
        val row = db.device().get()!!
        assertFalse(row.toString().contains("4821"))
    }

    @Test
    fun aProgramSetBehindThePinCannotBeReplacedByACode() = runBlocking<Unit> {
        assertTrue(clinic.setOwnProgram(me, ProgramLimits(maxPairs = 3)))
        assertEquals(Program(ProgramLimits(maxPairs = 3), false), clinic.program(me))
        assertTrue("their own can go again", clinic.setOwnProgram(me, ProgramLimits.NONE))
        assertNull(clinic.program(me))
        clinic.setProgram(me, ProgramLimits(maxPairs = 2), locked = true)
        assertFalse(clinic.setOwnProgram(me, ProgramLimits.NONE))
        assertEquals(2, clinic.program(me)!!.limits.maxPairs)
    }

    @Test
    fun everyOlderDatabaseOpensWithItsLogIntact() = runBlocking<Unit> {
        for (version in 1..9) {
            val name = "upgrade-$version.db"
            context.deleteDatabase(name)
            val key = TandemDatabase.rawKey(ByteArray(32) { it.toByte() })
            val schema = JSONObject(
                InstrumentationRegistry.getInstrumentation().context.assets
                    .open("app.tandem.data.db.TandemDatabase/$version.json").bufferedReader().readText(),
            ).getJSONObject("database")
            val callback = object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                override fun onCreate(db: SupportSQLiteDatabase) {
                    val entities = schema.getJSONArray("entities")
                    for (i in 0 until entities.length()) {
                        val e = entities.getJSONObject(i)
                        fun run(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", e.getString("tableName")))
                        run(e.getString("createSql"))
                        e.optJSONArray("indices")?.let { ix -> for (j in 0 until ix.length()) run(ix.getJSONObject(j).getString("createSql")) }
                    }
                    val setup = schema.getJSONArray("setupQueries")
                    for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
                    db.execSQL("INSERT INTO profile (id, code, created) VALUES (1, 'me', 1)")
                    db.execSQL("INSERT INTO check_in (profileId, date, energy, fog, feelings, savedAt) VALUES (1, '2026-12-19', 'LOW', NULL, '[]', 5)")
                    db.execSQL(
                        "INSERT INTO session (id, profileId, savedAt, date, game, cueLevel, roundsDone, roundsPlanned, cuesDone, stoppedEarly, feltWorse, rating, moves) " +
                            "VALUES (1, 1, 6, '2026-12-19', 'PATTERNS', '', 1, 5, 8, 0, 0, 'EASY', '[]')",
                    )
                    db.execSQL("INSERT INTO round (profileId, sessionId, number, rating, cues, done, skipped) VALUES (1, 1, 1, NULL, 8, 8, 0)")
                }
            }
            SupportOpenHelperFactory(key).create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(callback).build())
                .use { it.writableDatabase }

            val upgraded = androidx.room.Room.databaseBuilder(context, TandemDatabase::class.java, name).openHelperFactory(SupportOpenHelperFactory(key)).build()
            val dao = upgraded.log()
            val log = LogMapping.logData(dao.checkIns(1).first(), dao.sessions(1).first(), dao.rounds(1).first())
            assertEquals("version $version", Energy.LOW, log.checkIns.single().energy)
            val s = log.sessions.single()
            assertEquals(Game.PATTERNS.name, s.game)
            assertEquals(listOf(RoundLine(8, 0)), s.rounds)
            assertNull(s.beatSec)
            assertFalse(Clinic(upgraded).hasPin())
            assertNotNull(Clinic(upgraded).addProfile("A"))
            upgraded.close()
            context.deleteDatabase(name)
        }
    }
}
