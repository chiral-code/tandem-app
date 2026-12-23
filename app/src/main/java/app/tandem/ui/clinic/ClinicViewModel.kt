package app.tandem.ui.clinic

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.core.program.Pin
import app.tandem.core.program.ProgramLimits
import app.tandem.data.ClinicRepository
import app.tandem.data.ClinicState
import app.tandem.data.PinCheck
import app.tandem.data.Program
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where someone is inside the clinician area. */
sealed interface ClinicPage {
    data object Profiles : ClinicPage
    data class OneProfile(val id: Long) : ClinicPage
    data class Edit(val id: Long) : ClinicPage
    data class Code(val id: Long) : ClinicPage
    data object NewPin : ClinicPage
}

data class ClinicUi(
    val unlocked: Boolean = false,
    val page: ClinicPage = ClinicPage.Profiles,
    /** The PIN is being worked out. */
    val busy: Boolean = false,
    val message: String? = null,
    /** Seconds until another try is allowed. */
    val wait: Int = 0,
    /** The program of the profile that is open. */
    val program: Program? = null,
    /** The limits being edited, not saved yet. */
    val draft: ProgramLimits = ProgramLimits.NONE,
)

/** The clinician area. It opens with the PIN, and locks itself again. */
class ClinicViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ClinicRepository(app)
    private val _ui = MutableStateFlow(ClinicUi())
    val ui: StateFlow<ClinicUi> = _ui.asStateFlow()

    val state: StateFlow<ClinicState?> = repo.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var idleJob: Job? = null
    private var waitJob: Job? = null
    private var lastTouch = 0L

    fun open() {
        viewModelScope.launch { showWait(repo.clinic().waitSeconds()) }
    }

    /** Any touch keeps the area open a while longer. */
    fun touched() {
        lastTouch = SystemClock.elapsedRealtime()
    }

    fun lock() {
        idleJob?.cancel()
        _ui.update { ClinicUi(wait = it.wait) }
    }

    private fun unlock() {
        touched()
        _ui.update { ClinicUi(unlocked = true) }
        idleJob?.cancel()
        idleJob = viewModelScope.launch {
            while (true) {
                val left = IDLE_MS - (SystemClock.elapsedRealtime() - lastTouch)
                if (left <= 0) break
                delay(left)
            }
            lock()
        }
    }

    fun makePin(pin: String, again: String) {
        val problem = when {
            !Pin.isValid(pin) -> "Use 4 to 8 numbers."
            pin != again -> "The two don't match. Try once more."
            else -> null
        }
        if (problem != null) {
            _ui.update { it.copy(message = problem) }
            return
        }
        work {
            repo.clinic().setPin(pin)
            unlock()
        }
    }

    fun enter(pin: String) = work {
        when (val r = repo.clinic().check(pin)) {
            PinCheck.Right -> unlock()
            PinCheck.Wrong -> _ui.update { it.copy(message = "That isn't the PIN. Try again.") }
            is PinCheck.Wait -> showWait(r.seconds)
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (_ui.value.busy) return
        _ui.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _ui.update { it.copy(busy = false) }
            }
        }
    }

    private fun showWait(seconds: Int) {
        waitJob?.cancel()
        _ui.update { it.copy(wait = seconds, message = null) }
        if (seconds <= 0) return
        waitJob = viewModelScope.launch {
            var left = seconds
            while (left > 0) {
                delay(1000)
                left--
                _ui.update { it.copy(wait = left) }
            }
        }
    }

    fun go(page: ClinicPage) {
        touched()
        _ui.update { it.copy(page = page, message = null) }
        val id = when (page) {
            is ClinicPage.OneProfile -> page.id
            is ClinicPage.Edit -> page.id
            is ClinicPage.Code -> page.id
            else -> return
        }
        viewModelScope.launch {
            val p = repo.clinic().program(id)
            _ui.update { it.copy(program = p, draft = if (page is ClinicPage.Edit) p?.limits ?: ProgramLimits.NONE else it.draft) }
        }
    }

    /** One page back. False when there is nowhere further back inside the area. */
    fun back(): Boolean {
        when (val p = _ui.value.page) {
            ClinicPage.Profiles -> return false
            is ClinicPage.OneProfile, ClinicPage.NewPin -> go(ClinicPage.Profiles)
            is ClinicPage.Edit -> go(ClinicPage.OneProfile(p.id))
            is ClinicPage.Code -> go(ClinicPage.OneProfile(p.id))
        }
        return true
    }

    fun addProfile(code: String) = viewModelScope.launch {
        val id = repo.clinic().addProfile(code)
        if (id == null) _ui.update { it.copy(message = "Pick a code that isn't in use yet.") } else go(ClinicPage.OneProfile(id))
    }

    fun rename(id: Long, code: String) = viewModelScope.launch {
        if (!repo.clinic().rename(id, code)) _ui.update { it.copy(message = "Pick a code that isn't in use yet.") }
    }

    fun delete(id: Long) = viewModelScope.launch {
        if (repo.clinic().deleteProfile(id)) go(ClinicPage.Profiles)
    }

    fun edit(change: (ProgramLimits) -> ProgramLimits) {
        touched()
        _ui.update { it.copy(draft = change(it.draft)) }
    }

    fun saveProgram(id: Long) = viewModelScope.launch {
        repo.clinic().setProgram(id, _ui.value.draft, locked = true)
        go(ClinicPage.OneProfile(id))
    }

    fun removeProgram(id: Long) = viewModelScope.launch {
        repo.clinic().setProgram(id, ProgramLimits.NONE, locked = true)
        go(ClinicPage.OneProfile(id))
    }

    companion object {
        const val IDLE_MS = 3 * 60_000L
    }
}
