package app.tandem.ui.session

import android.app.Application
import android.os.SystemClock
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.audio.Chime
import app.tandem.audio.Speaker
import app.tandem.audio.VoiceListener
import app.tandem.core.game.CueLook
import app.tandem.core.game.Game
import app.tandem.core.game.GameDisplay
import app.tandem.core.game.GameFormatter
import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.game.PairsSheet
import app.tandem.core.game.Recall
import app.tandem.core.game.Reps
import app.tandem.core.game.Slot
import app.tandem.core.game.Slots
import app.tandem.core.heart.HeartGate
import app.tandem.core.heart.HeartState
import app.tandem.data.HeartSensor
import app.tandem.data.SensorLink
import app.tandem.core.log.SessionRecord
import app.tandem.core.moves.Move
import app.tandem.core.moves.MoveFilter
import app.tandem.core.moves.ShownMove
import app.tandem.core.session.CueFade
import app.tandem.core.session.Pace
import app.tandem.core.session.Phase
import app.tandem.core.session.SessionEngine
import app.tandem.core.session.SessionGoal
import app.tandem.core.session.SessionPlan
import app.tandem.core.session.SessionState
import app.tandem.data.CountBy
import app.tandem.data.CueVoice
import app.tandem.data.Settings
import app.tandem.ui.components.loadTrimmedArt
import app.tandem.ui.screens.moveNameFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SessionUi(
    val state: SessionState,
    val plan: SessionPlan,
    val display: GameDisplay?,
    val pairs: PairsSheet,
    /** Bumps each time a new cue appears, so the screen can fade to it. */
    val cueId: Int,
    val restSeconds: Int = 0,
    val listening: Boolean = false,
    val cueVoice: CueVoice = CueVoice.SCREEN,
    val pairHints: Boolean = true,
    val colorBlind: Boolean = false,
    /** "Show the exercise" is open for this cue. */
    val revealed: Boolean = false,
    /** The exercise this cue (or this step of a sequence) asks for. Null when there is nothing to show. */
    val move: ShownMove? = null,
    /** Every move of the session, so the screen can keep room for the longest name. */
    val moves: List<ShownMove> = emptyList(),
    /** The key that exercise belongs to, for the circle's color in a sequence. */
    val moveKey: KeyColor? = null,
    /** The picked time or cues are reached. Only a note: the session carries on. */
    val goalReached: Boolean = false,
    val cueAsCard: Boolean = false,
    /** Percent; see [app.tandem.core.session.BrightnessCap]. */
    val brightnessCap: Int = app.tandem.core.session.BrightnessCap.NONE,
    /** "What were they, in order?", while it is being asked. */
    val recall: RecallUi? = null,
    /** Whether the heart rate has settled, for the rest screen. OFF without a sensor or a ceiling. */
    val heart: HeartState = HeartState.OFF,
    val beats: Int? = null,
    /** "I'm ready" may be tapped. */
    val canGoOn: Boolean = false,
)

/** Runs one game session: pacing, hold cues, rest timing, spoken cues and rep counting. */
class SessionViewModel(app: Application) : AndroidViewModel(app) {

    private var engine: SessionEngine? = null
    private var settings: Settings? = null
    private var slots: List<Slot> = emptyList()
    private var moveNames: List<String> = emptyList()
    private var shownMoves: List<ShownMove> = emptyList()
    private var options: GameOptions = GameOptions()
    private var cueVoice: CueVoice = CueVoice.SCREEN
    private var cueCounter = 0
    private var lastConfirm = 0L

