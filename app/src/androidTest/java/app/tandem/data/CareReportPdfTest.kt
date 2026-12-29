package app.tandem.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandem.core.checkin.Afterward
import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Feeling
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import app.tandem.core.log.ActivityRecord
import app.tandem.core.log.CareReport
import app.tandem.core.log.LogData
import app.tandem.core.log.ReportPart
import app.tandem.core.log.RoundLine
import app.tandem.core.log.SessionRecord
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.session.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CareReportPdfTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.parse("2026-12-23")

    private val log = LogData(
        checkIns = (0L..29L).map { CheckIn(today.minusDays(it).toString(), Energy.entries[(it % 3).toInt()], Fog.entries[(it % 3).toInt()], if (it % 4 == 0L) Feeling.entries else listOf(Feeling.CALM), it) },
        sessions = (0L..20L).map {
            SessionRecord(
                today.minusDays(it).toString(), 3, 5, 24, game = Game.entries[(it % 13).toInt()].name, stoppedEarly = it == 2L || it == 7L, feltWorse = it == 7L, rating = Rating.ABOUT_RIGHT,
                savedAtMillis = it, moves = listOf("Marching in place (10 reps)", "Side steps", "Heel raises, seated"), minutes = 12, minutesPicked = 10,
                beatSec = if (it % 2 == 0L) 3 else null, heartCeiling = 110, gatesSkipped = if (it == 4L) 2 else 0,
                rounds = listOf(RoundLine(8, 0, recall = 0.75, recallLength = 4, peakHeart = 118)),
            )
        },
        checkUps = listOf(
            CheckUpResult("2026-09-24", "march", 38, 27, 10 / 12.0, 7 / 12.0, 1), CheckUpResult("2026-10-22", "march", 39, 30, 10 / 12.0, 8 / 12.0, 2),
            CheckUpResult("2026-11-20", "march", 41, 34, 10 / 12.0, 8 / 12.0, 3), CheckUpResult("2026-12-21", "march", 42, 37, 10 / 12.0, 9 / 12.0, 4),
        ),
        afterwards = mapOf("2026-12-16" to Afterward.WORSE),
        activities = listOf(
            ActivityRecord(1, "2026-12-14", "Gardening", 75, Rating.TOO_MUCH, 1), ActivityRecord(2, "2026-12-19", "Roll or walk", 20, Rating.EASY, 2),
            ActivityRecord(3, "2026-12-22", "Planting bulbs and sweeping the front path after the rain", null, null, 3),
        ),
    )

    private fun pages(report: CareReport, name: String): List<Bitmap> {
        val file = File(context.filesDir, name)
        CareReportPdf.write(context, report, today, file)
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
            return (0 until r.pageCount).map { i ->
                r.openPage(i).use { p ->
                    Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.WHITE); p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT) }
                }
            }
        }
    }

    @Test
    fun aLongReportRunsOverPagesWithTheLogoFirstAndNothingInTheMargins() {
        val pages = pages(CareReport.build(log, today.minusDays(60), today, mapOf("march" to "Marching in place")).copy(plannedPerWeek = 3, profileCode = "K.L."), "report.pdf")
        assertTrue("${pages.size} pages", pages.size in 3..9)
        pages.forEach { assertTrue("on its side", it.width > it.height) }
        // The logo's charcoal tile is at the top left of the first page.
        assertEquals(0xFF24282C.toInt(), pages[0].getPixel(2 * 60, 2 * 47))
        pages.forEachIndexed { n, b ->
            for (py in 0 until b.height step 3) for (px in listOf(8, 50, 68, b.width - 68, b.width - 50, b.width - 8)) assertEquals("page ${n + 1} at $px,$py", Color.WHITE, b.getPixel(px, py))
        }
        keep(pages, "report")
    }

    private fun keep(pages: List<Bitmap>, name: String) =
        pages.forEachIndexed { i, b -> File(context.filesDir, "${name}_$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }

    @Test
    fun longWordsAndManyMovesStayInsideTheirColumns() {
        val long = log.copy(
            checkIns = log.checkIns.map { it.copy(feelings = Feeling.entries) },
            sessions = log.sessions.take(6).map { it.copy(stoppedEarly = true, feltWorse = true, gatesSkipped = 3, moves = listOf("Averyveryverylongmovenamewithnospacesinitatallforsomereason (10 reps)", "Marching in place with both arms reaching up and out to each side", "Squat (15 reps)", "Heel raises")) },
            checkUps = log.checkUps.takeLast(1),
        )
        val pages = pages(CareReport.build(long, today.minusDays(400), today), "long.pdf")
        pages.forEachIndexed { n, b ->
            for (py in 0 until b.height step 3) for (px in listOf(50, 68, b.width - 68, b.width - 50)) assertEquals("page ${n + 1} at $px,$py", Color.WHITE, b.getPixel(px, py))
        }
        keep(pages, "long")
    }

    @Test
    fun leavingPartsOutMakesAShorterRecord() {
        val all = pages(CareReport.build(log, today.minusDays(60), today), "all.pdf").size
        val few = pages(CareReport.build(log, today.minusDays(60), today).copy(parts = setOf(ReportPart.CHECK_UPS)), "few.pdf").size
        assertEquals(1, few)
        assertTrue(all > few)
        assertEquals("an empty log still makes a page", 1, pages(CareReport.build(LogData(), today, today), "none.pdf").size)
    }
}
