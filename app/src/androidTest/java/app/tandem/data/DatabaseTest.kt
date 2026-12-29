package app.tandem.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.log.LogData
import app.tandem.core.log.RoundLine
import app.tandem.core.log.SessionRecord
import app.tandem.data.db.LogMapping
import app.tandem.data.db.TandemDatabase
import app.tandem.data.legacy.LegacyLogFile
import app.tandem.data.legacy.LegacyLogFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import javax.crypto.KeyGenerator

@RunWith(AndroidJUnit4::class)
class DatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: TandemDatabase
    private val me = StorageProvider.ME

    @Before
    fun open() = runBlocking<Unit> {
        db = TandemDatabase.inMemory(context, "test-passphrase".toByteArray())
        StorageProvider.ensureProfile(db)
    }

    @After
    fun close() = db.close()

    private suspend fun log(): LogData {
        val dao = db.log()
        return LogMapping.logData(dao.checkIns(me).first(), dao.sessions(me).first(), dao.rounds(me).first())
    }

    @Test
    fun levelOptionsMoveOutOfTheSettingsText() = runBlocking<Unit> {
        // What database version 2 stored: level options inside the settings text.
        val old = "{\"onboarded\":true,\"paceSec\":6,\"levelOptions\":{\"GENTLE\":" +
            "{\"stance\":\"SEATED\",\"jumping\":false,\"library\":\"REHAB_ONLY\",\"equipment\":\"HOME\"}}}"
        db.settings().put(app.tandem.data.db.ProfileSettingsEntity(me, old, 1))
        StorageProvider.moveLevelOptions(db, me)
        StorageProvider.moveLevelOptions(db, me) // a second run changes nothing
        val s = SettingsRepository.read(db, me)
        assertTrue(s.onboarded)
        assertEquals(6, s.paceSec)
        val gentle = s.levelOptions.getValue(app.tandem.core.moves.MoveLevel.GENTLE)
        assertEquals(app.tandem.core.moves.Stance.SEATED, gentle.stance)
        assertEquals(app.tandem.core.moves.Equipment.HOME, gentle.equipment)
        assertFalse("levelOptions" in db.settings().get(me)!!.json)
        // Changing one level writes just that row.
        SettingsRepository.write(db, me) { it.withOptions(app.tandem.core.moves.MoveLevel.BEGINNER, gentle) }
        assertEquals(2, db.levelOptions().all(me).size)
    }
    @Test
    fun savedGamesKeepTheirSetup() = runBlocking<Unit> {
        val store = SavedGames(db.savedGames(), me)
        val setup = GameSetup.from(Settings(paceSec = 6))
        val id = store.save("Evening", setup)
        assertEquals(listOf("Evening"), store.games.first().map { it.name })
        assertTrue(store.matching(setup) != null)
        store.rename(id, "Evening, slow")
        assertEquals("Evening, slow", store.all().single().name)
        assertEquals(6, store.all().single().setup.paceSec)
        store.delete(id)
        assertTrue(store.all().isEmpty())
    }
    @Test
    fun customMovesAreKeptAndDeleted() = runBlocking<Unit> {
        val store = CustomMoveStore(db.customMoves(), me)
        val id = store.add(app.tandem.core.moves.CustomMove(0, "Wave", "Wave one arm, slowly.", false, app.tandem.core.moves.Effort.LOWER))
        assertEquals(null, store.add(app.tandem.core.moves.CustomMove(0, " ", "x", false, app.tandem.core.moves.Effort.LOWER)))
        val saved = store.moves.first().single()
        assertEquals(id, app.tandem.core.moves.CustomMoves.idFor(saved.id))
        assertEquals("Wave", saved.name)
        store.delete(saved.id)
        assertTrue(store.moves.first().isEmpty())
    }
    @Test
    fun answersFromBeforeLaterDaysWereAskedAreKept() = runBlocking<Unit> {
        // The table as version 10 had it, with one answer, in a real encrypted file.
        val secret = ByteArray(32) { 7 }
        context.deleteDatabase(TandemDatabase.NAME + "-old")
        fun open() = Room.databaseBuilder(context, TandemDatabase::class.java, TandemDatabase.NAME + "-old")
            .openHelperFactory(SupportOpenHelperFactory(TandemDatabase.rawKey(secret))).build()
        open().apply {
            openHelper.writableDatabase.run {
                execSQL("DROP TABLE activity") // added in version 12
                execSQL("DROP TABLE next_day_check")
                execSQL("CREATE TABLE next_day_check (profileId INTEGER NOT NULL, sessionDate TEXT NOT NULL, answer TEXT, savedAt INTEGER NOT NULL, PRIMARY KEY(profileId, sessionDate))")
                execSQL("INSERT INTO next_day_check VALUES (1, '2026-12-20', 'WORSE', 5)")
                execSQL("UPDATE room_master_table SET identity_hash = 'eb1d40de627fd4288bb46b230b7829ac'")
                execSQL("PRAGMA user_version = 10")
            }
            close()
        }
        val now = open()
        try {
            assertEquals(app.tandem.data.db.NextDayEntity(1, "2026-12-20", "WORSE", 5, dayAfter = 1), now.nextDay().observe(1).first().single())
            now.nextDay().put(app.tandem.data.db.NextDayEntity(1, "2026-12-20", "FINE", 6, dayAfter = 2))
            assertEquals(2, now.nextDay().observe(1).first().size)
            now.activities().put(app.tandem.data.db.ActivityEntity(0, 1, "2026-12-21", "Gardening", null, null, 7))
            assertEquals("Gardening", now.activities().observe(1).first().single().what)
        } finally {
            now.close()
            context.deleteDatabase(TandemDatabase.NAME + "-old")
        }
    }

    @Test
    fun oneCheckInPerDay() = runBlocking<Unit> {
        db.log().upsertCheckIn(LogMapping.checkInRow(CheckIn("2026-12-21", Energy.LOW, null, savedAtMillis = 1), me))
        db.log().upsertCheckIn(LogMapping.checkInRow(CheckIn("2026-12-21", Energy.GOOD, Fog.CLEAR, savedAtMillis = 2), me))
        db.log().upsertCheckIn(LogMapping.checkInRow(CheckIn("2026-12-22", Energy.SOME, null, savedAtMillis = 3), me))
        val checkIns = log().checkIns
        assertEquals(2, checkIns.size)
        assertEquals(Energy.GOOD, checkIns.first { it.date == "2026-12-21" }.energy)
    }

    @Test
    fun savingASessionAgainReplacesItAndItsRounds() = runBlocking<Unit> {
        val first = SessionRecord("2026-12-21", 1, 5, 8, game = "PATTERNS", savedAtMillis = 100, rounds = listOf(RoundLine(8, 0)))
        db.log().upsertSession(LogMapping.sessionRows(first, me))
        val rated = first.copy(roundsDone = 2, cuesDone = 15, rounds = listOf(RoundLine(8, 0), RoundLine(7, 1)), stoppedEarly = true)
        db.log().upsertSession(LogMapping.sessionRows(rated, me))
        val sessions = log().sessions
        assertEquals(listOf(rated), sessions)
        assertEquals(1, db.log().stops(me).first().size)
    }

    @Test
    fun legacyLogFileMovesInOnceAndIsDeleted() = runBlocking<Unit> {
        // Seal a sample log the way version 1 did, with a key in the Keystore under its alias.
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, LegacyLogFile.KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(LegacyLogFile.ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        val key = generator.generateKey()
        val sample = LogData(
            checkIns = listOf(CheckIn("2026-12-19", Energy.GOOD, Fog.CLEAR, savedAtMillis = 10), CheckIn("2026-12-20", null, Fog.FOGGY, savedAtMillis = 20)),
            sessions = listOf(SessionRecord("2026-12-19", 5, 5, 38, game = "COLORED_SHAPES", savedAtMillis = 11, moves = listOf("Side steps"), minutes = 9)),
        )
        val legacy = LegacyLogFile(context)
        legacy.file.writeBytes(LegacyLogFormat.encode(sample, key))

        StorageProvider.importLegacyLog(context, db, me)
        assertFalse(legacy.exists())
        assertEquals(sample.checkIns, log().checkIns)
        assertEquals(sample.sessions, log().sessions)

        // An interrupted first run re-imports nothing twice.
        val again = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, LegacyLogFile.KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(LegacyLogFile.ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
        legacy.file.writeBytes(LegacyLogFormat.encode(sample, again))
        StorageProvider.importLegacyLog(context, db, me)
        assertEquals(2, log().checkIns.size)
        assertEquals(1, log().sessions.size)
    }

    @Test
    fun theFileOnDiskIsEncrypted() = runBlocking<Unit> {
        val name = "encryption-check.db"
        context.deleteDatabase(name)
        val file = Room.databaseBuilder(context, TandemDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory("a-passphrase".toByteArray()))
            .build()
        StorageProvider.ensureProfile(file)
        file.log().upsertCheckIn(LogMapping.checkInRow(CheckIn("2026-12-21", Energy.SOME, null, savedAtMillis = 5), me))
        file.close()
        val bytes = context.getDatabasePath(name).readBytes()
        val header = bytes.copyOfRange(0, 16).decodeToString()
        assertFalse("plain SQLite header found", header.startsWith("SQLite format 3"))
        assertFalse(String(bytes, Charsets.ISO_8859_1).contains("2026-12-21"))
        context.deleteDatabase(name)
    }

    @Test
    fun clearingEmptiesEveryTable() = runBlocking<Unit> {
        db.log().upsertCheckIn(LogMapping.checkInRow(CheckIn("2026-12-21", Energy.SOME, null, savedAtMillis = 5), me))
        db.log().upsertSession(LogMapping.sessionRows(SessionRecord("2026-12-21", 1, 5, 8, savedAtMillis = 6), me))
        db.clearAllTables()
        assertTrue(log().checkIns.isEmpty())
        assertTrue(log().sessions.isEmpty())
        assertTrue(db.profiles().all().isEmpty())
    }
}
