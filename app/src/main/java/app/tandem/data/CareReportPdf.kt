package app.tandem.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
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
import app.tandem.core.log.CareReport
import app.tandem.core.log.ReportPart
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

    private const val PAGE_W = 612   // US Letter, in points
    private const val PAGE_H = 792
    private const val MARGIN = 42f
    private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())
    private val shortFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

    /**
     * The look follows what health services and label studies agree on: a plain sans-serif at 12
     * points or more, black on white, left-aligned, sentence case. Atkinson Hyperlegible is used
     * because its letters and numbers are hard to mix up. Every section sits in its own box.
     */
    fun write(context: Context, report: CareReport, made: LocalDate, out: File) {
        val doc = PdfDocument()
        val sessions = ReportPart.SESSIONS in report.parts
        val checkIns = ReportPart.CHECK_INS in report.parts
        val heart = ReportPart.HEART in report.parts
        val dates = "${report.from.format(shortFmt)} to ${report.to.format(shortFmt)}"
        val fonts = Fonts(
            ResourcesCompat.getFont(context, R.font.atkinson_regular) ?: Typeface.SANS_SERIF,
            ResourcesCompat.getFont(context, R.font.atkinson_bold) ?: Typeface.DEFAULT_BOLD,
        )
        Writer(doc, fonts, footer = "Tandem activity record  \u00b7  $dates  \u00b7  Contains health information").apply {
            letterhead("Tandem", "Activity record", listOfNotNull(dates, report.profileCode?.let { "Profile $it" }, "Made ${made.format(shortFmt)}"))
            small("Self-reported check-ins and app sessions. This record has no name in it.")

            if (report.first.isNotEmpty()) section("Worth seeing first") {
                report.first.forEach { body(it) }
            }

            section("Summary") {
                if (sessions) {
                    row(listOf("Sessions", "${report.sessionCount}"), SUMMARY_COLS)
                    report.plannedPerWeek?.let {
                        row(listOf("Sessions a week", "%.1f, with %d planned".format(Locale.getDefault(), report.sessionCount / report.weeks, it)), SUMMARY_COLS)
                    }
                    row(listOf("Session minutes in all", "${report.totalMinutes}"), SUMMARY_COLS)
                    row(listOf("Felt worse after a session", "${report.feltWorseCount}"), SUMMARY_COLS)
                }
                if (checkIns) {
                    row(listOf("Check-in days", "${report.days.size}"), SUMMARY_COLS)
                    row(listOf("Energy", Energy.entries.joinToString(", ") { "${it.word} ${report.energyCount(it)}" }), SUMMARY_COLS)
                    row(listOf("Brain fog", Fog.entries.joinToString(", ") { "${it.word} ${report.fogCount(it)}" }), SUMMARY_COLS)
                    row(listOf("Feeling words", Feeling.entries.joinToString(", ") { "${it.word} ${report.feelingCount(it)}" }), SUMMARY_COLS)
                }
                if (!sessions && !checkIns) body("Only the parts picked for sharing are below.")
            }

            if (ReportPart.CHECK_UPS in report.parts && report.checkUps.isNotEmpty()) section("Check-ups") {
                small("One minute each of moving only, remembering only, and both. Cost is the average drop from alone to together.")
                row(listOf("Date", "Cost", "Moves a minute", "Remembered"), CHECK_COLS, bold = true)
                report.checkUps.forEach { c ->
                    fun of12(x: Double) = "${Math.round(x * 12)} of 12"
                    row(
                        listOf(
                            LocalDate.parse(c.date).format(dateFmt), c.percent?.let { "$it%" } ?: "\u2013",
                            "${c.movesAlone} alone, ${c.movesTogether} both", "${of12(c.recallAlone)} alone, ${of12(c.recallTogether)} both",
                        ),
                        CHECK_COLS,
                    )
                }
            }

            if (checkIns) section("Daily check-ins") {
                if (report.days.isEmpty()) body("No check-ins in these dates.") else {
                    row(listOf("Date", "Energy", "Brain fog", "Feeling words"), DAY_COLS, bold = true)
                    report.days.forEach { d ->
                        row(
                            listOf(d.date.format(dateFmt), d.energy?.word ?: "\u2013", d.fog?.word ?: "\u2013", d.feelings.joinToString(", ") { it.word }.ifEmpty { "\u2013" }),
                            DAY_COLS,
                        )
                    }
                }
            }

            if (sessions) section("Sessions") {
                if (report.sessions.isEmpty()) body("No sessions in these dates.") else {
                    row(listOf("Date", "Game", "Minutes", "Rounds", "Cues", "Felt"), SESSION_COLS, bold = true)
                    report.sessions.forEach { s ->
                        val notes = buildList {
                            s.minutesPicked?.let { add("Picked $it minutes") }
                            s.how?.let { add(it) }
                            if (heart) s.heart?.let { add(it) }
                            if (heart && s.gatesSkipped > 0) add(if (s.gatesSkipped == 1) "1 rest ended above the ceiling" else "${s.gatesSkipped} rests ended above the ceiling")
                            if (ReportPart.MOVES in report.parts) add("Moves: " + s.moves.joinToString(", ").ifEmpty { "not recorded" })
                            if (s.endedEarly) add("Ended early")
                            if (s.feltWorse) add("Said they felt worse")
                        }
                        row(
                            listOf(s.date.format(dateFmt), s.game, s.minutes?.toString() ?: "\u2013", "${s.roundsDone} of ${s.roundsPlanned}", "${s.cuesDone}", s.felt ?: "\u2013"),
                            SESSION_COLS,
                            under = notes.joinToString(". ").ifEmpty { null },
                        )
                    }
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

    private val SUMMARY_COLS = floatArrayOf(0.40f, 0.60f)
    private val CHECK_COLS = floatArrayOf(0.25f, 0.11f, 0.28f, 0.36f)
    private val DAY_COLS = floatArrayOf(0.28f, 0.16f, 0.18f, 0.38f)
    private val SESSION_COLS = floatArrayOf(0.25f, 0.24f, 0.13f, 0.13f, 0.09f, 0.16f)

    private class Fonts(val regular: Typeface, val bold: Typeface)

    /** The logo's loop, from the same drawing as the app's icon, on a 560 by 520 grid. */
    private const val LOOP = "M82,402 C200,388 300,342 345,292 C392,240 398,140 312,124 C238,112 214,196 252,246 C285,292 340,322 412,322 C470,322 510,312 540,298"

    /**
     * A small text-flow helper: wraps lines, starts new pages as it goes, and keeps each section
     * in a box. A box that runs onto the next page is closed and opened again there, with its
     * title, so a page always says what it is showing.
     */
    private class Writer(val doc: PdfDocument, val fonts: Fonts, val footer: String) {
        private var pageNo = 0
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 0f
        private var boxTitle: String? = null
        private var boxTop = 0f
        private var columns: Pair<List<String>, FloatArray>? = null
        private var inset = 0f
        private val left get() = MARGIN + inset
        private val width get() = PAGE_W - 2 * MARGIN - 2 * inset
        private val bottom = PAGE_H - MARGIN - 6f
        private val ink = 0xFF16181B.toInt()
        private val soft = 0xFF44474B.toInt()
        private val edge = 0xFF6B6F75.toInt()

        private fun paint(size: Float, bold: Boolean = false, color: Int = ink) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) fonts.bold else fonts.regular
        }

        private fun line(color: Int, thick: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = thick }

        private fun ensure(height: Float) {
            if (canvas == null || y + height > bottom - (if (boxTitle != null) PAD else 0f)) newPage()
        }

        private fun newPage() {
            if (boxTitle != null && canvas != null) closeBox()
            page?.let { doc.finishPage(it) }
            pageNo++
            val p = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
            page = p
            canvas = p.canvas
            canvas?.drawText("$footer  \u00b7  Page $pageNo", MARGIN, PAGE_H - MARGIN / 2, paint(9f, color = soft))
            y = MARGIN
            boxTitle?.let { openBox("$it, continued") }
            // The column names come along, so no table has to be read from memory.
            columns?.let { (cells, cols) -> row(cells, cols, bold = true) }
        }

        /** The logo tile and name, with the dates beside them on the right. */
        fun letterhead(name: String, title: String, facts: List<String>) {
            ensure(80f)
            val c = canvas ?: return
            val size = 58f
            c.drawRoundRect(RectF(MARGIN, y, MARGIN + size, y + size), size * 0.24f, size * 0.24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF24282C.toInt() })
            val loop = androidx.core.graphics.PathParser.createPathFromPathData(LOOP)
            val scale = size * 0.68f / 488f
            loop.transform(android.graphics.Matrix().apply { setTranslate(-311f, -262f); postScale(scale, scale); postTranslate(MARGIN + size / 2, y + size / 2) })
            c.drawPath(loop, line(0xFFE8BA4C.toInt(), 30f * scale).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND })
            c.drawText(name, MARGIN + size + 14f, y + 27f, paint(24f, bold = true))
            c.drawText(title, MARGIN + size + 14f, y + 49f, paint(15f, color = soft))
            val p = paint(11f)
            val widest = facts.maxOf(p::measureText)
            facts.forEachIndexed { i, t -> c.drawText(t, PAGE_W - MARGIN - widest, y + 15f + i * 16f, p) }
            y += size + 12f
            c.drawLine(MARGIN, y, PAGE_W - MARGIN, y, line(0xFF24282C.toInt(), 1.5f))
            y += 4f
        }

        /** One boxed section with a shaded title bar. */
        fun section(title: String, content: Writer.() -> Unit) {
            y += 12f
            // Never a title alone at the foot of a page.
            if (canvas == null || y + 96f > bottom) newPage()
            boxTitle = title
            openBox(title)
            content()
            closeBox()
            boxTitle = null
            columns = null
        }

        private fun openBox(title: String) {
            boxTop = y
            val full = PAGE_W - 2 * MARGIN
            canvas?.drawRoundRect(RectF(MARGIN, y, MARGIN + full, y + BAR), RADIUS, RADIUS, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFECEEF1.toInt() })
            canvas?.drawText(title, MARGIN + PAD, y + 18.5f, paint(14f, bold = true))
            canvas?.drawLine(MARGIN, y + BAR, MARGIN + full, y + BAR, line(edge, 1f))
            y += BAR + 6f
            inset = PAD
        }

        private fun closeBox() {
            y += 7f
            inset = 0f
            canvas?.drawRoundRect(RectF(MARGIN, boxTop, PAGE_W - MARGIN, y), RADIUS, RADIUS, line(edge, 1.2f))
        }

        private fun wrap(text: String, p: Paint, w: Float): List<String> {
            val lines = mutableListOf<String>()
            var line = ""
            for (word in text.split(" ")) {
                val next = if (line.isEmpty()) word else "$line $word"
                if (p.measureText(next) <= w || line.isEmpty()) line = next else {
                    lines += line
                    line = word
                }
            }
            if (line.isNotEmpty()) lines += line
            return lines.ifEmpty { listOf("") }
        }

        private fun text(t: String, p: Paint) {
            val lh = p.textSize * LINE
            wrap(t, p, width).forEach { l ->
                ensure(lh)
                y += lh
                canvas?.drawText(l, left, y - p.textSize * 0.32f, p)
            }
        }

        fun body(t: String) = text(t, paint(12f))
        fun small(t: String) = text(t, paint(11f, color = soft))

        /** One line of a table, with a thin rule under it. [under] is a note across the whole width. */
        fun row(cells: List<String>, cols: FloatArray, bold: Boolean = false, under: String? = null) {
            if (bold) columns = null
            val p = paint(12f, bold)
            val lh = p.textSize * LINE
            val note = paint(11f, color = soft)
            val noteLines = under?.let { wrap(it, note, width) }.orEmpty()
            val wrapped = cells.mapIndexed { i, c -> wrap(c, p, cols[i] * width - 8f) }
            // A row and its note stay on one page.
            ensure(wrapped.maxOf { it.size } * lh + noteLines.size * note.textSize * LINE + 7f)
            var x = left
            wrapped.forEachIndexed { i, lines ->
                lines.forEachIndexed { n, l -> canvas?.drawText(l, x, y + (n + 1) * lh - p.textSize * 0.32f, p) }
                x += cols[i] * width
            }
            y += wrapped.maxOf { it.size } * lh
            noteLines.forEach { l ->
                y += note.textSize * LINE
                canvas?.drawText(l, left, y - note.textSize * 0.32f, note)
            }
            y += 4f
            canvas?.drawLine(left, y, left + width, y, line(if (bold) edge else 0xFFD5D8DC.toInt(), if (bold) 1f else 0.7f))
            y += 3f
            if (bold) columns = cells to cols
        }

        fun finish() {
            if (canvas == null) newPage()
            page?.let { doc.finishPage(it) }
        }

        private companion object {
            const val PAD = 12f
            const val BAR = 27f
            const val RADIUS = 7f
            const val LINE = 1.38f
        }
    }
}
