package app.tandem.core.log

import app.tandem.core.Letters
import app.tandem.core.session.Rating
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Something active someone did away from the games, in their own words. A record, never a score. */
data class ActivityRecord(
    /** 0 until it has been saved. */
    val id: Long = 0,
    /** ISO date, for example 2026-12-28. */
    val date: String,
    val what: String,
    /** About how long, or null when it wasn't noted. */
    val minutes: Int? = null,
    val rating: Rating? = null,
    val savedAtMillis: Long = 0L,
)

object Activities {
    const val WHAT_MAX = 60
    const val MOST_MINUTES = 8 * 60

    /** Everyday things to tap instead of typing. Each can be done seated or standing. */
    val IDEAS = listOf("Gardening", "Roll or walk", "Stretching", "Housework", "Shopping", "Swimming")
    private const val RECENT = 3

    /** What they added lately comes first, then the everyday ideas. */
    fun ideas(past: List<ActivityRecord>): List<String> =
        (past.sortedByDescending { it.savedAtMillis }.map { it.what }.distinctBy { it.lowercase() }.take(RECENT) + IDEAS).distinctBy { it.lowercase() }

    /** Trimmed and kept short. Null when nothing was written. */
    fun clean(a: ActivityRecord): ActivityRecord? {
        val what = Letters.first(a.what.trim().replace(Regex("\\s+"), " "), WHAT_MAX)
        return if (what.isBlank()) null else a.copy(what = what)
    }

    /** Small steps up to an hour, then quarter hours. */
    fun more(minutes: Int?): Int = when {
        minutes == null -> 5
        minutes < 60 -> minutes + 5
        else -> minOf(minutes + 15, MOST_MINUTES)
    }

    /** Below five minutes it goes back to not noted. */
    fun less(minutes: Int?): Int? = when {
        minutes == null || minutes <= 5 -> null
        minutes <= 60 -> minutes - 5
        else -> minutes - 15
    }

    fun minuteWords(minutes: Int?): String {
        if (minutes == null) return "Not noted"
        val h = minutes / 60
        val m = minutes % 60
        return listOfNotNull(
            if (h == 0) null else if (h == 1) "1 hour" else "$h hours",
            if (m == 0 && h > 0) null else if (m == 1) "1 minute" else "$m minutes",
        ).joinToString(" ")
    }

    fun dayWords(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy", Locale.getDefault()))
    }

    /** "Yesterday \u00b7 45 minutes \u00b7 About right", leaving out what wasn't noted. */
    fun line(a: ActivityRecord, today: LocalDate): String =
        listOfNotNull(dayOf(a)?.let { dayWords(it, today) }, a.minutes?.let(::minuteWords), a.rating?.word).joinToString(" \u00b7 ")

    /** One month's, newest first. */
    fun inMonth(month: YearMonth, all: List<ActivityRecord>): List<ActivityRecord> =
        all.filter { a -> dayOf(a)?.let { YearMonth.from(it) == month } == true }
            .sortedWith(compareByDescending<ActivityRecord> { it.date }.thenByDescending { it.savedAtMillis })

    fun dayOf(a: ActivityRecord): LocalDate? = runCatching { LocalDate.parse(a.date) }.getOrNull()
}
