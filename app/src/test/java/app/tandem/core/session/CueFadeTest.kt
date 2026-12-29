package app.tandem.core.session

import app.tandem.core.a11y.Contrast
import app.tandem.core.game.KeyColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Samples every cue crossfade frame by frame (16 ms) and checks it against the
 * WCAG general flash and red flash thresholds, in both palettes.
 */
class CueFadeTest {

    private val stage = 0xFF232B38

    /** Under the circle sits the stage, or the plain card when that setting is on. */
    private val backgrounds = listOf(stage, PLAIN)

    /** Every color a cue face can put on screen in one palette. */
    private fun faceColors(colorBlind: Boolean): List<Long> {
        val fills = KeyColor.entries.map { it.argb(colorBlind) } + PLAIN
        // Shapes, patterns, letters and pictures are drawn in each color's own shade.
        val shades = KeyColor.entries.map { it.shade(colorBlind) }
        return (fills + shades + CUE_INK + EDGE + Contrast.mix(PLAIN, CUE_INK, 0.7)).distinct()
    }

    private val durations: List<Int> =
        ((Pace.MIN_SEC..Pace.MAX_SEC).map { CueFade.forPace(it) } + CueFade.MIN_MS + CueFade.DEFAULT_MS).distinct()

    private fun checkPalette(colorBlind: Boolean) {
        val colors = faceColors(colorBlind)
        var checked = 0
        for (bg in backgrounds) for (old in colors + bg) for (new in colors + bg) {
            if (old == new) continue
            for (d in durations) {
                val frames = CueFade.samples(d).map { CueFade.frame(old, new, bg, it) }
                listOf(frames.map { it.overlap }, frames.map { it.oldOnly }, frames.map { it.newOnly }).forEach { run ->
                    val label = "%x to %x on %x over %d ms".format(old, new, bg, d)
                    val step = FlashCheck.maxStep(run)
                    assertTrue("$label: one frame changes luminance by %.3f".format(step), step < FlashCheck.LUMINANCE_STEP)
                    assertEquals("$label: flashes", 0, FlashCheck.flashes(run))
                    run.forEach { c -> assertFalse("$label: saturated red %x".format(c), FlashCheck.isSaturatedRed(c)) }
                    checked++
                }
            }
        }
        assertTrue(checked > 1000)
    }

    @Test fun standardPaletteNeverFlashes() = checkPalette(colorBlind = false)

    @Test fun colorBlindPaletteNeverFlashes() = checkPalette(colorBlind = true)

    @Test
    fun noKeyColorIsASaturatedRed() {
        KeyColor.entries.forEach { k ->
            assertFalse(k.word, FlashCheck.isSaturatedRed(k.argb))
            assertFalse(k.word, FlashCheck.isSaturatedRed(k.colorBlindArgb))
        }
        assertTrue(FlashCheck.isSaturatedRed(0xFFE01010))
    }

    @Test
    fun fadeIsNeverQuickerThanTheGuard() {
        assertEquals(400, CueFade.MIN_MS)
        assertEquals(CueFade.MIN_MS, CueFade.guard(0))
        assertEquals(CueFade.MIN_MS, CueFade.guard(120))
        assertEquals(CueFade.DEFAULT_MS, CueFade.guard(CueFade.DEFAULT_MS))
        // Every pace, and paces outside today's range, still fade for at least the guard.
        (-5..20).forEach { p -> assertTrue("pace $p", CueFade.forPace(p) >= CueFade.MIN_MS) }
        ((Pace.MIN_SEC..Pace.MAX_SEC) - 1).forEach { p -> assertEquals(CueFade.DEFAULT_MS, CueFade.forPace(p)) }
        // Asking for no fade at all still samples a full guarded fade.
        assertTrue(CueFade.samples(0).size >= CueFade.MIN_MS / CueFade.FRAME_MS)
        assertEquals(1.0, CueFade.samples(CueFade.DEFAULT_MS).last(), 0.0)
    }

    @Test
    fun aCutWithNoFadeWouldFailTheStepCheck() {
        // Why the guard matters: the brightest color-blind color appearing in one frame is a big jump.
        val yellow = KeyColor.YELLOW.colorBlindArgb
        assertTrue(FlashCheck.maxStep(listOf(stage, yellow)) >= FlashCheck.LUMINANCE_STEP)
    }

