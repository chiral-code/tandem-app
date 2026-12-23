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
        val MINUTES = listOf(5, 10, 15).map(::Minutes)
        val CUES = listOf(5, 10, 15, 20, 25).map(::Cues)

        /** Any number can be picked, up to what a whole usual session holds: 5 rounds of 8. */
        val CUE_RANGE = 1..40

        /** Where plus and minus start from before anything is picked. */
        const val CUES_START = 10
    }
}