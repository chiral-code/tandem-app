package app.tandem.data

import android.content.Context
import androidx.room.withTransaction
import app.tandem.data.db.DatabaseKey
import app.tandem.data.db.LogMapping
import app.tandem.data.db.ProfileEntity
import app.tandem.data.db.TandemDatabase
import app.tandem.data.db.ProfileSettingsEntity
import app.tandem.data.legacy.LegacyLogFile
import app.tandem.data.legacy.LegacySettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The open database and the profile in use. */
class Storage(val db: TandemDatabase, profileId: Long) {
    private val inUse = MutableStateFlow(profileId)

    /** Follows a switch to another profile. Anything shown on screen should follow this. */
    val profile: StateFlow<Long> = inUse.asStateFlow()

    /** The profile in use right now, for a single read or write. */
    val profileId: Long get() = inUse.value

    fun use(id: Long) { inUse.value = id }
}

object StorageProvider {
    /** The first profile: whoever set the app up. A clinician can add more. */
    const val ME = 1L

    private val mutex = Mutex()

    @Volatile
    private var instance: Storage? = null

    suspend fun get(context: Context): Storage = instance ?: mutex.withLock {
        instance ?: withContext(Dispatchers.IO) { open(context.applicationContext) }.also { instance = it }
    }

    private suspend fun open(context: Context): Storage {
        val db = openDatabase(context)
        ensureProfile(db)
        importLegacyLog(context, db, ME)
        importLegacySettings(context, db, ME)
        moveLevelOptions(db, ME)
        val last = db.device().get()?.activeProfile ?: ME
        return Storage(db, if (db.profiles().all().any { it.id == last }) last else ME)
    }

    /**
     * One time: moves the version 1 settings (DataStore) into the profile, then clears
     * and deletes the old file. Settings already in the profile are kept as they are.
     */
    suspend fun importLegacySettings(context: Context, db: TandemDatabase, profileId: Long) {
        val legacy = LegacySettingsStore(context)
        if (!legacy.exists()) return
        if (db.settings().get(profileId) == null) {
            val old = legacy.read()
            db.settings().put(ProfileSettingsEntity(profileId, SettingsCodec.encode(old), System.currentTimeMillis()))
            db.levelOptions().put(LevelOptionsRows.toRows(profileId, old.levelOptions))
        }
        legacy.clear()
    }

    /**
     * One time: database version 2 kept level options inside the settings text. They move
     * to the level_options table (rows already there win) and the text is written without them.
     */
    suspend fun moveLevelOptions(db: TandemDatabase, profileId: Long) {
        val row = db.settings().get(profileId) ?: return
        val old = SettingsCodec.oldLevelOptions(row.json) ?: return
        db.withTransaction {
            val have = db.levelOptions().all(profileId).map { it.level }.toSet()
            db.levelOptions().put(LevelOptionsRows.toRows(profileId, old.filterKeys { it.name !in have }))
            db.settings().put(row.copy(json = SettingsCodec.encode(SettingsCodec.decode(row.json))))
        }
    }

    suspend fun ensureProfile(db: TandemDatabase) {
        db.profiles().insert(ProfileEntity(ME, code = "me", created = System.currentTimeMillis()))
    }

    /**
     * Opens the encrypted database. If its key can no longer be unwrapped (which
     * should not happen, since nothing is backed up or moved), the unreadable file
     * is removed and a fresh one made, rather than leaving the app unable to start.
     */
    private fun openDatabase(context: Context): TandemDatabase {
        val key = DatabaseKey(context)
        fun fresh(): TandemDatabase {
            context.deleteDatabase(TandemDatabase.NAME)
            key.delete()
            return TandemDatabase.open(context, key.passphrase() ?: error("database key"))
        }
        val passphrase = key.passphrase() ?: return fresh()
        val db = TandemDatabase.open(context, passphrase)
        return runCatching { db.openHelper.writableDatabase; db }.getOrElse {
            db.close()
            fresh()
        }
    }

    /**
     * One time: moves the version 1 log file (check-ins, feelings, sessions, minutes
     * and moves) into the database, in one transaction, then deletes the old file and
     * its key. Rows already imported are skipped, so a second run after an interrupted
     * first one adds nothing twice.
     */
    suspend fun importLegacyLog(context: Context, db: TandemDatabase, profileId: Long) {
        val legacy = LegacyLogFile(context)
        if (!legacy.exists()) return
        val data = legacy.read() ?: return
        db.log().importAll(
            checkIns = data.checkIns.map { LogMapping.checkInRow(it, profileId) },
            sessions = data.sessions.map { LogMapping.sessionRows(it, profileId) },
        )
        legacy.delete()
    }

    /** Delete all: every table emptied (and the file compacted), then the default profile made again. */
    suspend fun wipe(context: Context) {
        val s = get(context)
        withContext(Dispatchers.IO) {
            s.db.clearAllTables()
            LegacyLogFile(context).delete()
        }
        LegacySettingsStore(context).let { if (it.exists()) it.clear() }
        ensureProfile(s.db)
        s.use(ME)
    }
}
