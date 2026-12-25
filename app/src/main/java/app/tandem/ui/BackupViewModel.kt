package app.tandem.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.core.backup.LockedFile
import app.tandem.data.Backup
import app.tandem.data.BackupRepository
import app.tandem.data.OpenedCopy
import app.tandem.data.StorageProvider
import app.tandem.data.Backups
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupUi(
    val busy: Boolean = false,
    val message: String? = null,
    /** The copy that was just saved and checked. */
    val saved: Backup? = null,
    /** A file has been picked and waits for its password. */
    val picked: Boolean = false,
    /** An opened copy, waiting for a yes. */
    val opened: Backup? = null,
    /** What is here now, in words, that the copy would replace. */
    val replaces: String? = null,
    val programStays: Boolean = false,
    val broughtBack: Boolean = false,
)

/** Saving a copy and bringing one back. Passwords and opened copies live only in memory, and only while the page is open. */
class BackupViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = BackupRepository(app)
    private val _ui = MutableStateFlow(BackupUi())
    val ui: StateFlow<BackupUi> = _ui.asStateFlow()

    private var password: String? = null
    private var file: ByteArray? = null

    fun say(text: String?) = _ui.update { it.copy(message = text) }

    /** Kept while the phone's file picker is open. */
    fun usePassword(p: String) { password = p; say(null) }

    fun saveTo(to: Uri?) {
        val p = password
        password = null
        if (to == null) return // backed out of the picker
        // The phone closed Tandem behind the picker, and passwords are never written down.
        if (p == null) return say("Tandem had to restart. Please type the password again.")
        work {
            val b = repo.save(to, p)
            _ui.update { it.copy(saved = b, message = if (b == null) "That didn't save. Try another place, such as Downloads on this phone." else null) }
        }
    }

    fun pick(from: Uri?) {
        if (from == null) return
        work {
            file = repo.fetch(from)
            val f = file
            _ui.update {
                when {
                    f == null -> it.copy(picked = false, message = "That file couldn't be read. Try picking it again.")
                    !LockedFile.looksRight(f) -> it.copy(picked = false, message = BackupRepository.NOT_A_COPY)
                    else -> it.copy(picked = true, message = null)
                }
            }
        }
    }

    fun open(p: String) {
        val f = file ?: return
        work {
            when (val o = repo.open(f, p)) {
                is OpenedCopy.No -> say(o.why)
                is OpenedCopy.Ready -> {
                    val here = repo.here().words
                    val s = StorageProvider.get(getApplication())
                    val stays = Backups(s.db).hasLockedProgram(s.profileId)
                    _ui.update { it.copy(opened = o.backup, replaces = here, programStays = stays, message = null) }
                }
            }
        }
    }

    fun bringBack() {
        val b = _ui.value.opened ?: return
        work {
            if (repo.bringBack(b)) {
                file = null
                _ui.update { it.copy(broughtBack = true, message = null) }
            } else say("That didn't work, and nothing here has changed. You can try again.")
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (_ui.value.busy) return
        _ui.update { it.copy(busy = true) }
        viewModelScope.launch { try { block() } finally { _ui.update { it.copy(busy = false) } } }
    }
}
