package app.tandem.core.checkin

import app.tandem.core.session.SessionPlan
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How someone felt [dayAfter] days after a session. A null [answer] means it was skipped. */
data class AfterAnswer(val sessionDate: String, val dayAfter: Int, val answer: Afterward?) {
    /** The day the answer is about. */
    val day: LocalDate? get() = runCatching { LocalDate.parse(sessionDate).plusDays(dayAfter.toLong()) }.getOrNull()
}

/** The question due today: about which session, and how many days ago it was. */
data class AfterAsk(val sessionDate: String, val dayAfter: Int) {
    val question: String get() =
        if (dayAfter == 1) "How did yesterday's session sit with you?"
        else "How have you felt since ${LocalDate.parse(sessionDate).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}'s session?"
}

/**
 * "Protect my energy", for people who can feel much worse a day or more after doing too much.
 * Sessions are very short with rests planned in, the question about afterwards is asked for
 * three days, and more is never offered. It only suggests doing less; it never locks anything.
 */
object ProtectEnergy {
    // Starting points for a clinician to settle. They are not numbers from research.
    const val START_MINUTES = 2
    const val CALM_DAYS = 14

    val MINUTES = 1..15
    const val ASK_DAYS = 3

    /** The slowest of these and someone's own pace is where the switch starts them. */
    const val PACE_SEC = 5
    const val BEAT_SEC = 5
    const val CUES_PER_ROUND = 4
    const val MIN_REST_SEC = 60

    /** Rests come after every few cues, and the time someone set is what ends the session. */
    fun plan(usual: SessionPlan, minutes: Int): SessionPlan = usual.copy(
        protectEnergy = true,
        repsChallenge = false,
        rounds = maxOf(usual.rounds, minutes + 2),
        minRestSec = maxOf(usual.minRestSec, MIN_REST_SEC),
        restLongerOnPurpose = true,
        roundSec = minOf(usual.roundSec, 30),
        maxMinutes = minOf(minutes, usual.maxMinutes ?: minutes),
        goal = null,
    ).sized()

    /**
     * What to ask today. Usually only about yesterday; with [protecting], about the latest session
     * for three days, once a day, because feeling worse can come late.
     */
    fun ask(today: LocalDate, sessionDates: Collection<String>, asked: Collection<AfterAnswer>, protecting: Boolean): AfterAsk? {
        if (!protecting) {
            return NextDay.due(today, sessionDates, asked.filter { it.dayAfter == 1 }.map { it.sessionDate })?.let { AfterAsk(it, 1) }
        }
        if (asked.any { it.day == today }) return null
        val latest = (1..ASK_DAYS).firstOrNull { today.minusDays(it.toLong()).toString() in sessionDates } ?: return null
        return AfterAsk(today.minusDays(latest.toLong()).toString(), latest)
    }

    /** The last day someone said they felt worse than usual. */
    fun lastWorse(answers: Collection<AfterAnswer>): LocalDate? = answers.filter { it.answer == Afterward.WORSE }.mapNotNull { it.day }.maxOrNull()

    /** Said while it is still soon after a worse day. Null otherwise. */
    fun easingNote(answers: Collection<AfterAnswer>, today: LocalDate): String? {
        val worse = lastWorse(answers)?.takeIf { !it.isAfter(today) && ChronoUnit.DAYS.between(it, today) < CALM_DAYS } ?: return null
        val whenWords = if (worse == today) "today" else "on ${worse.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${worse.dayOfMonth}"
        return "You felt worse $whenWords. Let's do less for now. Shorter is fine, and so is resting today."
    }

    /**
     * For Settings only, where someone has gone to look: whether adding a little is reasonable yet.
     * [since] is the day the switch went on. Quiet days count only if at least one answer came in.
     */
    fun moreNote(answers: Collection<AfterAnswer>, since: LocalDate?, today: LocalDate): String {
        easingNote(answers, today)?.let { return it }
        val from = today.minusDays(CALM_DAYS.toLong())
        val longEnough = since != null && !since.isAfter(from)
        val heard = answers.any { a -> a.answer != null && a.day?.let { !it.isBefore(from) && !it.isAfter(today) } == true }
        return if (longEnough && heard) "No worse days noted in the last $CALM_DAYS days. If you'd like a little more, add one minute at a time."
        else "Staying here for about two weeks first is the gentler choice. Fewer minutes is always fine."
    }

    fun minuteWords(minutes: Int): String = if (minutes == 1) "1 minute" else "$minutes minutes"
}
