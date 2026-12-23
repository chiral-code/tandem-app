package app.tandem.core.program

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** A clinician PIN as it is kept: never the PIN itself, only a slow, salted hash of it. */
class PinHash(val salt: ByteArray, val hash: ByteArray, val rounds: Int)

object Pin {
    val LENGTH = 4..8
    const val ROUNDS = 210_000
    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256

    /** Digits only, 4 to 8 of them. */
    fun isValid(pin: String): Boolean = pin.length in LENGTH && pin.all { it in '0'..'9' }

    /** Slow on purpose (about a second on a phone), so never call it on the screen's own thread. */
    fun hash(pin: String, salt: ByteArray = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes), rounds: Int = ROUNDS): PinHash {
        val spec = PBEKeySpec(pin.toCharArray(), salt, rounds, HASH_BITS)
        try {
            return PinHash(salt, SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, rounds)
        } finally {
            spec.clearPassword()
        }
    }

    fun matches(pin: String, kept: PinHash): Boolean =
        isValid(pin) && MessageDigest.isEqual(hash(pin, kept.salt, kept.rounds).hash, kept.hash)
}

/**
 * Wrong tries and the wait after them. The first few are free, since anyone can mistype. After
 * that each one waits, twice as long each time, up to a quarter of an hour.
 */
data class PinTries(val wrong: Int = 0, val lockedUntil: Long = 0L) {

    fun waitSeconds(now: Long): Int {
        val left = lockedUntil - now
        // A phone clock that was moved back can't turn a short wait into a very long one.
        return if (left <= 0) 0 else ((minOf(left, MAX_WAIT_SEC * 1000L) + 999) / 1000).toInt()
    }

    fun afterWrong(now: Long): PinTries {
        val n = wrong + 1
        if (n < FREE_TRIES) return PinTries(n, 0L)
        val doublings = (n - FREE_TRIES).coerceAtMost(10)
        val wait = minOf(FIRST_WAIT_SEC.toLong() shl doublings, MAX_WAIT_SEC.toLong())
        return PinTries(n, now + wait * 1000)
    }

    companion object {
        const val FREE_TRIES = 5
        const val FIRST_WAIT_SEC = 30
        const val MAX_WAIT_SEC = 15 * 60
    }
}