    /** With no rest between cues, taps count again only once the new cue has faded in. */
    private var tapsFrom = 0L
    private var pauseJob: Job? = null
    private var restJob: Job? = null
    private var holdJob: Job? = null
    private var beatJob: Job? = null
    /** The beat waits while someone is deciding whether to stop, or is out of the app. */
    private var held = false
    private var asking = false
    private var away = false
    private var recallPicked: List<Int> = emptyList()
    private var recallShown = false
    private var usedShowMe = false
    private var voice: VoiceListener? = null
    private var voiceAllowed = false
    private var speaker: Speaker? = null
    private var speaking = false
    private var chiming = false
    private var spokenCueId = -1
    private var revealed = false
    private var startedAt = 0L
    private var timeUp = false
    private var goalReached = false
    private var goalSeen = false
    private var timerJob: Job? = null
    private var heartJob: Job? = null
    private var gate: HeartGate? = null
    private var peaks: List<Int?> = emptyList()
    private var gatesSkipped = 0
    private var capJob: Job? = null
    private var capReached = false

    /** The session ended because it reached its longest time, not because anyone stopped. */
    var endedByCap = false
        private set

    private var endedAt = 0L
    var sessionId: Long = 0L
        private set

    /** The completion cheer plays once per session, not again on rotation. */
    var cheered = false

    private val _ui = MutableStateFlow<SessionUi?>(null)
    val ui: StateFlow<SessionUi?> = _ui.asStateFlow()

    fun start(plan: SessionPlan, settings: Settings, moves: Map<String, Move>, micGranted: Boolean) {
        listOf(pauseJob, restJob, holdJob, beatJob, timerJob, capJob, heartJob).forEach { it?.cancel() }
        this.settings = settings
        held = false
        asking = false
        away = false
        startedAt = SystemClock.elapsedRealtime()
        endedAt = 0L
        timeUp = false
        goalReached = false
        goalSeen = false
        sessionId = System.currentTimeMillis()
        options = settings.gameOptions.copy(
            pairs = plan.pairs,
            sequenceLength = if (plan.game == Game.SEQUENCE && plan.listLength > 0) plan.listLength else settings.gameOptions.sequenceLength,
            recallLength = if (plan.game == Game.COUNT_RECALL && plan.listLength > 0) plan.listLength else settings.gameOptions.recallLength,
            // A foggy or low-energy day looks back one cue only.
            back = if (plan.gentleness >= 2) 1 else settings.gameOptions.back,
        )
        slots = Slots.build(plan.pairs, if (settings.shufflePairs) sessionId else null)
        // Jumping off always wins, even if an older pick still names a jump.
        val picked = slots.map { s -> moves[MoveFilter.forOptions(settings.slotMoves[s.index], settings.options)] }
        moveNames = picked.map { moveNameFor(it, settings.position) }
        shownMoves = picked.map { m ->
            if (m != null) ShownMove.of(m, settings.position) else ShownMove(moveNameFor(null, settings.position), false, "", null)
        }.mapIndexed { i, m -> m.copy(reps = if (plan.onABeat || plan.game == Game.COUNT_RECALL) 1 else settings.slotReps[slots[i].index]) }
        loadArt()
        // A game that needs the screen is never voice only.
        cueVoice = if (settings.cueVoice == CueVoice.VOICE_ONLY && !plan.game.canBeVoiceOnly) CueVoice.SCREEN_AND_VOICE else settings.cueVoice
        engine = SessionEngine(plan, options)
        cheered = false
        revealed = false
        spokenCueId = -1
        voiceAllowed = settings.countBy == CountBy.VOICE && micGranted && VoiceListener.isAvailable(getApplication())
        if (voiceAllowed && voice == null) {
            voice = VoiceListener(getApplication()) { confirmRep() }
        }
        if (cueVoice != CueVoice.SCREEN && speaker == null) speaker = Speaker(getApplication())
        cueCounter++
        // With no pairs to look at first, the game begins here.
        capReached = false
        endedByCap = false
        if (!settings.pairHints) {
            engine?.begin()
            startChime()
        }
        publish()
        startBeat()
        (plan.goal as? SessionGoal.Minutes)?.let { startSoftTimer(it.count) }
        // While protecting energy the time is short, so looking over the pairs doesn't use it up.
        if (!plan.protectEnergy || !settings.pairHints) plan.maxMinutes?.let { startCap(it) }
        followHeart(plan)
    }

