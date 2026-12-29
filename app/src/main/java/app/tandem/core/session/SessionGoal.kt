package app.tandem.core.session

/**
 * What someone picked under "How much today?": a time or a number of cues, never both.
 * A number of cues is the whole session, which ends after the last one. Only a care team's
 * program can make it fewer. A time shows a gentle note when it is up, and nothing stops by itself.
 */
sealed interface SessionGoal {
    /** "10 min", "20 cues": the same words on the chip, the note and the summary. */
    val words: String

    data class Minutes(val count: Int) : SessionGoal {
        override val words get() = "$count min"

        /** The calm note shown (and spoken, when cues are spoken) once the time is up. */
        val note get() = "That's your time. End here, or keep going if you like."
    }

    data class Cues(val count: Int) : SessionGoal {
        override val words get() = if (count == 1) "1 cue" else "$count cues"
    }

    companion object {
        val MINUTE_RANGE = 1..30

        /** Any number can be picked, up to what a session with no set amount holds. */
        val CUE_RANGE = 1..40

        fun cues(count: Int?): Cues? = count?.let { Cues(it.coerceIn(CUE_RANGE)) }

        /** The numbers shown first, before anyone changes them. */
        const val MINUTES_START = 10
        const val CUES_START = 20
    }
}