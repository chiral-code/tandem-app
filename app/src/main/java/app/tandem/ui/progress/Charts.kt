package app.tandem.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.tandem.core.checkin.Fog
import app.tandem.core.log.LogData
import app.tandem.core.progress.CheckUp
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.progress.DayPoint
import app.tandem.core.progress.Trends
import app.tandem.core.progress.TwoThings
import app.tandem.core.progress.WeekCount
import app.tandem.ui.components.FitText
import app.tandem.ui.components.Note
import app.tandem.ui.components.SecondaryButton
import app.tandem.ui.components.SectionTitle
import app.tandem.ui.components.SoftCard
import app.tandem.ui.theme.LocalHighlight
import app.tandem.ui.theme.Palette
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val short = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

/** The Log's "Over time" part: still pictures, every one of them also in words. */
@Composable
fun OverTime(data: LogData, today: LocalDate = LocalDate.now()) {
    if (data.sessions.isEmpty() && data.checkIns.isEmpty()) return
    SectionTitle("Over time")
    if (data.sessions.isNotEmpty()) WeekBars(Trends.weeks(data, today))
    val days = Trends.twoWeeks(data, today)
    if (days.any { it.fog != null }) FogLine(days)
    val patterns = Trends.patterns(data)
    if (patterns.isNotEmpty()) SoftCard {
        Text("Gentle patterns", style = MaterialTheme.typography.titleMedium)
        patterns.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        Note("From your own check-ins. It may not mean one causes the other.")
    }
}

@Composable
private fun WeekBars(weeks: List<WeekCount>) {
    val most = weeks.maxOf { it.sessions }.coerceAtLeast(1)
    val words = "Sessions each week. " + weeks.joinToString(", ") { "week of ${it.monday.format(short)}: ${it.sessions}" }
    SoftCard {
        Text("Sessions each week", style = MaterialTheme.typography.titleMedium)
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = words },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            weeks.forEach { w ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // A week without a session is left blank, with no zero to look at.
                    if (w.sessions > 0) FitText("${w.sessions}", style = MaterialTheme.typography.titleSmall)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((72 * w.sessions / most).dp)
                            .background(LocalHighlight.current.color, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurfaceVariant))
                }
            }
        }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Week of ${weeks.first().monday.format(short)}", style = MaterialTheme.typography.labelMedium)
            Text("This week", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun FogLine(days: List<DayPoint>) {
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.outline
    val words = "Brain fog, last two weeks. " + days.joinToString(", ") { "${it.date.format(short)}: ${it.fog?.word ?: "not noted"}" }
    SoftCard {
        Text("Brain fog, last two weeks", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = words }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.height(108.dp), verticalArrangement = Arrangement.SpaceBetween) {
                LEVELS.forEach { Text(it.word, style = MaterialTheme.typography.labelMedium) }
            }
            Canvas(Modifier.weight(1f).height(108.dp).padding(vertical = 9.dp)) {
                fun at(i: Int, f: Fog) = Offset(size.width * i / (days.size - 1), size.height * LEVELS.indexOf(f) / (LEVELS.size - 1))
                LEVELS.forEach { f -> drawLine(faint, at(0, f), at(days.size - 1, f), 1.dp.toPx()) }
                days.zipWithNext().forEachIndexed { i, (a, b) ->
                    // Days that weren't noted leave a gap. Nothing is guessed.
                    if (a.fog != null && b.fog != null) drawLine(ink, at(i, a.fog), at(i + 1, b.fog), 2.dp.toPx(), StrokeCap.Round)
                }
                days.forEachIndexed { i, d ->
                    d.fog?.let { f ->
                        drawCircle(ink, 5.dp.toPx(), at(i, f))
                        drawCircle(Palette.Lavender, 3.5.dp.toPx(), at(i, f))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(days.first().date.format(short), style = MaterialTheme.typography.labelMedium)
            Text("Today", style = MaterialTheme.typography.labelMedium)
        }
        Note("Days you didn't check in are gaps, and that's fine.")
    }
}

private val LEVELS = listOf(Fog.CLEAR, Fog.A_BIT, Fog.FOGGY)

/** Offers a check-up, and shows the ones before. Offered, never pushed. */
@Composable
fun CheckUpCard(done: List<CheckUpResult>, hardDay: Boolean, onStart: () -> Unit, today: LocalDate = LocalDate.now(), protecting: Boolean = false) {
    val last = done.maxByOrNull { it.savedAtMillis }
    val monthPassed = last != null && ChronoUnit.DAYS.between(LocalDate.parse(last.date), today) >= CheckUp.MONTH_DAYS
    SectionTitle("Check-ups")
    SoftCard {
        Text("Moving and remembering, alone and together", style = MaterialTheme.typography.titleMedium)
        Note("Three parts of one minute each, with rest in between: moving only, remembering only, then both. It shows what happens when you do two things at once.")
        done.sortedBy { it.savedAtMillis }.takeLast(SHOWN).forEach { r ->
            Text("${LocalDate.parse(r.date).format(short)}: ${TwoThings.sentence(r, "You")}", style = MaterialTheme.typography.bodyLarge)
        }
        if (protecting) Note("This is three minutes of effort, which may be longer than your sessions. Skipping it is fine.")
        if (monthPassed && !protecting) Note("It's been a month, if you'd like another.")
        if (hardDay) Note("Today is a gentler day. Another day may tell you more, and it's fine to go ahead anyway.")
        SecondaryButton(if (done.isEmpty()) "Try a check-up" else "Do another check-up", onStart)
    }
}

private const val SHOWN = 6