    /** After the picked minutes, the calm note shows. Nothing stops. */
    private fun startSoftTimer(minutes: Int) {
        timerJob = viewModelScope.launch {
            delay(minutes * 60_000L)
            val e = engine ?: return@launch
            if (e.state.phase == Phase.DONE) return@launch
            timeUp = true
            // On a beat the note waits for the rest, so it never lands on top of a cue.
            if (!e.plan.onABeat || e.state.phase == Phase.REST) showGoalNote()
            publish()
        }
    }

    /** Listens to the sensor, if one is connected, for the whole session. The rest screen refreshes once a second anyway. */
    private fun followHeart(plan: SessionPlan) {
        peaks = emptyList()
        gatesSkipped = 0
        gate = HeartGate(plan.heartCeiling ?: Int.MAX_VALUE)
        heartJob?.cancel()
        heartJob = viewModelScope.launch {
            HeartSensor.state.collect { s -> if (s.beats != null) gate?.reading(s.beats, s.at) }
        }
    }

    private fun heartState(): HeartState {
        val g = gate ?: return HeartState.OFF
        val link = HeartSensor.state.value.link
        if (engine?.plan?.heartCeiling == null || (link != SensorLink.CONNECTED && link != SensorLink.LOST)) return HeartState.OFF
        return g.state(SystemClock.elapsedRealtime())
    }

    /** The highest reading of the round that just ended is kept, and the next one starts fresh. */
    private fun roundHeartDone() {
        val rounds = engine?.state?.results?.size ?: return
        while (peaks.size < rounds) { peaks = peaks + gate?.peak; gate?.newRound() }
    }

    private fun canGoOn(e: SessionEngine, rested: Int) =
        HeartGate.open(rested, e.plan.minRestSec, heartState(), e.plan.restLongerOnPurpose)

    /** The session's longest time. Nothing is cut off: the round (or the cue, while protecting energy) is finished first. */
    private fun startCap(minutes: Int) {
        capJob = viewModelScope.launch {
            delay(minutes * 60_000L)
            capReached = true
            if (engine?.state?.phase == Phase.REST) endForCap()
        }
    }

    private fun endForCap() {
        endedByCap = true
        timeUp = true
        stop(feltWorse = false)
    }

    /** Shows the note once, and says it when cues are spoken. */
    private fun showGoalNote() {
        if (goalReached) return
        goalReached = true
        if (cueVoice != CueVoice.SCREEN) engine?.plan?.goal?.let { speak(it.note) }
    }

    /** "Keep going": hides the note for the rest of the session. */
    fun keepGoing() {
        goalSeen = true
        publish()
    }

    private val game: Game? get() = engine?.plan?.game

