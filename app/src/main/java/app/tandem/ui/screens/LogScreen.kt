package app.tandem.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandem.core.checkin.DayShape
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.log.Activities
import app.tandem.core.log.ActivityRecord
import app.tandem.core.log.LogData
import app.tandem.core.log.LogStats
import app.tandem.core.log.CareReport
import app.tandem.core.log.ReportPart
import app.tandem.ui.progress.CheckUpCard
import app.tandem.ui.progress.OverTime
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.tandem.core.log.ReportRange
import app.tandem.ui.components.DayGlyph
import app.tandem.ui.components.Note
import app.tandem.ui.components.Page
import app.tandem.ui.components.SectionTitle
import app.tandem.ui.components.SoftCard
import app.tandem.ui.theme.Palette
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogScreen(
    data: LogData,
    onCheckUp: (() -> Unit)? = null,
    /** A program's sessions a week, and this profile's code when there are several. Only for the report. */
    plannedPerWeek: Int? = null,
    profileCode: String? = null,
    /** What each move is called, by id. Only for the report. */
    moveNames: Map<String, String> = emptyMap(),
    /** "Protect my energy" is on, so the days someone felt worse are marked as well. */
    protecting: Boolean = false,
    /** Opens the page for an activity: a new one for 0, or the one with that id. */
    onActivity: (Long) -> Unit = {},
) {
    var parts by rememberSaveable { mutableStateOf(ReportPart.entries.map { it.name }) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthText)
    val stats = LogStats.forMonth(month, data)
    val monthName = month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + month.year
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    val context = androidx.compose.ui.platform.LocalContext.current
    var askShare by rememberSaveable { mutableStateOf(false) }
    var range by rememberSaveable { mutableStateOf(ReportRange.THIS_MONTH) }

    Page(title = "My check-ins", subtitle = "Private to you, kept on this phone.") {
        app.tandem.ui.components.PrimaryButton("Add an activity", { onActivity(0) })
        app.tandem.ui.components.SecondaryButton("Share with my care team", { askShare = true })
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monthText = month.minusMonths(1).toString() }) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
            }
            Text(monthName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            IconButton(onClick = { monthText = month.plusMonths(1).toString() }, enabled = month < YearMonth.now()) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Count(stats.checkInDays, "check-in", "check-ins", Modifier.weight(1f))
            Count(stats.lowEnergyDays, "low-energy day", "low-energy days", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Count(stats.foggyDays, "foggy day", "foggy days", Modifier.weight(1f))
            Count(stats.sessionsDone, "session done", "sessions done", Modifier.weight(1f))
        }

        SectionTitle("$monthName at a glance")
        Note("Each day shows your energy shape. A small diamond marks a foggy day.")
        MonthCalendar(month, stats.byDay.mapValues { it.value.energy to it.value.fog }, outline, marksFor(month, data, protecting))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Energy.entries.reversed().forEach { e ->
                Legend({ DayGlyph(e.shape, energyFill(e), outline, size = 16.dp) }, "${e.word} energy")
            }
            Legend({ DayGlyph(DayShape.DIAMOND, Palette.Lavender, outline, size = 14.dp) }, "Foggy day")
            Legend({ MarkLetter("E") }, "Session ended early")
            Legend({ MarkLetter("W") }, if (protecting) "Session you felt worse after" else "Worse than usual the day after")
            if (protecting) Legend({ MarkLetter("F") }, "Day you felt worse")
            if (data.activities.isNotEmpty()) Legend({ MarkLetter("A") }, "Activity you added")
        }
        Note("Blank days had no check-in. That's fine.")

        ActivityList(Activities.inMonth(month, data.activities), onActivity)

        SectionTitle("Counts")
        SoftCard {
            Text("Energy", style = MaterialTheme.typography.titleMedium)
            Energy.entries.reversed().forEach { e -> CountBar(e.word, stats.energy[e] ?: 0, stats.checkInDays, energyFill(e)) }
            Spacer(Modifier.height(6.dp))
            Text("Brain fog", style = MaterialTheme.typography.titleMedium)
            Fog.entries.reversed().forEach { f -> CountBar(f.word, stats.fog[f] ?: 0, stats.checkInDays, Palette.Lavender) }
        }
        OverTime(data)
        if (onCheckUp != null) {
            val today = data.checkIns.filter { it.date == java.time.LocalDate.now().toString() }.maxByOrNull { it.savedAtMillis }
            CheckUpCard(data.checkUps, hardDay = (today?.energy?.gentleness ?: 0) + (today?.fog?.gentleness ?: 0) >= 2, onStart = onCheckUp, protecting = protecting)
        }
        Note("This is a record for you, not a score.")
    }

    if (askShare) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askShare = false },
            title = { Text("Share with my care team") },
            text = {
              androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.layout.Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Makes a PDF of what you tick below. It is health information, and Tandem puts no name in it. You pick who gets it.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    ReportPart.entries.forEach { p ->
                        app.tandem.ui.components.CheckCard(p.title, p.name in parts, { parts = if (p.name in parts) parts - p.name else parts + p.name },
                            detail = "In your own words, so check them for names first.".takeIf { p == ReportPart.ACTIVITIES && data.activities.isNotEmpty() })
                    }
                    Text("From when", style = MaterialTheme.typography.titleMedium)
                    ReportRange.entries.forEach { r ->
                        app.tandem.ui.components.ChoiceCard(r.title, range == r, { range = r })
                    }
                    // Said before sharing, so nobody shares further back than they meant to.
                    if (ReportPart.CHECK_UPS.name in parts && range != ReportRange.EVERYTHING && data.checkUps.isNotEmpty()) {
                        Note("To show change, the PDF may also include up to ${app.tandem.core.progress.TwoThings.SHOWN - 1} check-ups from before these dates.")
                    }
                }
                // Outside the scrolling part, so the reason is always beside the button it explains.
                if (parts.isEmpty()) Text(
                    "Tick at least one thing to make a PDF.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
              }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(enabled = parts.isNotEmpty(), onClick = {
                    askShare = false
                    val report = CareReport.build(data, range, java.time.LocalDate.now(), moveNames)
                        .copy(parts = ReportPart.entries.filter { it.name in parts }.toSet(), plannedPerWeek = plannedPerWeek, profileCode = profileCode)
                    app.tandem.data.CareReportPdf.share(context, report)
                }) { Text("Make PDF") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { askShare = false }) { Text("Cancel") }
            },
        )
    }
}

