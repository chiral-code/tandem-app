package app.tandem.core.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.security.SecureRandom
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** What came of opening a saved copy. */
sealed interface Unlocked {
    class Open(val bytes: ByteArray) : Unlocked

    /** The wrong password, or the file was damaged. There is no telling them apart. */
    data object WontOpen : Unlocked
    data object NotACopy : Unlocked
    data object FromANewerTandem : Unlocked
}

/**
 * A file only its password opens: a header, then the contents, packed and encrypted with AES-GCM.
 * The key is worked out slowly from the password, and any change to the file keeps it from opening.
 */
object LockedFile {
    private val MAGIC = "TANDEM-COPY".toByteArray(Charsets.US_ASCII)
    private const val FORMAT: Byte = 1
    private const val SALT = 16
    private const val IV = 12
    private const val TAG_BITS = 128
    private val HEADER = MAGIC.size + 1 + Int.SIZE_BYTES + SALT + IV

    const val ROUNDS = 600_000
    /** Read from the file, so kept in a range that can't be trivially weak or hang the phone. */
    private val ROUNDS_READ = 1_000..5_000_000

    /** Slow on purpose, so never call it on the screen's own thread. */
    fun lock(contents: ByteArray, password: String, rounds: Int = ROUNDS, random: SecureRandom = SecureRandom()): ByteArray {
        val salt = ByteArray(SALT).also(random::nextBytes)
        val iv = ByteArray(IV).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).put(FORMAT).putInt(rounds).put(salt).put(iv).array()
        val packed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(contents) } }.toByteArray()
        return header + cipher(Cipher.ENCRYPT_MODE, password, salt, iv, rounds, header).doFinal(packed)
    }

    /** Whether this looks like a copy at all, before asking anyone for a password. */
    fun looksRight(file: ByteArray): Boolean =
        file.size > HEADER && MAGIC.indices.all { file[it] == MAGIC[it] }

    fun open(file: ByteArray, password: String): Unlocked {
        if (!looksRight(file)) return Unlocked.NotACopy
        if (file[MAGIC.size] != FORMAT) return if (file[MAGIC.size] > FORMAT) Unlocked.FromANewerTandem else Unlocked.NotACopy
        val header = file.copyOf(HEADER)
        val rest = ByteBuffer.wrap(header, MAGIC.size + 1, HEADER - MAGIC.size - 1)
        val rounds = rest.int
        val salt = ByteArray(SALT).also { rest.get(it) }
        val iv = ByteArray(IV).also { rest.get(it) }
        if (rounds !in ROUNDS_READ || file.size < HEADER + TAG_BITS / 8) return Unlocked.WontOpen
        return try {
            val packed = cipher(Cipher.DECRYPT_MODE, password, salt, iv, rounds, header).doFinal(file, HEADER, file.size - HEADER)
            Unlocked.Open(GZIPInputStream(ByteArrayInputStream(packed)).use { it.readBytes() })
        } catch (_: GeneralSecurityException) {
            Unlocked.WontOpen
        } catch (_: ProviderException) {
            Unlocked.WontOpen // how some phones report a damaged file
        } catch (_: java.io.IOException) {
            Unlocked.WontOpen
        }
    }

    private fun cipher(mode: Int, password: String, salt: ByteArray, iv: ByteArray, rounds: Int, header: ByteArray): Cipher {
        val spec = PBEKeySpec(CopyPassword.forKey(password), salt, rounds, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(header)
        }
    }
}

object CopyPassword {
    const val SHORTEST = 8

    /** Spaces a keyboard adds at the ends don't count. */
    fun tidy(password: String): String = Normalizer.normalize(password, Normalizer.Form.NFC).trim()

    /** What to fix, or null when it is ready to use. */
    fun problem(password: String, again: String): String? = when {
        tidy(password).length < SHORTEST -> "Use at least $SHORTEST letters or numbers. A few words work well."
        tidy(password) != tidy(again) -> "The two passwords don't match yet."
        else -> null
    }

    /** As plain letters and numbers, so every phone works out the same key from accents and emoji. */
    internal fun forKey(password: String): CharArray =
        tidy(password).toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }.toCharArray()
}
