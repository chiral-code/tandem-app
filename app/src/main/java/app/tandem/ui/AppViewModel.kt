package app.tandem.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.audio.Speaker
import app.tandem.core.checkin.AfterAsk
import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.NextDay
import app.tandem.core.checkin.ProtectEnergy
import app.tandem.core.session.Suggestion
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import app.tandem.core.log.ActivityRecord
import app.tandem.core.log.LogData
import app.tandem.core.log.SessionRecord
import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.CustomMoves
import app.tandem.core.moves.Move
import app.tandem.data.CustomMoveStore
import app.tandem.data.DesignedGame
import app.tandem.core.session.AdjustedPlan
import app.tandem.core.session.DayAdjuster
import app.tandem.core.session.SessionGoal
import app.tandem.core.session.SessionPlan
import app.tandem.data.LogRepository
import app.tandem.data.MoveRepository
import app.tandem.data.Settings
import app.tandem.data.SettingsRepository
import app.tandem.data.GameSetup
import app.tandem.data.SavedGame
import app.tandem.data.SavedGames
import app.tandem.data.StorageProvider
import app.tandem.data.ClinicRepository
import app.tandem.data.InUse
import app.tandem.data.Program
import app.tandem.data.allowed
import app.tandem.data.apply
import app.tandem.data.db.LogMapping
import app.tandem.core.program.ProgramLimits
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

