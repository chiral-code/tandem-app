package app.tandem.data.db

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The database passphrase: 32 random bytes, made once on this phone. It is kept
 * on disk only wrapped (AES-GCM) by a key that lives in the Android Keystore and
 * never leaves it. Nothing is backed up, so the database can only be read here.
 */
class DatabaseKey(context: Context) {

    private val file = File(context.noBackupFilesDir, FILE)

    /** The passphrase, making it on first use. Null if a wrapped key is there but can no longer be opened. */
    fun passphrase(): ByteArray? {
        if (!file.exists()) return create()
        return runCatching {
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, wrapKey(create = false) ?: error("no key"), GCMParameterSpec(TAG_BITS, bytes, 0, IV_SIZE))
            cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE)
        }.getOrNull()
    }

    /** Forget the passphrase, after the database itself is gone. */
    fun delete() {
        file.delete()
        runCatching { KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun create(): ByteArray {
        val secret = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey(create = true))
        val sealed = cipher.doFinal(secret)
        val tmp = File(file.parentFile, "$FILE.tmp")
        tmp.writeBytes(cipher.iv + sealed)
        tmp.renameTo(file)
        return secret
    }

    private fun wrapKey(create: Boolean): SecretKey? {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        if (!create) return null
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val FILE = "tandem.key"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "tandem_db_key_wrap"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
    }
}
