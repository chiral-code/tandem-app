package app.tandem.data

import android.content.Context
import androidx.room.withTransaction
import app.tandem.core.program.Pin
import app.tandem.core.program.PinHash
import app.tandem.core.program.PinTries
import app.tandem.core.program.ProgramLimits
import app.tandem.data.db.DeviceEntity
import app.tandem.data.db.ProfileEntity
import app.tandem.data.db.ProgramEntity
import app.tandem.data.db.TandemDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** A profile on this device: a code or initials, never a name. */
data class Profile(val id: Long, val code: String)

/** The program for one profile. [locked] means it was set behind the PIN, so changing it needs the PIN. */
data class Program(val limits: ProgramLimits, val locked: Boolean)

data class ClinicState(val hasPin: Boolean, val profiles: List<Profile>, val inUse: Long)

sealed interface PinCheck {
    data object Right : PinCheck
    data object Wrong : PinCheck
    data class Wait(val seconds: Int) : PinCheck
}

/** Program limits as text for the database. Text that can't be read means no limits were ever set. */
object ProgramStore {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = false
    }

    fun encode(l: ProgramLimits): String = json.encodeToString(ProgramLimits.serializer(), l.sane())

    fun decode(text: String): ProgramLimits? =
        runCatching { json.decodeFromString(ProgramLimits.serializer(), text).sane() }.getOrNull()
}

/** Profiles, the clinician PIN and programs, over an open database. */
class Clinic(private val db: TandemDatabase, private val now: () -> Long = System::currentTimeMillis) {

    private suspend fun device(): DeviceEntity = db.device().get() ?: DeviceEntity()

    // --- PIN ---

    suspend fun hasPin(): Boolean = device().pinHash != null

    suspend fun setPin(pin: String): Boolean {
        if (!Pin.isValid(pin)) return false
        val h = withContext(Dispatchers.Default) { Pin.hash(pin) }
        db.device().put(device().copy(pinSalt = hex(h.salt), pinHash = hex(h.hash), pinRounds = h.rounds, wrongTries = 0, lockedUntil = 0))
        return true
    }

    suspend fun waitSeconds(): Int = device().let { PinTries(it.wrongTries, it.lockedUntil).waitSeconds(now()) }

    /**
     * The try is written down as wrong before the PIN is worked out, and cleared only if it was
     * right, so closing the app halfway through never gives a free try.
     */
    suspend fun check(pin: String): PinCheck = checking.withLock {
        val d = device()
        val tries = PinTries(d.wrongTries, d.lockedUntil)
        tries.waitSeconds(now()).let { if (it > 0) return PinCheck.Wait(it) }
        val kept = PinHash(unhex(d.pinSalt ?: return PinCheck.Wrong), unhex(d.pinHash ?: return PinCheck.Wrong), d.pinRounds)
        val next = tries.afterWrong(now())
        db.device().put(d.copy(wrongTries = next.wrong, lockedUntil = next.lockedUntil))
        if (withContext(Dispatchers.Default) { Pin.matches(pin, kept) }) {
            db.device().put(device().copy(wrongTries = 0, lockedUntil = 0))
            return PinCheck.Right
        }
        return next.waitSeconds(now()).let { if (it > 0) PinCheck.Wait(it) else PinCheck.Wrong }
    }

    // --- Profiles ---

    /** Null when the code is blank or already taken. */
    suspend fun addProfile(code: String): Long? = db.withTransaction {
        val clean = cleanCode(code)
        val all = db.profiles().all()
        if (clean.isEmpty() || all.any { it.code.equals(clean, ignoreCase = true) }) return@withTransaction null
        // Never an id that was used before on this device, so nothing old can turn up under it.
        val id = maxOf(all.maxOf { it.id }, device().lastProfileId) + 1
        db.profiles().insert(ProfileEntity(id, clean, now()))
        db.device().put(device().copy(lastProfileId = id))
        id
    }

    suspend fun rename(id: Long, code: String): Boolean = db.withTransaction {
        val clean = cleanCode(code)
        if (clean.isEmpty() || db.profiles().all().any { it.id != id && it.code.equals(clean, ignoreCase = true) }) return@withTransaction false
        db.profiles().rename(id, clean)
        true
    }

    /** Deletes a profile and every row it has. The first profile, and the one in use, stay. */
    suspend fun deleteProfile(id: Long): Boolean = db.withTransaction {
        if (id == StorageProvider.ME || id == device().activeProfile) return@withTransaction false
        db.erase().everythingOf(id)
        db.erase().program(id)
        db.erase().profile(id)
        true
    }

    /** Everything one person recorded and set up. Their program and code stay. */
    suspend fun clear(id: Long) = db.withTransaction { db.erase().everythingOf(id) }

    suspend fun remember(inUse: Long) = db.device().put(device().copy(activeProfile = inUse))

    // --- Programs ---

    suspend fun program(profileId: Long): Program? = db.programs().get(profileId)?.let(::read)

    fun observeProgram(profileId: Long): Flow<Program?> = db.programs().observe(profileId).map { it?.let(::read) }

    /** One program per profile: a new one takes the old one's place. No limits at all means no program. */
    suspend fun setProgram(profileId: Long, limits: ProgramLimits, locked: Boolean) = db.withTransaction {
        db.erase().program(profileId)
        val l = limits.sane()
        if (!l.isOpen) db.programs().insert(ProgramEntity(0, profileId, "Program", ProgramStore.encode(l), now(), locked))
    }

    /** Someone may add or remove a program themself, but never one that was set behind the PIN. */
    suspend fun setOwnProgram(profileId: Long, limits: ProgramLimits): Boolean = db.withTransaction {
        if (program(profileId)?.locked == true) return@withTransaction false
        setProgram(profileId, limits, locked = false)
        true
    }

    private fun read(row: ProgramEntity): Program? = ProgramStore.decode(row.setup)?.let { Program(it, row.locked) }

    companion object {
        const val CODE_MAX = 12
        private val checking = Mutex()

        fun cleanCode(code: String): String = code.trim().replace(Regex("\\s+"), " ").take(CODE_MAX).trim()

        internal fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
        internal fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
}

/** The same, for the app: opens the database, and follows whichever profile is in use. */
class ClinicRepository(context: Context) {
    private val context = context.applicationContext

    private suspend fun storage() = StorageProvider.get(context)

    suspend fun clinic() = Clinic(storage().db)

    suspend fun profileInUse(): Long = storage().profileId

    val state: Flow<ClinicState> = flow {
        val s = storage()
        emitAll(
            combine(s.db.device().observe(), s.db.profiles().observe(), s.profile) { d, rows, inUse ->
                ClinicState(d?.pinHash != null, rows.map { Profile(it.id, if (it.id == StorageProvider.ME && it.code == "me") "Me" else it.code) }, inUse)
            },
        )
    }.flowOn(Dispatchers.Default)

    suspend fun switchTo(id: Long) {
        val s = storage()
        if (s.db.profiles().all().none { it.id == id }) return
        Clinic(s.db).remember(id)
        s.use(id)
    }
}
