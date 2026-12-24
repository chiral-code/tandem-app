package app.tandem.data

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import app.tandem.core.log.CareReport
import app.tandem.core.progress.CheckUpResult
import app.tandem.core.progress.TwoThings
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The record's inks and letters. Black on white, so it copies and faxes well. */
internal class Pens(private val regular: Typeface, private val bold: Typeface) {

    fun letters(size: Float, bold: Boolean = false, color: Int = INK) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) this@Pens.bold else regular
    }

    fun line(color: Int, thick: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = thick
    }

    fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Lines no wider than [w]. A single word longer than that is broken, never run into the next column. */
    fun wrap(text: String, p: Paint, w: Float): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        for (word in text.split(" ")) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(next) <= w) {
                line = next
                continue
            }
            if (line.isNotEmpty()) lines += line
            line = word
            while (p.measureText(line) > w && line.length > 1) {
                val fits = p.breakText(line, true, w, null).coerceAtLeast(1)
                lines += line.take(fits)
                line = line.drop(fits)
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines.ifEmpty { listOf("") }
    }

    companion object {
        const val INK = 0xFF16181B.toInt()
        const val SOFT = 0xFF44474B.toInt()
        const val EDGE = 0xFF6B6F75.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val LINE = 1.38f
    }
}

/**
 * The two pictures about doing two things at once. Hollow is always one at a time and filled is
 * always both, so nothing depends on color. Each draws from [x], [y] in a width and gives back how
 * tall it was; with no canvas it only measures.
 */
internal class ReportBoxes(private val pens: Pens) {
    private val text = pens.letters(12f)
    private val strong = pens.letters(12f, bold = true)
    private val say = pens.letters(11.5f, bold = true)
    private val soft = pens.letters(11f, color = Pens.SOFT)
    private val ring = pens.line(Pens.INK, 1.6f)
    private val ink = pens.fill(Pens.INK)
    private val white = pens.fill(Pens.WHITE)

    private fun words(c: Canvas?, t: String, p: Paint, x: Float, y: Float, w: Float): Float {
        val lines = pens.wrap(t, p, w)
        lines.forEachIndexed { i, l -> c?.drawText(l, x, y + (i + 1) * p.textSize * Pens.LINE - p.textSize * 0.32f, p) }
        return lines.size * p.textSize * Pens.LINE
    }

    /** What happens when they do two things at once? The newest check-up, one kind of thing at a time. */
    fun now(report: CareReport, r: CheckUpResult, c: Canvas?, x: Float, y: Float, w: Float): Float {
        val date = LocalDate.parse(r.date)
        val facts = listOfNotNull("Latest: ${date.format(DAY)}" + (report.checkUpMoveShown?.let { ", ${it.replaceFirstChar(Char::lowercase)}" } ?: ""), report.arrived(date))
        var at = y + words(c, facts.joinToString(". ") + ".", soft, x, y, w) + 5f

        c?.drawText("Moves in a minute", x + LABEL, at + 12f, text)
        at += 18f
        val most = maxOf(r.movesAlone, r.movesTogether, 1)
        listOf(r.movesAlone to false, r.movesTogether to true).forEach { (n, both) ->
            c?.drawText(if (both) BOTH else ONE, x, at + 13f, text)
            val bar = RectF(x + LABEL, at + 1f, x + LABEL + maxOf(2f, (w - LABEL - 30f) * n / most), at + 16f)
            c?.drawRoundRect(bar, 2.5f, 2.5f, if (both) ink else white)
            c?.drawRoundRect(bar, 2.5f, 2.5f, ring)
            c?.drawText("$n", bar.right + 7f, at + 13f, strong)
            at += 21f
        }

        at += 5f
        c?.drawText("Numbers remembered", x + LABEL, at + 12f, text)
        at += 18f
        val step = (w - LABEL - 54f) / TwoThings.ASKED
        listOf(r.recallAlone to false, r.recallTogether to true).forEach { (share, both) ->
            val n = TwoThings.remembered(share)
            c?.drawText(if (both) BOTH else ONE, x, at + 13f, text)
            for (i in 0 until TwoThings.ASKED) {
                val cx = x + LABEL + 6f + i * step
                if (i < n) {
                    c?.drawCircle(cx, at + 9f, 5.2f, if (both) ink else white)
                    c?.drawCircle(cx, at + 9f, 5.2f, ring)
                } else c?.drawCircle(cx, at + 9f, 1.8f, pens.fill(Pens.EDGE))
            }
            c?.drawText("$n of ${TwoThings.ASKED}", x + w - strong.measureText("12 of 12"), at + 13f, strong)
            at += 20f
        }
        at += 3f
        return at + words(c, TwoThings.sentence(r, "They"), say, x, at, w) - y
    }

