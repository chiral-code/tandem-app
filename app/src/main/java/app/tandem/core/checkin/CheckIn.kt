package app.tandem.core.checkin

import kotlinx.serialization.Serializable

/** Day shapes for the calendar. Each one always shows with its word. */
enum class DayShape { CIRCLE, ROUNDED_SQUARE, TRIANGLE, DIAMOND }

@Serializable
enum class Energy(val word: String, val shape: DayShape, val gentleness: Int) {
    LOW("Low", DayShape.TRIANGLE, 2),
    SOME("Some", DayShape.ROUNDED_SQUARE, 1),
    GOOD("Good", DayShape.CIRCLE, 0),
}

@Serializable
enum class Fog(val word: String, val gentleness: Int) {
    FOGGY("Foggy", 2),
    A_BIT("A bit", 1),
    CLEAR("Clear", 0),
}

/** Optional words for how someone is arriving today. Any number, or none. */
@Serializable
enum class Feeling(val word: String) {
    RESTED("Rested"),
    CALM("Calm"),
    TIRED("Tired"),
    FOGGY("Foggy"),
    SORE("Sore"),
}

/** A check-in. Every answer is optional: skipping is always fine. */
@Serializable
data class CheckIn(
    /** ISO date, for example 2026-12-19. */
    val date: String,
    val energy: Energy? = null,
    val fog: Fog? = null,
    val feelings: List<Feeling> = emptyList(),
    val savedAtMillis: Long = 0L,
)
