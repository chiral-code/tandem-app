package app.tandem.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.tandem.core.backup.LockedFile
import app.tandem.core.backup.Unlocked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/** What came of opening a copy: its contents, or why not. */
sealed interface OpenedCopy {
    data class Ready(val backup: Backup) : OpenedCopy
    data class No(val why: String) : OpenedCopy
}

/**
 * Saves a locked copy to a file the person picks, and brings one back. The phone's own file picker
 * gives access to that one file, so no storage permission is needed.
 */
class BackupRepository(context: Context) {
    private val context = context.applicationContext

    /** Writes the copy, then reads it back and opens it. Null unless every part of it came back the same. */
    suspend fun save(to: Uri, password: String): Backup? = withContext(Dispatchers.IO) {
        try {
            val s = StorageProvider.get(context)
            val backup = Backups(s.db).read(s.profileId)
            write(to, LockedFile.lock(BackupCodec.encode(backup), password))
            val opened = LockedFile.open(readAll(to) ?: throw IOException("too big"), password)
            if (opened !is Unlocked.Open || BackupCodec.decode(opened.bytes) != backup) throw IOException("came back different")
            backup
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A half-written copy must not be left looking like a good one.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, to) }
            null
        }
    }

    /** The file itself, still locked. Null when it can't be read or is far too big to be a copy. */
    suspend fun fetch(from: Uri): ByteArray? = withContext(Dispatchers.IO) { runCatching { readAll(from) }.getOrNull() }

    suspend fun open(file: ByteArray, password: String): OpenedCopy = withContext(Dispatchers.Default) {
        when (val u = LockedFile.open(file, password)) {
            is Unlocked.Open -> {
                val b = BackupCodec.decode(u.bytes)
                when {
                    b == null -> OpenedCopy.No("This copy opened, but it can't be read. Nothing here has changed.")
                    b.format > Backup.FORMAT -> OpenedCopy.No(NEWER)
                    else -> OpenedCopy.Ready(b)
                }
            }
            Unlocked.WontOpen -> OpenedCopy.No("That password doesn't open this copy. Check it and try again. If you're sure it's right, the file may be damaged.")
            Unlocked.NotACopy -> OpenedCopy.No(NOT_A_COPY)
            Unlocked.FromANewerTandem -> OpenedCopy.No(NEWER)
        }
    }

    /** What is here now, to say what a copy would take the place of. */
    suspend fun here(): Backup = withContext(Dispatchers.IO) { StorageProvider.get(context).let { Backups(it.db).read(it.profileId) } }

    /** All or nothing: false means nothing here has changed. */
    suspend fun bringBack(b: Backup): Boolean = withContext(Dispatchers.IO) {
        try {
            val s = StorageProvider.get(context)
            Backups(s.db).bringBack(s.profileId, b)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun write(to: Uri, bytes: ByteArray) {
        // "wt" empties a file that is being replaced. Some places only know plain "w".
        val out = runCatching { context.contentResolver.openOutputStream(to, "wt") }.getOrNull()
            ?: context.contentResolver.openOutputStream(to, "w") ?: throw IOException("can't write there")
        out.use { it.write(bytes) }
    }

    private fun readAll(from: Uri): ByteArray? {
        val input = context.contentResolver.openInputStream(from) ?: throw IOException("can't read that")
        input.use {
            val all = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = it.read(buffer)
                if (n < 0) return all.toByteArray()
                all.write(buffer, 0, n)
                if (all.size() > BIGGEST) return null
            }
        }
    }

    companion object {
        private const val BIGGEST = 64 * 1024 * 1024
        const val NOT_A_COPY = "That file isn't a copy saved by Tandem. Pick the one that ends in .tandem."
        private const val NEWER = "This copy was saved by a newer Tandem. Update Tandem on this phone, then try again."
    }
}