/** What they added this month, newest first. Tapping one opens it to change or delete. */
@Composable
private fun ActivityList(all: List<ActivityRecord>, onOpen: (Long) -> Unit) {
    if (all.isEmpty()) return
    var showAll by rememberSaveable { mutableStateOf(false) }
    val today = java.time.LocalDate.now()
    SectionTitle("Activities you added")
    SoftCard {
        (if (showAll) all else all.take(FIRST_FEW)).forEachIndexed { i, a ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = "Change or delete") { onOpen(a.id) }
                    .heightIn(min = 56.dp)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(a.what, style = MaterialTheme.typography.titleMedium)
                    Text(Activities.line(a, today), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Outlined.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (all.size > FIRST_FEW) androidx.compose.material3.TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Show fewer" else "Show all ${all.size}") }
    }
}

private const val FIRST_FEW = 5

@Composable
private fun Count(value: Int, one: String, many: String, modifier: Modifier) {
    SoftCard(modifier) {
        Text("$value", style = MaterialTheme.typography.headlineMedium)
        Text(if (value == 1) one else many, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Legend(glyph: @Composable () -> Unit, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        glyph()
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A plain bar with the count written beside it. Still, no animation. */
@Composable
private fun CountBar(label: String, count: Int, total: Int, color: Color) {
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(72.dp))
        Box(
            Modifier
                .weight(1f)
                .height(14.dp)
                .clip(MaterialTheme.shapes.small)
                .border(1.dp, outline, MaterialTheme.shapes.small),
        ) {
            val share = if (total == 0) 0f else count.toFloat() / total
            if (share > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(share)
                        .height(14.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(color),
                )
            }
        }
        Text(if (count == 1) "1 day" else "$count days", style = MaterialTheme.typography.bodyMedium)
    }
}

/** A small letter on a day. Shapes already stand for energy, so these are letters. */
@Composable
private fun MarkLetter(letter: String) =
    Text(letter, style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)

/** Quiet marks on a day: a session that ended early, one followed by feeling worse, the day that was, or an activity they added. */
data class DayMarks(val endedEarly: Boolean = false, val worseAfter: Boolean = false, val feltWorse: Boolean = false, val activity: Boolean = false)

internal fun marksFor(month: YearMonth, data: LogData, protecting: Boolean = false): Map<Int, DayMarks> {
    fun days(dates: Collection<String>) = dates.mapNotNull { d -> runCatching { java.time.LocalDate.parse(d) }.getOrNull() }
        .filter { YearMonth.from(it) == month }.map { it.dayOfMonth }.toSet()
    val early = days(data.sessions.filter { it.stoppedEarly }.map { it.date })
    val worse = days(data.afterwards.filterValues { it == app.tandem.core.checkin.Afterward.WORSE }.keys)
    val felt = if (!protecting) emptySet() else days(data.afterDays.filter { it.answer == app.tandem.core.checkin.Afterward.WORSE }.mapNotNull { it.day?.toString() })
    val active = days(data.activities.map { it.date })
    return (early + worse + felt + active).associateWith { DayMarks(it in early, it in worse, it in felt, it in active) }
}

/** The month at a glance: each day's energy shape, plus a small diamond on a foggy day. Used on Home too. */
@Composable
fun MonthCalendar(month: YearMonth, days: Map<Int, Pair<Energy?, Fog?>>, outline: Color, marks: Map<Int, DayMarks> = emptyMap()) {
    val first = month.atDay(1).dayOfWeek.value % 7 // Sunday = 0
    val length = month.lengthOfMonth()
    val heads = listOf("S", "M", "T", "W", "T", "F", "S")
    val fullHeads = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            heads.forEachIndexed { i, h ->
                Text(
                    h,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = fullHeads[i] },
                )
            }
        }
        val cells = first + length
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0 until 7) {
                    val day = r * 7 + c - first + 1
                    Box(Modifier.weight(1f)) {
                        if (day in 1..length) DayCell(month, day, days[day], outline, marks[day] ?: DayMarks())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayCell(month: YearMonth, day: Int, entry: Pair<Energy?, Fog?>?, outline: Color, marks: DayMarks) {
    val energy = entry?.first
    val fog = entry?.second
    val name = month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val description = buildString {
        append("$name $day: ")
        if (entry == null) append("no check-in") else {
            append(energy?.let { "${it.word} energy" } ?: "energy not noted")
            if (fog == Fog.FOGGY) append(", foggy")
        }
        if (marks.endedEarly) append(", a session ended early")
        if (marks.worseAfter) append(", worse than usual in the days after")
        if (marks.feltWorse) append(", a day you felt worse")
        if (marks.activity) append(", an activity you added")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
            .padding(vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("$day", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (energy != null) DayGlyph(energy.shape, energyFill(energy), outline, size = 14.dp)
            if (fog == Fog.FOGGY) DayGlyph(DayShape.DIAMOND, Palette.Lavender, outline, size = 10.dp)
            if (energy == null && fog != Fog.FOGGY) Spacer(Modifier.size(14.dp))
        }
        if (marks != DayMarks()) FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)) {
            if (marks.endedEarly) MarkLetter("E")
            if (marks.worseAfter) MarkLetter("W")
            if (marks.feltWorse) MarkLetter("F")
            if (marks.activity) MarkLetter("A")
        }
    }
}