    @Test
    fun theCheckerCatchesADipInTheMiddleOfAFade() {
        // Old cue at 1 − t, new cue at t, both laid straight over the stage: the overlap
        // dips toward the stage and back up. The screen avoids this by adding the new
        // cue in its own layer; this shows the check would catch it.
        val old = KeyColor.PURPLE.argb
        val new = KeyColor.BLUE.argb
        val run = CueFade.samples(CueFade.DEFAULT_MS).map { t ->
            val under = Contrast.mix(stage, old, 1 - t)
            Contrast.mix(under, new, t)
        }
        assertTrue(FlashCheck.flashes(run) >= 1)
    }

    /** The most flashes in any one second of a run sampled every [CueFade.FRAME_MS]. */
    private fun worstSecond(run: List<Long>): Int = run.windowed(1000 / CueFade.FRAME_MS + 1, step = 4, partialWindows = true).maxOf(FlashCheck::flashes)

    @Test
    fun fadingOutBetweenCuesStaysFarUnderTheFlashLimit() {
        // WCAG allows up to three flashes in any one second.
        fun hold(color: Long, ms: Int) = List(ms / CueFade.FRAME_MS) { color }
        for (cb in listOf(false, true)) for (pace in 1..Pace.MAX_SEC) {
            val fade = CueFade.samples(CueFade.forPace(pace))
            fun out(c: Long) = fade.map { Contrast.mix(c, stage, it) }
            fun into(c: Long) = fade.map { Contrast.mix(stage, c, it) }
            val words = hold(stage, Pace.pauseMs(pace) - CueFade.forPace(pace))
            assertTrue("the words are fully in view for a second at pace $pace", words.size * CueFade.FRAME_MS >= 1000)
            for (a in faceColors(cb)) for (b in faceColors(cb)) {
                // One tap, then the pause: down and back up never share a second.
                assertEquals("%x to %x at pace $pace".format(a, b), 0, worstSecond(out(a) + words + into(b)))
                // Tapping the moment each cue is in, over and over: one at most.
                val quick = out(a) + words + into(b) + out(b) + words + into(a) + out(a)
                assertTrue("%x and %x tapped quickly at pace $pace".format(a, b), worstSecond(quick) <= 1)
            }
        }
    }

    @Test
    fun withNoRestBetweenCuesOneSlowFadeStaysUnderTheLimitToo() {
        val fade = CueFade.samples(CueFade.forPace(0))
        for (cb in listOf(false, true)) for (bg in backgrounds) {
            // The background too: where only one of the two cues has paint, a pixel goes to or from it.
            val colors = faceColors(cb) + bg
            for (a in colors) for (b in colors) {
                fun change(from: Long, to: Long) = fade.map { Contrast.mix(from, to, it) }
                assertEquals("%x to %x".format(a, b), 0, worstSecond(change(a, b)))
                // Tapping as soon as taps count again, over and over: one at most.
                val quick = change(a, b) + change(b, a) + change(a, b) + change(b, a)
                assertTrue("%x and %x tapped quickly".format(a, b), worstSecond(quick) <= 1)
            }
        }
        // The end of a round keeps its words, for a full second.
        assertTrue(Pace.pauseMs(0) - CueFade.forPace(0) >= 1000)
    }

    @Test
    fun flashCounterCountsOpposingPairs() {
        val dark = 0xFF101010
        val light = 0xFFB0B0B0
        assertEquals(0, FlashCheck.flashes(listOf(dark, light)))
        assertEquals(1, FlashCheck.flashes(listOf(dark, light, dark)))
        assertEquals(3, FlashCheck.flashes(listOf(dark, light, dark, light, dark)))
        // Small wobbles under 10% are not flashes.
        assertEquals(0, FlashCheck.flashes(listOf(0xFF808080, 0xFF848484, 0xFF808080, 0xFF848484)))
    }

    private companion object {
        const val PLAIN = 0xFF2C3544
        const val CUE_INK = 0xFFF2F4F7
        const val EDGE = 0xFFB0AAA0
    }
}
