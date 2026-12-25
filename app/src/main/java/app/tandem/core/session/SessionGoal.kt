package app.tandem.core.session

/**
 * What someone picked under "How much today?": a time or a number of cues, never both.
 * Only a gentle note shows when it is reached; the session never stops by itself.
 * A gentler day may hold fewer cues than were picked, and the session then just ends sooner.
 */
sealed interface SessionGoal {
    /** "10 min", "20 cues": the same words on the chip, the note and the summary. */
    val words: String

    /** The calm note shown (and spoken, when cues are spoken) once it is reached. */
    val note: String

    data class Minutes(val count: Int) : SessionGoal {
        override val words get() = "$count min"
        override val note get() = "That's your time. End here, or keep going if you like."
    }

    data class Cues(val count: Int) : SessionGoal {
        override val words get() = if (count == 1) "1 cue" else "$count cues"
        override val note get() = "That's your $words. End here, or keep going if you like."
    }

    companion object {
        val MINUTE_RANGE = 1..30

        /** Any number can be picked, up to what a whole usual session holds: 5 rounds of 8. */
        val CUE_RANGE = 1..40

        /** The numbers shown first, before anyone changes them. */
        const val MINUTES_START = 10
        const val CUES_START = 20
    }
}