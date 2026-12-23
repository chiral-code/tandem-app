package app.tandem.core.checkin

import app.tandem.core.game.Game
import app.tandem.core.session.ProgressionAdvisor
import app.tandem.core.session.Suggestion
import java.time.LocalDate

/** "How did yesterday's session sit with you?" One tap, the day after a session. */
enum class Afterward(val word: String, val shape: DayShape) {
    FINE("Fine", DayShape.CIRCLE),
    TIRED("A bit tired", DayShape.ROUNDED_SQUARE),
    WORSE("Worse than usual", DayShape.TRIANGLE),
}

object NextDay {

    /**
     * The session day to ask about today: yesterday, if there was a session then and it
     * hasn't been answered or skipped. Asked once; after today it isn't asked any more.
     */
    fun due(today: LocalDate, sessionDates: Collection<String>, answered: Collection<String>): String? {
        val yesterday = today.minusDays(1).toString()
        return yesterday.takeIf { it in sessionDates && it !in answered }
    }

    /** Tired or worse afterwards: offer, never apply, something gentler next time. */
    fun suggestion(answer: Afterward?, game: Game, repsChallenge: Boolean): Suggestion =
        if (answer == Afterward.TIRED || answer == Afterward.WORSE) ProgressionAdvisor.gentler(game, repsChallenge)
        else Suggestion.None
}