    private val _art = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())

    /** This session's drawings, read ahead of time so "Show the exercise" can fade straight in. */
    val art: StateFlow<Map<String, ImageBitmap>> = _art.asStateFlow()

    private fun loadArt() {
        val paths = shownMoves.mapNotNull { it.art }.distinct()
        viewModelScope.launch(Dispatchers.IO) {
            _art.value = paths.mapNotNull { p -> loadTrimmedArt(getApplication(), p, ART_WIDTH_PX)?.let { p to it } }.toMap()
        }
    }

    /** The slot whose exercise is due now: the current step of a sequence, or the cue's own. */
    private fun dueSlot(state: SessionState): Int? {
        val cue = state.cue ?: return null
        return if (game == Game.SEQUENCE) cue.todo.getOrNull(state.repsDone) ?: cue.todo.lastOrNull() else cue.todo.firstOrNull()
    }

    private fun displayFor(state: SessionState): GameDisplay? {
        val s = settings ?: return null
        val cue = state.cue ?: return null
        return GameFormatter.display(cue, game ?: return null, options, slots, moveNames, s.position, firstCue = state.cueIndex == 1, look = s.cueLook, ownReps = shownMoves.map { it.reps })
    }

    private fun pairsSheet(): PairsSheet {
        val s = settings
        return GameFormatter.pairs(game ?: Game.COLORED_SHAPES, options, slots, moveNames, s?.position ?: app.tandem.core.game.Position.ON_THE_MOVE, s?.cueLook ?: app.tandem.core.game.CueLook.COLOR_AND_SHAPE)
    }

    private fun publish(restSeconds: Int = _ui.value?.restSeconds ?: 0) {
        val e = engine ?: return
        val display = displayFor(e.state)
        val onCue = e.state.phase == Phase.CUE
        // Speak each new cue once; never listen while the phone is talking.
        if (onCue && !chiming && cueVoice != CueVoice.SCREEN && spokenCueId != cueCounter && display != null) {
            spokenCueId = cueCounter
            speak(display.spoken)
        }
        val asking = e.state.phase == Phase.RECALL && !recallShown
        // On a beat there is no "done" to listen for.
        val listening = voiceAllowed && !speaking && !chiming && !held && ((onCue && !e.plan.onABeat && display?.movesOnByItself != true) || asking)
        voice?.onPhrases = if (asking) ::heardRecall else null
        if (listening) voice?.start() else voice?.stop()
        _ui.value = SessionUi(
            state = e.state,
            plan = e.plan,
            display = display,
            pairs = pairsSheet(),
            cueId = cueCounter,
            restSeconds = restSeconds,
            listening = listening,
            cueVoice = cueVoice,
            pairHints = settings?.pairHints ?: true,
            colorBlind = settings?.colorBlindPalette ?: false,
            revealed = revealed,
            move = if (e.state.cue?.hold == true) ShownMove.HOLD else dueSlot(e.state)?.let(shownMoves::getOrNull)?.let { m ->
                // A number on the cue stands in for the exercise's own reps.
                e.state.cue?.reps?.takeIf { it > 1 }?.let { m.copy(reps = it) } ?: m
            },
            moves = shownMoves,
            moveKey = if (game == Game.SEQUENCE) dueSlot(e.state)?.let(slots::getOrNull)?.color else null,
            goalReached = goalReached && !goalSeen,
            cueAsCard = settings?.cueAsCard ?: false,
            brightnessCap = settings?.sessionBrightness ?: app.tandem.core.session.BrightnessCap.NONE,
            recall = recallUi(e, listening),
            heart = heartState(),
            beats = gate?.latest,
            canGoOn = canGoOn(e, restSeconds),
        )
        if (onCue && !e.plan.onABeat && display?.movesOnByItself == true) startHoldClock()
    }

    private fun speak(text: String) {
        val sp = speaker ?: return
        speaking = true
        voice?.stop()
        sp.say(text) {
            speaking = false
            publish()
        }
    }

    /** Say the current cue again. */
    fun repeatCue() {
        val d = _ui.value?.display ?: return
        if (cueVoice == CueVoice.SCREEN) return
        speak(d.spoken)
        publish()
    }

    /** Start the first round after the pairs. */
    fun begin() {
        val e = engine ?: return
        e.begin()
        if (e.plan.protectEnergy && capJob?.isActive != true) e.plan.maxMinutes?.let { startCap(it) }
        startChime()
        cueCounter++
        newCueShown()
        startBeat()
    }

    /**
     * The soft chime as the first cue appears, if it is switched on. It never plays twice at once.
     * A spoken first cue, and listening for "done", wait until it has finished.
     */
    private fun startChime() {
        if (settings?.chime != true || chiming) return
        chiming = true
        viewModelScope.launch {
            try {
                Chime.play()
            } finally {
                chiming = false
            }
            if (engine?.state?.phase != Phase.DONE) publish()
        }
    }

    /** Lets the current cue, or this step of it, last one beat. Taps don't move it on; time does. */
    private fun startBeat() {
        beatJob?.cancel()
        val e = engine ?: return
        if (held || !e.plan.onABeat || e.state.phase != Phase.CUE) return
        beatJob = viewModelScope.launch {
            // A spoken first cue starts after the chime, so its beat does too.
            while (chiming && cueVoice != CueVoice.SCREEN) delay(50)
            delay(e.beatSeconds * 1000L)
            val before = e.state.cueIndex to e.state.round
            moved(e.beatPassed(), newCue = e.state.cueIndex to e.state.round != before)
        }
    }

    /** Shows whatever comes after a cue on a beat, or after the recall card. */
    private fun moved(next: SessionState, newCue: Boolean) {
        val e = engine ?: return
        // A beat left over from a skipped cue must never land in the rest or on the recall card.
        beatJob?.cancel()
        // Protecting energy: the time is up, so the cue just finished was the last one.
        if (capReached && e.plan.protectEnergy && newCue && next.phase == Phase.CUE) return endForCap()
        when (next.phase) {
            Phase.CUE -> {
                if (newCue) cueCounter++
                newCueShown()
                if (e.plan.onABeat && settings?.beatTick == true) viewModelScope.launch { app.tandem.audio.Tick.play() }
                startBeat()
            }
            Phase.RECALL -> askRecall()
            Phase.REST -> if (capReached) endForCap() else {
                if (e.plan.onABeat && (timeUp || e.cueGoalMet)) showGoalNote()
                startRestClock()
            }
            else -> publish(0)
        }
    }

    /** The beat, and listening, hold still while someone decides about stopping. */
    fun hold(on: Boolean) {
        asking = on
        holdOrGoOn()
    }

    /** The same while the app is out of sight. */
    fun away(on: Boolean) {
        away = on
        holdOrGoOn()
    }

    private fun holdOrGoOn() {
        val on = asking || away
        if (held == on) return
        held = on
        if (on) beatJob?.cancel() else startBeat()
        publish()
    }

    private fun recallChoices() = Recall.choices(game ?: Game.COLORS, options, slots, settings?.cueLook ?: CueLook.COLOR_AND_SHAPE)

    private fun recallUi(e: SessionEngine, listening: Boolean): RecallUi? {
        if (e.state.phase != Phase.RECALL) return null
        val expected = e.recallExpected
        return RecallUi(
            question = Recall.question(e.plan.game, expected.size),
            choices = recallChoices(),
            picked = recallPicked,
            places = expected.size,
            answer = expected.takeIf { recallShown },
            listening = listening,
            includesSkipped = e.recallIncludesSkipped,
        )
    }

    private fun askRecall() {
        recallPicked = emptyList()
        recallShown = false
        usedShowMe = false
        val e = engine ?: return
        if (cueVoice != CueVoice.SCREEN) {
            speak(Recall.question(e.plan.game, e.recallExpected.size) + if (e.recallIncludesSkipped) " " + Recall.SKIPPED_NOTE else "")
        }
        publish(0)
    }

    fun pickRecall(id: Int) {
        val places = engine?.recallExpected?.size ?: return
        if (recallShown || recallPicked.size >= places) return
        recallPicked = recallPicked + id
        if (recallPicked.size == places) revealRecall() else publish()
    }

    fun undoRecall() {
        recallPicked = recallPicked.dropLast(1)
        publish()
    }

    /** The answer, whenever someone wants it. Nothing is then kept about this list. */
    fun showRecall() {
        usedShowMe = true
        revealRecall()
    }

    private fun revealRecall() {
        recallShown = true
        if (cueVoice != CueVoice.SCREEN) {
            val byId = recallChoices().associateBy { it.id }
            speak("Thanks. They were: " + engine?.recallExpected.orEmpty().mapNotNull { byId[it]?.words }.joinToString(", "))
        }
        publish()
    }

    /** Said out loud: whichever way the phone heard it that names the most things. */
    private fun heardRecall(phrases: List<String>) {
        val choices = recallChoices()
        phrases.map { Recall.heard(it, choices) }.maxByOrNull { it.size }?.forEach(::pickRecall)
    }

    fun finishRecall() {
        val e = engine ?: return
        if (e.state.phase != Phase.RECALL) return
        speaker?.stop()
        speaking = false
        val share = if (usedShowMe) null else Recall.share(e.recallExpected, recallPicked)
        moved(e.finishRecall(share), newCue = true)
    }

    private fun newCueShown() {
        revealed = false
        publish()
    }

    fun reveal() {
        revealed = true
        // With spoken cues, the answer is spoken too, so eyes can stay off the screen.
        if (cueVoice != CueVoice.SCREEN) {
            val ui = _ui.value
            // A sequence shows one step at a time, so only that step is said.
            val answer = if (game == Game.SEQUENCE) ui?.move?.let { "${it.spoken}. ${it.how}" } else ui?.display?.reveal
            answer?.let { speak(it) }
        }
        publish()
    }

    /** "Hide": the key comes back. */
    fun hideMove() {
        revealed = false
        publish()
    }

    /** Hold cues and "nothing to do yet" cues move on by themselves after a short while. */
    private fun startHoldClock() {
        if (holdJob?.isActive == true) return
        val e = engine ?: return
        val id = cueCounter
        holdJob = viewModelScope.launch {
            delay(holdMillis(e.plan))
            if (cueCounter == id && e.state.phase == Phase.CUE) {
                if (e.state.cue?.hold == true) e.holdPassed() else e.confirmRep()
                afterAction()
            }
        }
    }

    private fun holdMillis(plan: SessionPlan) = (maxOf(plan.pauseBetweenCuesSec, 3) + 1) * 1000L

    fun confirmRep() {
        val e = engine ?: return
        // A tap between cues is ignored. It must not start the pause again.
        if (e.plan.onABeat || e.state.phase != Phase.CUE) return
        val now = SystemClock.elapsedRealtime()
        if (now < tapsFrom || now - lastConfirm < DEBOUNCE_MS) return
        lastConfirm = now
        val wasMemorizing = e.state.memorizing
        e.confirmRep()
        if (wasMemorizing) {
            revealed = false
            publish()
        } else {
            afterAction()
        }
    }

    fun skipCue() {
        val e = engine ?: return
        if (e.state.phase != Phase.CUE || SystemClock.elapsedRealtime() < tapsFrom) return
        e.skipCue()
        if (e.plan.onABeat) moved(e.advance(), newCue = true) else afterAction()
    }

    private fun afterAction() {
        val e = engine ?: return
        holdJob?.cancel()
        // The next step of a sequence is a new thing to recall.
        if (game == Game.SEQUENCE && e.state.phase == Phase.CUE) revealed = false
        if (e.cueGoalMet && !e.onLastCue) showGoalNote()
        // No rest: straight on, in one fade. A spoken line still gets to finish first.
        if (e.state.phase == Phase.PAUSE && e.plan.pauseBetweenCuesSec == 0 && e.nextIsCue && !speaking) {
            // A quick second tap would otherwise mark a cue done that nobody has seen yet.
            tapsFrom = SystemClock.elapsedRealtime() + CueFade.DEFAULT_MS
            moved(e.advance(), newCue = true)
            return
        }
        publish()
        if (e.state.phase == Phase.PAUSE) {
            pauseJob?.cancel()
            pauseJob = viewModelScope.launch {
                delay(Pace.pauseMs(e.plan.pauseBetweenCuesSec).toLong())
                // Let a spoken note finish before the next cue is spoken over it.
                var waited = 0
                while (speaking && waited < MAX_SPEECH_WAIT_MS) {
                    delay(100)
                    waited += 100
                }
                moved(e.advance(), newCue = true)
            }
        }
    }

    private fun startRestClock() {
        restJob?.cancel()
        roundHeartDone()
        gate?.newRest()
        publish(0)
        restJob = viewModelScope.launch {
            var seconds = 0
            while (engine?.state?.phase == Phase.REST) {
                delay(1000)
                seconds++
                publish(seconds)
            }
        }
    }

    fun ready() {
        val e = engine ?: return
        val rested = _ui.value?.restSeconds ?: 0
        if (e.state.phase != Phase.REST || !canGoOn(e, rested)) return
        if (heartState() == HeartState.ABOVE) gatesSkipped++
        gate?.newRound() // the rest itself doesn't count towards the next round
        restJob?.cancel()
        e.ready()
        cueCounter++
        revealed = false
        publish(0)
        startBeat()
    }

    fun stop(feltWorse: Boolean) {
        listOf(pauseJob, restJob, holdJob, beatJob, timerJob, capJob, heartJob).forEach { it?.cancel() }
        endedAt = SystemClock.elapsedRealtime()
        speaker?.stop()
        speaking = false
        engine?.stop(feltWorse, timeUp)
        roundHeartDone()
        publish()
    }

    /** False when someone left before tapping Start: there is nothing to sum up or save. */
    val countsAsSession: Boolean get() = engine?.countsAsSession == true

    /** What goes in the Log, or null when there was no session. It may be asked for more than once. */
    fun record(rating: app.tandem.core.session.Rating?, suggestion: String? = null, taken: Boolean? = null): SessionRecord? {
        val e = engine?.takeIf { it.countsAsSession } ?: return null
        // Fixed the first time, so time spent on the last screen never counts as session time.
        if (endedAt == 0L) endedAt = SystemClock.elapsedRealtime()
        return SessionRecord(
            date = LocalDate.now().toString(),
            roundsDone = e.roundsCompleted,
            // When time is what ends it, the rounds played are the rounds there were.
            roundsPlanned = if (e.plan.protectEnergy && endedByCap) e.state.results.size else e.plan.rounds,
            cuesDone = e.cuesDone,
            game = e.plan.game.name,
            stoppedEarly = e.state.stoppedEarly,
            feltWorse = e.state.feltWorse,
            rating = rating,
            savedAtMillis = sessionId,
            // The reps go in with the name, so the care-team record says how much was asked for.
            moves = moveNames.mapIndexed { i, n -> shownMoves[i].reps.let { r -> if (r > 1) "$n (${Reps.words(r)})" else n } }.distinct(),
            minutes = ((endedAt - startedAt + 30_000L) / 60_000L).toInt().coerceAtLeast(1),
            minutesPicked = if (e.plan.protectEnergy) e.plan.maxMinutes else (e.plan.goal as? SessionGoal.Minutes)?.count,
            rounds = roundHeartDone().let { e.state.results.mapIndexed { i, it -> app.tandem.core.log.RoundLine(it.done, it.skipped, recall = it.recall, recallLength = it.recallLength, peakHeart = peaks.getOrNull(i)) } },
            heartCeiling = e.plan.heartCeiling.takeIf { peaks.any { p -> p != null } },
            gatesSkipped = gatesSkipped,
            beatSec = e.plan.beatSec,
            roundSec = e.plan.roundSec.takeIf { e.plan.onABeat },
            suggestion = suggestion,
            suggestionTaken = taken,
        )
    }

    fun pauseListening() = voice?.stop()

    fun resumeListening() {
        if (_ui.value?.listening == true) voice?.start()
    }

    override fun onCleared() {
        voice?.destroy()
        speaker?.shutdown()
        super.onCleared()
    }

    companion object {
        private const val MAX_SPEECH_WAIT_MS = 8_000
        private const val DEBOUNCE_MS = 700L
        private const val ART_WIDTH_PX = 900
    }
}
