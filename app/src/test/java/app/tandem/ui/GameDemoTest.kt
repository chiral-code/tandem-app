package app.tandem.ui

import app.tandem.core.game.DemoMove
import app.tandem.core.game.DemoScreen
import app.tandem.core.game.Game
import app.tandem.core.game.GameDemo
import app.tandem.core.game.Position
import app.tandem.core.session.CueFade
import app.tandem.core.session.FlashCheck
import app.tandem.ui.components.discColor
import app.tandem.ui.theme.Palette
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameDemoTest {

    private val demos = Game.entries.flatMap { g -> Position.entries.map { GameDemo.of(g, it) } }

    @Test
    fun `every game has a short example in three steps`() = demos.forEach { d ->
        assertEquals(d.game.title, 3, d.steps.size)
        assertTrue("${d.game.title}: ${d.totalMs} ms", d.totalMs in 4_000..6_000)
        assertTrue("${d.game.title} shows a move", d.beats.any { it.move != DemoMove.STILL })
    }

    @Test
    fun `every caption fits on one line and every step has words for a screen reader`() = demos.forEach { d ->
        d.steps.forEach { s ->
            assertTrue("${s.caption} is ${s.caption.length} letters", s.caption.length <= 35)
            assertTrue(s.caption.endsWith("."))
            assertTrue(s.spoken.length >= 20 && s.spoken.endsWith("."))
            assertTrue(d.spoken.contains(s.spoken))
        }
        assertEquals("captions differ, so each is a real step", 3, d.steps.map { it.caption }.toSet().size)
    }

    @Test
    fun `every fade has time to finish and is never quicker than a cue fade`() {
        assertTrue(GameDemo.FADE_MS >= CueFade.MIN_MS)
        demos.forEach { d -> d.beats.forEach { assertTrue(d.game.title, it.ms >= GameDemo.FADE_MS * 2) } }
    }

    @Test
    fun `the cue on the little phone never flashes`() = demos.forEach { d ->
        listOf(false, true).forEach { colorBlind ->
            fun color(b: Int): Long {
                val c = when (val s = d.beats[b].screen) {
                    is DemoScreen.Cue -> s.face.discColor(colorBlind)
                    is DemoScreen.Several -> s.faces.first().discColor(colorBlind)
                    else -> Palette.StageCard
                }
                return c.toArgb().toLong() and 0xFFFFFFFFL
            }
            val stage = Palette.CueStage.toArgb().toLong() and 0xFFFFFFFFL
            // Two times round, a frame at a time, as the picture draws it: the new screen over the old.
            val frames = (0 until d.totalMs * 2 step CueFade.FRAME_MS).map { ms ->
                val b = d.beatAt(ms)
                val t = (d.intoBeat(ms) / GameDemo.FADE_MS.toDouble()).coerceAtMost(1.0)
                CueFade.frame(color(d.before(b)), color(b), stage, t * t * (3 - 2 * t)).overlap
            }
            assertTrue("${d.game.title} steps too fast", FlashCheck.maxStep(frames) < 0.03)
            // At most one slow change up and one down each time round, seconds apart.
            assertTrue("${d.game.title}: ${FlashCheck.flashes(frames)}", FlashCheck.flashes(frames) <= 3)
            frames.windowed(1_000 / CueFade.FRAME_MS, 10).forEach { assertEquals(d.game.title, 0, FlashCheck.flashes(it)) }
        }
    }

    @Test
    fun `the examples show each game's own rule`() {
        val hold = GameDemo.of(Game.GO_HOLD)
        assertEquals(listOf(DemoMove.MARCH, DemoMove.STILL, DemoMove.STILL), hold.beats.map { it.move })

        // One Back: the exercise belongs to the cue before, not the one on the phone.
        val back = GameDemo.of(Game.ONE_BACK).beats
        assertEquals((back.first().screen as DemoScreen.Cue).face, back.last().thought!!.faces.single())
        assertFalse((back.last().screen as DemoScreen.Cue).face == back.last().thought!!.faces.single())

        // Rule Switch: the same cue, another rule, another exercise.
        val rule = GameDemo.of(Game.RULE_SWITCH).beats
        assertEquals((rule.first().screen as DemoScreen.Cue).face, (rule.last().screen as DemoScreen.Cue).face)
        assertFalse(rule.first().move == rule.last().move)

        // Count and Recall: one move the whole time, and it never starts over as the numbers go by.
        val count = GameDemo.of(Game.COUNT_RECALL)
        assertEquals(List(3) { DemoMove.MARCH }, count.beats.take(3).map { it.move })
        assertEquals(count.beats[0].ms + count.beats[1].ms, count.movedBefore(2))
        assertEquals(count.beats[2].thought!!.faces, count.beats[3].thought!!.faces)
    }

    @Test
    fun `seated examples stay in the seat`() = Game.entries.forEach { g ->
        val d = GameDemo.of(g, Position.SEATED)
        assertFalse(d.hasSpot)
        assertTrue(d.beats.none { it.move == DemoMove.TRAVEL || it.atSpot })
    }

    @Test
    fun `the loop finds its place at every moment`() = demos.forEach { d ->
        assertEquals(0, d.beatAt(0))
        assertEquals(d.beats.lastIndex, d.beatAt(d.totalMs - 1))
        assertEquals(0, d.beatAt(d.totalMs))
        d.steps.indices.forEach { i ->
            val ms = d.stillMs(i)
            assertEquals("a still belongs to its step", i, d.stepOf(d.beatAt(ms)))
            assertTrue("a still is never in the middle of a fade", d.intoBeat(ms) >= GameDemo.FADE_MS)
        }
    }
}