/** App-wide state: settings, the private log, the move library and today's plan. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val settingsRepo = SettingsRepository(app)
    val logRepo = LogRepository(app)
    val moveRepo = MoveRepository(app)

    /** The profile in use, its settings and its program. Null until the first read from disk. */
    private val inUse = MutableStateFlow<InUse?>(null)

    /** Changes shown but not saved yet. What comes back from disk meanwhile is already out of date. */
    private var saving = 0
    private var fromDisk: InUse? = null

    /** Always inside the program, if there is one. Null at first, so the first frame is never the wrong theme. */
    val settings: StateFlow<Settings?> = inUse.map { it?.settings }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val program: StateFlow<Program?> = inUse.map { it?.program }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val limits: ProgramLimits get() = inUse.value?.program?.limits ?: ProgramLimits.NONE

    val clinicRepo = ClinicRepository(app)

    /** Behind the PIN only. Runs [then] once the next person's own settings are the ones on screen. */
    fun switchProfile(id: Long, then: () -> Unit) {
        viewModelScope.launch {
            // Anything still being saved belongs to the last person, so it is finished first.
            while (saving > 0) kotlinx.coroutines.delay(20)
            clinicRepo.switchTo(id)
            inUse.first { it?.profileId == id }
            _today.value = null
            sessionPlan = null
            _todayMinutes.value = null
            amountDate = null
            then()
        }
    }

    /** A saved copy took the place of what was here, so nothing worked out from the old data is kept. */
    fun broughtBack(then: () -> Unit) {
        viewModelScope.launch {
            _today.value = null
            sessionPlan = null
            _todayMinutes.value = null
            amountDate = null
            // The screen follows the database; wait for it, so nobody lands in setup they already did.
            kotlinx.coroutines.withTimeoutOrNull(3_000) { inUse.first { it?.settings?.onboarded == true } }
            then()
        }
    }

    /** Someone's own program, from a code. Never replaces one set behind the PIN. */
    fun setOwnProgram(limits: ProgramLimits) {
        viewModelScope.launch { clinicRepo.clinic().setOwnProgram(clinicRepo.profileInUse(), limits) }
    }

    val log: StateFlow<LogData> = logRepo.data

    private val baseMoves = MutableStateFlow<List<Move>>(emptyList())

    /** Someone's own moves, newest last. */
    val customMoves: StateFlow<List<CustomMove>> = kotlinx.coroutines.flow.flow {
        val s = StorageProvider.get(getApplication())
        emitAll(s.profile.flatMapLatest { CustomMoveStore(s.db.customMoves(), it).moves })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Their own moves first, then the Tandem set and the imported library. */
    val moves: StateFlow<List<Move>> = kotlinx.coroutines.flow.combine(baseMoves, customMoves) { base, own ->
        own.map(CustomMoves::toMove) + base
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _today = MutableStateFlow<AdjustedPlan?>(null)
    val today: StateFlow<AdjustedPlan?> = _today.asStateFlow()

    /** The plan the next session uses. */
    var sessionPlan: SessionPlan? = null
        private set

    init {
        viewModelScope.launch {
            settingsRepo.inUse.collect {
                fromDisk = it
                if (saving == 0) inUse.value = it
            }
        }
        viewModelScope.launch { logRepo.load() }
        viewModelScope.launch { baseMoves.value = moveRepo.all() }
    }

    /** True when the app has just opened and the home character hasn't said hello yet. */
    private val _greetPending = MutableStateFlow(false)
    val greetPending: StateFlow<Boolean> = _greetPending.asStateFlow()

    private var speaker: Speaker? = null

    private val _linkWaiting = MutableStateFlow<String?>(null)

    /** A game link that was just opened, until a screen takes it. */
    val linkWaiting: StateFlow<String?> = _linkWaiting.asStateFlow()

    fun linkOpened(link: String) {
        if (app.tandem.data.GameLink.open(link) != null) _linkWaiting.value = link
    }

    fun linkTaken() { _linkWaiting.value = null }

    /** Called each time the app comes to the front. */
    fun appOpened() { _greetPending.value = true }

    /** The home screen has greeted; [spoken] when the line should also be said aloud. */
    fun greeted(line: String, spoken: Boolean) {
        _greetPending.value = false
        if (spoken) (speaker ?: Speaker(getApplication()).also { speaker = it }).say(line)
    }

    override fun onCleared() {
        speaker?.shutdown()
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        // Shown right away, so quick taps on plus and minus each count, then saved in order.
        inUse.update { it?.copy(settings = limits.apply(transform(it.settings))) }
        saving++
        viewModelScope.launch {
            try {
                settingsRepo.update(transform)
            } finally {
                saving--
                if (saving == 0 && fromDisk?.profileId != inUse.value?.profileId) inUse.value = fromDisk
            }
        }
    }

    fun usualPlan(s: Settings) = limits.limit(s.usualPlan())

    /** Saved games, oldest first. */
    val savedGames: StateFlow<List<SavedGame>> = kotlinx.coroutines.flow.flow {
        val s = StorageProvider.get(getApplication())
        emitAll(s.profile.flatMapLatest { SavedGames(s.db.savedGames(), it).games })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private suspend fun store(): SavedGames {
        val s = StorageProvider.get(getApplication())
        return SavedGames(s.db.savedGames(), s.profileId)
    }

    private suspend fun customStore(): CustomMoveStore {
        val s = StorageProvider.get(getApplication())
        return CustomMoveStore(s.db.customMoves(), s.profileId)
    }

    fun addCustomMove(move: CustomMove) {
        viewModelScope.launch { customStore().add(move) }
    }

    /** Keys that used the move go back to their gentle starting move. */
    fun deleteCustomMove(id: Long) {
        val moveId = CustomMoves.idFor(id)
        viewModelScope.launch {
            customStore().delete(id)
            settingsRepo.update { s ->
                s.copy(slotMoves = s.slotMoves.mapIndexed { i, m -> if (m == moveId) app.tandem.core.moves.SlotDefaults.moves[i] else m })
            }
        }
    }

    private val nextDayRows = kotlinx.coroutines.flow.flow {
        val s = StorageProvider.get(getApplication())
        emitAll(s.profile.flatMapLatest { s.db.nextDay().observe(it) })
    }

    /** "How did yesterday's session sit with you?", or a later day while protecting energy. Null when nothing is due. */
    val nextDayDue: StateFlow<AfterAsk?> = kotlinx.coroutines.flow.combine(log, nextDayRows, settings) { l, rows, s ->
        ProtectEnergy.ask(LocalDate.now(), l.sessions.map { it.date }, LogMapping.afterDays(rows), s?.protectEnergy == true)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Saves the answer (null when skipped) and returns any gentler-next-time offer. */
    fun answerNextDay(ask: AfterAsk, answer: Afterward?): Suggestion {
        viewModelScope.launch {
            val s = StorageProvider.get(getApplication())
            s.db.nextDay().put(app.tandem.data.db.NextDayEntity(s.profileId, ask.sessionDate, answer?.name, System.currentTimeMillis(), ask.dayAfter))
        }
        val st = settings.value ?: return Suggestion.None
        return limits.allowed(NextDay.suggestion(answer, st.game, st.repsChallenge), st)
    }

    fun saveGame(name: String, setup: GameSetup) {
        viewModelScope.launch { if (store().matching(setup) == null) store().save(name, setup) }
    }

    fun renameGame(id: Long, name: String) {
        viewModelScope.launch { store().rename(id, name) }
    }

    fun deleteGame(id: Long) {
        viewModelScope.launch { store().delete(id) }
    }

    /**
     * Loads a saved game into the settings, then [then] once the settings show it, so the
     * check-in and session that follow use it. The check-in still fits it to the day.
     */
    fun playSaved(game: SavedGame, then: () -> Unit) =
        // An amount already picked today goes before the number the game was saved with.
        play(if (amountDate == LocalDate.now()) game.setup.copy(cues = null) else game.setup, then)

    /** A game from a QR code or a link. If it has a number of cues, "How much today?" starts there. */
    fun playLoaded(game: DesignedGame, then: () -> Unit) {
        if (game.setup.cues != null) { _todayMinutes.value = null; amountDate = null }
        viewModelScope.launch { play(bring(game), then) }
    }

    /** Keeps a game from a code with the saved games. */
    fun saveDesigned(game: DesignedGame) {
        viewModelScope.launch {
            val setup = bring(game)
            if (store().matching(setup) == null) store().save(game.name, setup)
        }
    }

    /**
     * The game's setup, ready for this phone. Exercises written for it join this person's own moves,
     * unless their program picks the exercises.
     */
    private suspend fun bring(game: DesignedGame): GameSetup {
        val library = moveRepo.all()
        val own = customStore()
        suspend fun here() = (own.moves.first().map(CustomMoves::toMove) + library).associateBy { it.id }
        if (limits.moves == null) game.newMoves(here()).forEach { own.add(it) }
        val now = here()
        // The next screen names every exercise, so it waits until it can.
        withTimeoutOrNull(2_000) { moves.first { list -> list.size >= now.size } }
        return game.on(now)
    }

    fun play(setup: GameSetup, then: () -> Unit) {
        viewModelScope.launch {
            settingsRepo.update { setup.applyTo(it) }
            // Inside a program a saved game may load a little gentler than it was saved.
            withTimeoutOrNull(2_000) { settings.first { it != null && GameSetup.from(limits.apply(setup.applyTo(it))).same(GameSetup.from(it)) } }
            then()
        }
    }

    /** Games already played, from the private log. Used only to suggest something new. */
    fun playedGames(): Set<Game> = log.value.sessions.mapNotNull { r -> Game.entries.firstOrNull { it.name == r.game } }.toSet()

    /** Today's check-in, if one was saved (on Home or before a session). */
    fun todayCheckIn(): CheckIn? = log.value.checkIns.filter { it.date == LocalDate.now().toString() }.maxByOrNull { it.savedAtMillis }

    /** "How are you arriving today?" on Home. Saved as soon as it changes; one check-in per day. */
    fun saveArriving(energy: Energy?, fog: Fog?, feelings: List<Feeling>) {
        val record = CheckIn(LocalDate.now().toString(), energy, fog, feelings, System.currentTimeMillis())
        viewModelScope.launch { logRepo.upsertCheckIn(record) }
    }

    /** "How much today?", when it is a time. Only for today. A number of cues is kept in the settings. */
    private val _todayMinutes = MutableStateFlow<SessionGoal.Minutes?>(null)
    val todayMinutes: StateFlow<SessionGoal.Minutes?> = _todayMinutes.asStateFlow()

    /** The day an amount was last picked, or null. */
    private var amountDate: LocalDate? = null

    fun setTodayGoal(goal: SessionGoal?) {
        amountDate = LocalDate.now()
        _todayMinutes.value = goal as? SessionGoal.Minutes
        if (goal !is SessionGoal.Minutes) updateSettings { it.copy(cues = (goal as? SessionGoal.Cues)?.count) }
    }

    fun goalForToday(): SessionGoal? =
        _todayMinutes.value?.takeIf { amountDate == LocalDate.now() } ?: SessionGoal.cues(settings.value?.cues)

    /** Save a check-in (if anything was picked) and fit today's session to it. Keeps any feeling words from Home. */
    fun checkIn(energy: Energy?, fog: Fog?, save: Boolean = true) {
        val s = settings.value ?: return
        if (save && (energy != null || fog != null)) {
            val feelings = todayCheckIn()?.feelings.orEmpty()
            val record = CheckIn(LocalDate.now().toString(), energy, fog, feelings, System.currentTimeMillis())
            viewModelScope.launch { logRepo.upsertCheckIn(record) }
        }
        val adjusted = limits.limit(DayAdjuster.adjust(usualPlan(s), energy, fog))
        _today.value = adjusted
        sessionPlan = adjusted.plan
    }

    fun useUsualPlan() {
        settings.value?.let { sessionPlan = usualPlan(it) }
    }

    fun useAdjustedPlan() {
        sessionPlan = _today.value?.plan
    }

    fun addRepsChallengeToday() {
        sessionPlan = sessionPlan?.copy(repsChallenge = true)
    }

    /** Only after the person says yes on the "Adjusted for today" screen. Today only. */
    fun playLighterGameToday() {
        val g = _today.value?.lighterGame ?: return
        // The lighter game is played plainly: its own cues, with no list to hold in mind.
        sessionPlan = sessionPlan?.copy(game = g, listLength = 0, recall = false)?.sized()
    }

    fun saveCheckUp(r: app.tandem.core.progress.CheckUpResult) {
        viewModelScope.launch { logRepo.addCheckUp(r) }
    }

    fun saveActivity(a: ActivityRecord) {
        viewModelScope.launch { logRepo.saveActivity(a) }
    }

    fun deleteActivity(id: Long) {
        viewModelScope.launch { logRepo.deleteActivity(id) }
    }

    /** This profile's code, for a report, on a device with more than one. */
    val reportCode: StateFlow<String?> = clinicRepo.state
        .map { s -> s.profiles.takeIf { it.size > 1 }?.firstOrNull { it.id == s.inUse }?.code }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun saveSession(record: SessionRecord) {
        viewModelScope.launch { logRepo.upsertSession(record) }
    }

    fun clearLog(parts: Set<app.tandem.core.log.LogPart>) {
        viewModelScope.launch {
            logRepo.clear(parts)
            // Worse days go with the sessions, so the quiet days before "a little more" start over.
            if (app.tandem.core.log.LogPart.SESSIONS in parts) {
                updateSettings { if (it.protectEnergy) it.copy(protectSince = LocalDate.now().toString()) else it }
            }
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            // On a device a clinician looks after, one person can only delete what is theirs.
            val clinic = clinicRepo.clinic()
            if (clinic.hasPin()) clinic.clear(clinicRepo.profileInUse()) else StorageProvider.wipe(getApplication())
        }
    }
}