    /** Is it getting easier? Two lines over time, or a plain "too early to tell". */
    fun overTime(report: CareReport, c: Canvas?, x: Float, y: Float, w: Float): Float {
        val all = report.sameMove
        if (all.size < TwoThings.ENOUGH) return words(c, TwoThings.trend(all), say, x, y, w)
        val facts = listOfNotNull(
            report.checkUpMoveShown?.let { "$it each time." } ?: "The same move each time.",
            "Looks back before ${report.from.format(SHORT)}.".takeIf { LocalDate.parse(all.first().date).isBefore(report.from) },
        )
        var at = y + words(c, facts.joinToString(" "), soft, x, y, w) + 3f

        val second = x + 40f + text.measureText(ONE) + 20f
        listOf(x to false, second to true).forEach { (kx, both) ->
            c?.drawLine(kx, at + 9f, kx + 32f, at + 9f, stroke(both))
            dot(c, kx + 16f, at + 9f, both)
            c?.drawText(if (both) BOTH else ONE, kx + 37f, at + 13f, text)
        }
        at += 23f

        val panel = (w - 16f) / 2
        val dates = all.map { LocalDate.parse(it.date).format(SHORT) }
        lines(c, x, at, panel, "Moves in a minute", all.map { it.movesAlone }, all.map { it.movesTogether }, dates, least = 16f)
        lines(c, x + panel + 16f, at, panel, "Numbers remembered", all.map { TwoThings.remembered(it.recallAlone) }, all.map { TwoThings.remembered(it.recallTogether) }, dates, least = 6f)
        at += CHART + 3f
        return at + words(c, TwoThings.trend(all), say, x, at, w) - y
    }

    private fun stroke(both: Boolean) = pens.line(Pens.INK, if (both) 2.2f else 1.5f).apply { if (!both) pathEffect = DashPathEffect(floatArrayOf(4.5f, 3f), 0f) }

    private fun dot(c: Canvas?, x: Float, y: Float, both: Boolean) {
        c?.drawCircle(x, y, 4.2f, if (both) ink else white)
        c?.drawCircle(x, y, 4.2f, ring)
    }

    /** [least] keeps a small wobble looking small: the scale never covers less than this. */
    private fun lines(c: Canvas?, x: Float, y: Float, w: Float, title: String, alone: List<Int>, both: List<Int>, dates: List<String>, least: Float) {
        c ?: return
        c.drawText(title, x, y + 12f, text)
        val top = y + 34f
        val tall = CHART - 34f - 36f
        val low = (alone + both).min()
        val high = (alone + both).max()
        val span = maxOf((high - low).toFloat(), least)
        val mid = (high + low) / 2f
        fun px(i: Int) = x + 17f + i * (w - 34f) / (alone.size - 1)
        fun py(v: Int) = top + tall * (0.5f - (v - mid) / span)
        listOf(alone to false, both to true).forEach { (v, b) ->
            c.drawPath(Path().apply { v.forEachIndexed { i, n -> if (i == 0) moveTo(px(i), py(n)) else lineTo(px(i), py(n)) } }, stroke(b))
        }
        alone.indices.forEach { i ->
            dot(c, px(i), py(alone[i]), false)
            dot(c, px(i), py(both[i]), true)
            // The higher number goes above and the lower one below, whichever line it is on.
            val aloneUp = alone[i] >= both[i]
            listOf(Triple(alone[i], text, aloneUp), Triple(both[i], strong, !aloneUp)).forEach { (n, p, up) ->
                c.drawText("$n", px(i) - p.measureText("$n") / 2, py(n) + if (up) -7.5f else 16f, p)
            }
            c.drawText(dates[i], px(i) - soft.measureText(dates[i]) / 2, y + CHART - 4f, soft)
        }
    }

    private companion object {
        const val LABEL = 84f
        const val CHART = 122f
        const val ONE = "One at a time"
        const val BOTH = "Both at once"
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
        val SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    }
}