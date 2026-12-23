package app.tandem.data.legacy

import android.content.Context
import app.tandem.core.log.LogData
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The version 1 log file (log.bin): the whole log as JSON, sealed with AES-GCM.
 * The file is a 12-byte IV followed by the sealed bytes. Read once, to move the
 * log into the database, then deleted.
 */
object LegacyLogFormat {
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(bytes: ByteArray, key: SecretKey): LogData {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_SIZE))
        val plain = cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE)
        return json.decodeFromString(LogData.serializer(), plain.decodeToString())
    }

    /** The same format the old app wrote. Used by tests to make sample files. */
    fun encode(data: LogData, key: SecretKey): ByteArray = encodeJson(json.encodeToString(LogData.serializer(), data), key)

    fun encodeJson(text: String, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(text.encodeToByteArray())
    }
}

/** The old log file in app storage, with its Keystore key. */
class LegacyLogFile(context: Context) {

    val file = File(context.filesDir, "log.bin")

    fun exists(): Boolean = file.exists()

    /** The old log, or null if it can't be read (it is then left in place, untouched). */
    fun read(): LogData? = runCatching { LegacyLogFormat.decode(file.readBytes(), key() ?: error("no key")) }.getOrNull()

    /** The key the old app used, if it is still in the Keystore. */
    fun key(): SecretKey? {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        return (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    fun delete() {
        file.delete()
        File(file.parentFile, "log.bin.tmp").delete()
        runCatching { KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "tandem_log_key"
    }
}
