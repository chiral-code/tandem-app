package app.tandem.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.tandem.R
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.log.Activities
import app.tandem.core.log.CareReport
import app.tandem.core.log.ReportPart
import app.tandem.core.session.Rating
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Draws the care-team record as a PDF and hands it to the phone's share sheet.
 * The file is made only when the person taps Share, lives in the app's cache,
 * and leaves the phone only through an app the person picks.
 */
object CareReportPdf {

    private const val PAGE_W = 792   // US Letter on its side, in points
    private const val PAGE_H = 612
    private const val MARGIN = 36f
    private val longFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
    private const val NONE = "\u2013"

    /**
     * The look follows what health services and label studies agree on: a plain sans-serif at 12
     * points, with notes and column names at 11, black on white, left-aligned, sentence case.
     * Atkinson Hyperlegible is used because its letters and numbers are hard to mix up. Every
     * section sits in its own box, and the page is on its side so each fact gets its own column.
     */
    fun write(context: Context, report: CareReport, made: LocalDate, out: File) {
        val doc = PdfDocument()
        val sessions = ReportPart.SESSIONS in report.parts
        val checkIns = ReportPart.CHECK_INS in report.parts
        val heart = ReportPart.HEART in report.parts
        val moves = ReportPart.MOVES in report.parts
        val own = if (ReportPart.ACTIVITIES in report.parts) report.activities else emptyList()
        val dates = "${report.from.format(longFmt)} to ${report.to.format(longFmt)}"
        // The weekday helps with this month; the year matters once there are two of them.
        val oneYear = report.from.year == report.to.year
        fun day(d: LocalDate) = d.format(if (oneYear) dayFmt else longFmt)
        val pens = Pens(
            ResourcesCompat.getFont(context, R.font.atkinson_regular) ?: Typeface.SANS_SERIF,
            ResourcesCompat.getFont(context, R.font.atkinson_bold) ?: Typeface.DEFAULT_BOLD,
        )
        Writer(doc, pens, footer = "Tandem activity record  \u00b7  $dates  \u00b7  Contains health information").apply {
            letterhead("Tandem", "Activity record", listOfNotNull(dates, report.profileCode?.let { "Profile $it" }, "Made ${made.format(longFmt)}"))
            small(if (own.isEmpty()) "Self-reported check-ins and app sessions. This record has no name in it." else "Self-reported check-ins, app sessions and activities. Tandem puts no name in this record.")

            section("Summary") {
                val stats = buildList {
                    if (sessions) {
                        val aWeek = report.plannedPerWeek?.let { ". That is %.1f a week, with %d planned".format(Locale.getDefault(), report.sessionCount / report.weeks, it) }.orEmpty()
                        add("${report.sessionCount}" to (if (report.sessionCount == 1) "session" else "sessions") + aWeek)
                        add("${report.totalMinutes}" to if (own.isEmpty()) "minutes in all" else "minutes in sessions")
                    }
                    if (own.isNotEmpty()) add("${own.size}" to if (own.size == 1) "activity they added" else "activities they added")
                    if (checkIns) add("${report.days.size}" to if (report.days.size == 1) "day checked in" else "days checked in")
                    val rated = report.sessions.count { it.feltStep != null }
                    if (sessions && rated > 0) add("${report.sessions.count { it.feltStep == 2 }} of $rated" to "sessions felt about right")
                }
                if (stats.isEmpty()) body("Only the parts picked for sharing are below.") else stats(stats)
            }

            if (sessions && report.sessions.isNotEmpty()) section("Days to ask about") {
                val ask = report.askAbout
                val over = if (heart) ", stopped early, or went over their heart-rate ceiling" else " or stopped early"
                small("Days they felt worse$over. Stopping early is always okay, for any reason.")
                if (ask.isEmpty()) body("None noted in these dates.") else {
                    val cols = if (checkIns) floatArrayOf(0.13f, 0.42f, 0.23f, 0.22f) else floatArrayOf(0.13f, 0.60f, 0.27f)
                    header(listOfNotNull("Date", "What happened", "Game", "How the day started".takeIf { checkIns }).map { Cell(it) }, cols)
                    ask.forEach { a ->
                        row(listOfNotNull(Cell(day(a.date), bold = true), Cell(a.what), Cell(a.games.ifEmpty { NONE }), Cell(a.arrived ?: NONE).takeIf { checkIns }), cols)
                    }
                }
            }

            val latest = report.latestCheckUp
            if (ReportPart.CHECK_UPS in report.parts && latest != null) {
                val boxes = ReportBoxes(pens)
                val others = when (report.otherMoves) {
                    0 -> ""
                    1 -> " 1 more check-up in these dates used a different move, so it isn't compared here."
                    else -> " ${report.otherMoves} more check-ups in these dates used a different move, so they aren't compared here."
                }
                pair(
                    Panel("What happens when they do two things at once?") { c, x, y, w -> boxes.now(report, latest, c, x, y, w) },
                    Panel("Is it getting easier?") { c, x, y, w -> boxes.overTime(report, c, x, y, w) },
                    "From a three-minute activity in Tandem, offered about once a month. It is not a clinical test, and practice alone can bring the lines closer.$others",
                )
            }

            if (sessions) section("Sessions") {
                if (report.sessions.isEmpty()) body("No sessions in these dates.") else {
                    val cols = if (moves) floatArrayOf(0.12f, 0.17f, 0.08f, 0.06f, 0.055f, 0.255f, 0.26f) else floatArrayOf(0.12f, 0.24f, 0.1f, 0.09f, 0.09f, 0.36f)
                    header(
                        listOfNotNull(
                            Cell("Date"), Cell("Game"), Cell("Minutes", center = true), Cell("Cues", center = true),
                            Cell("Felt", center = true), Cell("Moves and reps").takeIf { moves }, Cell("Notes"),
                        ),
                        cols, feltKey = true,
                    )
                    report.sessions.forEach { s ->
                        val notes = buildList {
                            if (s.endedEarly) add("Ended early")
                            if (heart) s.heart?.let { add(it) }
                            if (heart && s.gatesSkipped > 0) add(if (s.gatesSkipped == 1) "1 rest ended above the ceiling" else "${s.gatesSkipped} rests ended above the ceiling")
                            s.minutesPicked?.let { add("Picked $it minutes") }
                            s.beatSec?.let { add("On a beat, $it s") }
                            s.recall?.let { add(it) }
                        }
                        row(
                            listOfNotNull(
                                Cell(day(s.date), bold = true), Cell(s.game), Cell(s.minutes?.toString() ?: NONE, center = true),
                                Cell("${s.cuesDone}", center = true),
                                Cell(if (s.feltStep == null) NONE else "", center = true, felt = s.feltStep),
                                Cell(s.movesShort.joinToString(", ").ifEmpty { "Not recorded" }, whole = s.movesShort).takeIf { moves },
                                Cell(notes.joinToString(". "), lead = "Felt worse".takeIf { s.feltWorse }),
                            ),
                            cols,
                        )
                    }
                }
            }

            if (own.isNotEmpty()) section("Activities they added") {
                small("Things they did away from the app, in their own words, with their own idea of how long.")
                val cols = floatArrayOf(0.14f, 0.56f, 0.18f, 0.12f)
                header(listOf(Cell("Date"), Cell("What they did"), Cell("How long"), Cell("Felt", center = true)), cols, feltKey = true)
                own.forEach { a ->
                    row(listOf(Cell(day(a.date), bold = true), Cell(a.what), Cell(a.minutes?.let(Activities::minuteWords) ?: NONE), Cell(if (a.feltStep == null) NONE else "", center = true, felt = a.feltStep)), cols)
                }
            }

            if (checkIns) section("Daily check-ins") {
                if (report.days.isEmpty()) body("No check-ins in these dates.") else {
                    val words = Feeling.entries.filter { report.feelingCount(it) > 0 }.joinToString(", ") { "${it.word.lowercase()} ${report.feelingCount(it)}" }
                    small(
                        listOfNotNull(
                            "Totals in days.  Energy: " + Energy.entries.joinToString(", ") { "${it.word.lowercase()} ${report.energyCount(it)}" },
                            "Brain fog: " + Fog.entries.joinToString(", ") { "${it.word.lowercase()} ${report.fogCount(it)}" },
                            words.takeIf { it.isNotEmpty() }?.let { "Feeling words: $it" },
                        ).joinToString(".  ") + ".",
                    )
                    halves(
                        listOf("Date", "Energy", "Brain fog", "Feeling words").map { Cell(it) },
                        report.days.map { d ->
                            listOf(Cell(day(d.date), bold = true), Cell(d.energy?.word ?: NONE), Cell(d.fog?.word ?: NONE), Cell(d.feelings.joinToString(", ") { it.word }.ifEmpty { NONE }))
                        },
                        floatArrayOf(0.26f, 0.16f, 0.19f, 0.39f),
                    )
                }
            }
            finish()
        }
        out.parentFile?.mkdirs()
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    /** Makes the PDF in the cache and opens the share sheet. */
    fun share(context: Context, report: CareReport) {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // keep only the newest copy
        val file = File(dir, "tandem-record-${report.from}-to-${report.to}.pdf")
        write(context, report, LocalDate.now(), file)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Tandem activity record")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share the record").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** The logo's loop, from the same drawing as the app's icon, on a 560 by 520 grid. */
    private const val LOOP = "M82,402 C200,388 300,342 345,292 C392,240 398,140 312,124 C238,112 214,196 252,246 C285,292 340,322 412,322 C470,322 510,312 540,298"

    /**
     * One place in a table. [felt] draws 1, 2 or 3 in a small box, with 3 on dark. [whole] is a
     * list whose items stay on one line each where they fit. [lead] is a bold line above the rest.
     */
    private class Cell(val text: String, val bold: Boolean = false, val center: Boolean = false, val felt: Int? = null, val whole: List<String>? = null, val lead: String? = null)

    /** A box that sits beside another. [draw] gives back its height and only measures without a canvas. */
    private class Panel(val title: String, val draw: (c: Canvas?, x: Float, y: Float, w: Float) -> Float)

    /**
     * A small text-flow helper: wraps lines, starts new pages as it goes, and keeps each section
     * in a box. A box that runs onto the next page is closed and opened again there, with its
     * title and column names, so a page always says what it is showing.
     */
    private class Writer(val doc: PdfDocument, val pens: Pens, val footer: String) {
        private var pageNo = 0
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 0f
        private var boxTitle: String? = null
        private var boxTop = 0f
        private var again: (() -> Unit)? = null
        private var inset = 0f
        private val left get() = MARGIN + inset
        private val width get() = PAGE_W - 2 * MARGIN - 2 * inset
        private val bottom = PAGE_H - MARGIN - 4f
        private val floor get() = bottom - (if (boxTitle != null) PAD else 0f)

        private fun ensure(height: Float) {
            if (canvas == null || y + height > floor) newPage()
        }

        private fun newPage() {
            if (boxTitle != null && canvas != null) closeBox()
            page?.let { doc.finishPage(it) }
            pageNo++
            val p = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            page = p
            canvas = p.canvas
            canvas?.drawText("$footer  \u00b7  Page $pageNo", MARGIN, PAGE_H - MARGIN / 2, pens.letters(9f, color = Pens.SOFT))
            y = MARGIN
            boxTitle?.let { openBox("$it, continued") }
            again?.invoke()
        }

        /** The logo tile and name, with the dates beside them on the right. */
        fun letterhead(name: String, title: String, facts: List<String>) {
            ensure(80f)
            val c = canvas ?: return
            val size = 50f
            c.drawRoundRect(RectF(MARGIN, y, MARGIN + size, y + size), size * 0.24f, size * 0.24f, pens.fill(0xFF24282C.toInt()))
            val loop = androidx.core.graphics.PathParser.createPathFromPathData(LOOP)
            val scale = size * 0.68f / 488f
            loop.transform(android.graphics.Matrix().apply { setTranslate(-311f, -262f); postScale(scale, scale); postTranslate(MARGIN + size / 2, y + size / 2) })
            c.drawPath(loop, pens.line(0xFFE8BA4C.toInt(), 30f * scale).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND })
            c.drawText(name, MARGIN + size + 13f, y + 24f, pens.letters(23f, bold = true))
            c.drawText(title, MARGIN + size + 13f, y + 43f, pens.letters(14f, color = Pens.SOFT))
            val p = pens.letters(12f)
            val widest = facts.maxOf(p::measureText)
            facts.forEachIndexed { i, t -> c.drawText(t, PAGE_W - MARGIN - widest, y + 14f + i * 16f, p) }
            y += size + 9f
            c.drawLine(MARGIN, y, PAGE_W - MARGIN, y, pens.line(0xFF24282C.toInt(), 1.5f))
            y += 3f
        }

        /** One boxed section with a shaded title bar. */
        fun section(title: String, content: Writer.() -> Unit) {
            y += GAP
            // Never a title alone at the foot of a page.
            if (canvas == null || y + 100f > bottom) newPage()
            boxTitle = title
            openBox(title)
            content()
            again = null
            closeBox()
            boxTitle = null
        }

        /** Two boxes of the same height, side by side and never split over pages, with a note under them. */
        fun pair(first: Panel, second: Panel, note: String) {
            y += GAP
            val w = (PAGE_W - 2 * MARGIN - GAP) / 2
            val inner = w - 2 * PAD
            val h = BAR + 6f + maxOf(first.draw(null, 0f, 0f, inner), second.draw(null, 0f, 0f, inner)) + 9f
            val p = pens.letters(11f, color = Pens.SOFT)
            val noteH = pens.wrap(note, p, width).size * p.textSize * Pens.LINE
            if (canvas == null || y + h + 3f + noteH > bottom) newPage()
            listOf(first, second).forEachIndexed { i, b ->
                val x = MARGIN + i * (w + GAP)
                bar(b.title, x, w)
                b.draw(canvas, x + PAD, y + BAR + 6f, inner)
                edge(x, y, w, y + h)
            }
            y += h + 3f
            small(note)
        }

        private fun bar(title: String, x: Float, w: Float) {
            canvas?.drawRoundRect(RectF(x, y, x + w, y + BAR), RADIUS, RADIUS, pens.fill(0xFFECEEF1.toInt()))
            canvas?.drawText(title, x + PAD, y + 17f, pens.letters(13.5f, bold = true))
            canvas?.drawLine(x, y + BAR, x + w, y + BAR, pens.line(Pens.EDGE, 1f))
        }

        private fun edge(x: Float, top: Float, w: Float, end: Float) {
            canvas?.drawRoundRect(RectF(x, top, x + w, end), RADIUS, RADIUS, pens.line(Pens.EDGE, 1.2f))
        }

        private fun openBox(title: String) {
            boxTop = y
            bar(title, MARGIN, PAGE_W - 2 * MARGIN)
            y += BAR + 5f
            inset = PAD
        }

        private fun closeBox() {
            y += 5f
            inset = 0f
            edge(MARGIN, boxTop, PAGE_W - 2 * MARGIN, y)
        }

        private fun text(t: String, p: Paint) {
            val lh = p.textSize * Pens.LINE
            pens.wrap(t, p, width).forEach { l ->
                ensure(lh)
                y += lh
                canvas?.drawText(l, left, y - p.textSize * 0.32f, p)
            }
        }

        fun body(t: String) = text(t, pens.letters(12f))
        fun small(t: String) {
            text(t, pens.letters(11f, color = Pens.SOFT))
            if (boxTitle != null) y += 4f
        }

        /** A few big numbers side by side, each with its words under it. */
        fun stats(all: List<Pair<String, String>>) {
            val big = pens.letters(21f, bold = true)
            val under = pens.letters(12f)
            val w = width / all.size
            val lh = under.textSize * Pens.LINE
            val lines = all.map { pens.wrap(it.second, under, w - 22f) }
            val h = 25f + lines.maxOf { it.size } * lh
            ensure(h)
            all.forEachIndexed { i, (n, _) ->
                val x = left + i * w
                canvas?.drawText(n, x, y + 20f, big)
                lines[i].forEachIndexed { k, l -> canvas?.drawText(l, x, y + 25f + (k + 1) * lh - 4f, under) }
                if (i > 0) canvas?.drawLine(x - 12f, y + 2f, x - 12f, y + h, pens.line(0xFFB9BDC3.toInt(), 1f))
            }
            y += h
        }

        private fun paint(cell: Cell, head: Boolean) = pens.letters(if (head) 11f else 12f, bold = head || cell.bold)

        private fun lines(cell: Cell, w: Float, head: Boolean): List<String> {
            val p = paint(cell, head)
            // Spaces inside a move are held together, so "Side steps x2" isn't split across lines.
            val t = cell.whole?.takeIf { it.isNotEmpty() }?.joinToString(", ") { m -> if (p.measureText("$m,") <= w) m.replace(' ', HELD) else m } ?: cell.text
            return listOfNotNull(cell.lead) + pens.wrap(t, p, w).map { it.replace(HELD, ' ') }
        }

        private fun heightOf(cells: List<Cell>, cols: FloatArray, w: Float, head: Boolean = false): Float =
            cells.indices.maxOf { lines(cells[it], cols[it] * w - 8f, head).size } * 12f * Pens.LINE + 6f

        /** Draws one row at the current height, from [x] in a width of [w], and says how tall it was. */
        private fun drawRow(cells: List<Cell>, cols: FloatArray, x: Float, w: Float, head: Boolean = false): Float {
            val lh = 12f * Pens.LINE
            val h = heightOf(cells, cols, w, head)
            var at = x
            cells.forEachIndexed { i, cell ->
                val p = paint(cell, head)
                val room = cols[i] * w - 8f
                lines(cell, room, head).forEachIndexed { n, l ->
                    val ink = if (n == 0 && cell.lead != null) pens.letters(12f, bold = true) else p
                    canvas?.drawText(l, if (cell.center) at + (room - p.measureText(l)) / 2 else at, y + (n + 1) * lh - 4f, ink)
                }
                cell.felt?.let { felt(it, at + room / 2, y + lh / 2 + 0.5f) }
                at += cols[i] * w
            }
            canvas?.drawLine(x, y + h - 2.5f, x + w, y + h - 2.5f, pens.line(if (head) Pens.EDGE else 0xFFD5D8DC.toInt(), if (head) 1f else 0.7f))
            return h
        }

        private fun felt(n: Int, cx: Float, cy: Float) {
            val box = RectF(cx - 8.5f, cy - 7.5f, cx + 8.5f, cy + 7.5f)
            if (n == 3) canvas?.drawRoundRect(box, 3.5f, 3.5f, pens.fill(Pens.INK))
            canvas?.drawRoundRect(box, 3.5f, 3.5f, pens.line(if (n == 3) Pens.INK else Pens.EDGE, 1f))
            val p = pens.letters(12f, bold = true, color = if (n == 3) Pens.WHITE else Pens.INK)
            canvas?.drawText("$n", cx - p.measureText("$n") / 2, cy + 4.3f, p)
        }

        /** Column names, drawn again on every page the table reaches, so none has to be remembered. */
        fun header(cells: List<Cell>, cols: FloatArray, feltKey: Boolean = false) {
            val draw = {
                if (feltKey) key()
                y += drawRow(cells, cols, left, width, head = true) + 1f
            }
            ensure(80f)
            draw()
            again = draw
        }

        /** What the numbers under "Felt" stand for. */
        private fun key() {
            val p = pens.letters(12f)
            val b = pens.letters(12f, bold = true)
            canvas?.drawText("Felt:", left, y + 13f, b)
            var x = left + b.measureText("Felt:") + 12f
            Rating.entries.forEachIndexed { i, r ->
                felt(i + 1, x + 8.5f, y + 9f)
                canvas?.drawText(r.word, x + 22f, y + 13f, p)
                x += 22f + p.measureText(r.word) + 18f
            }
            y += 20f
        }

        fun row(cells: List<Cell>, cols: FloatArray) {
            ensure(heightOf(cells, cols, width))
            y += drawRow(cells, cols, left, width)
        }

        /**
         * A narrow table in two columns, read down the left and then down the right. On a long
         * record each page is finished, left and right, before the next one starts.
         */
        fun halves(head: List<Cell>, rows: List<List<Cell>>, cols: FloatArray) {
            val gap = 24f
            ensure(70f)
            var rest = rows
            while (rest.isNotEmpty()) {
                val w = (width - gap) / 2
                val headH = heightOf(head, cols, w, head = true) + 1f
                val room = floor - y - headH
                fun tall(r: List<List<Cell>>) = r.sumOf { heightOf(it, cols, w).toDouble() }.toFloat()
                fun fit(r: List<List<Cell>>): Int {
                    var used = 0f
                    return r.takeWhile { used += heightOf(it, cols, w); used <= room }.size.coerceAtLeast(1)
                }
                val half = (rest.size + 1) / 2
                val fits = tall(rest.take(half)) <= room && tall(rest.drop(half)) <= room
                val a = rest.take(if (fits) half else fit(rest))
                val after = rest.drop(a.size)
                val b = if (after.isEmpty()) emptyList() else after.take(if (fits) after.size else fit(after))
                val top = y
                var end = y
                listOf(a, b).forEachIndexed { i, part ->
                    if (part.isEmpty()) return@forEachIndexed
                    val x = left + i * (w + gap)
                    y = top
                    y += drawRow(head, cols, x, w, head = true) + 1f
                    part.forEach { y += drawRow(it, cols, x, w) }
                    end = maxOf(end, y)
                }
                y = end
                rest = after.drop(b.size)
                if (rest.isNotEmpty()) newPage()
            }
        }

        fun finish() {
            if (canvas == null) newPage()
            page?.let { doc.finishPage(it) }
        }

        private companion object {
            const val PAD = 11f
            const val GAP = 10f
            const val BAR = 24f
            const val RADIUS = 7f
            const val HELD = '\u00a0'
        }
    }
}
