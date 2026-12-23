package app.tandem.core.heart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRateTest {

    private fun msg(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test
    fun bothSizesOfReadingAreRead() {
        assertEquals(72, HeartMessage.beats(msg(0x00, 72)))
        assertEquals(200, HeartMessage.beats(msg(0x00, 200)))
        assertEquals(110, HeartMessage.beats(msg(0x01, 110, 0)))
        assertEquals("extra parts of the message don't matter", 95, HeartMessage.beats(msg(0x16, 95, 0x40, 0x03)))
    }

    @Test
    fun brokenOrImpossibleReadingsAreLeftOut() {
        assertNull(HeartMessage.beats(msg()))
        assertNull(HeartMessage.beats(msg(0x00)))
        assertNull("half of a long reading", HeartMessage.beats(msg(0x01, 90)))
        assertNull(HeartMessage.beats(msg(0x00, 0)))
        assertNull(HeartMessage.beats(msg(0x01, 0xFF, 0xFF)))
        assertNull("off the skin", HeartMessage.beats(msg(0x04, 80)))
        assertEquals("on the skin", 80, HeartMessage.beats(msg(0x06, 80)))
    }

    @Test
    fun itSettlesAfterThirtySecondsInARow() {
        val g = HeartGate(110)
        assertEquals(HeartState.NO_READING, g.state(0))
        var t = 0L
        fun beat(b: Int?) { t += 1000; g.reading(b, t) }
        repeat(20) { beat(130) }
        assertEquals(HeartState.ABOVE, g.state(t))
        repeat(30) { beat(110) }
        assertEquals("29 seconds so far", HeartState.SETTLING, g.state(t))
        beat(109)
        assertEquals(HeartState.SETTLED, g.state(t))
        beat(111)
        assertEquals("one reading over starts it again", HeartState.ABOVE, g.state(t))
        beat(100)
        assertEquals(HeartState.SETTLING, g.state(t))
        assertEquals(130, g.peak)
        g.newRound()
        assertNull(g.peak)
    }

    @Test
    fun aDropOutNeverCountsAsBeingUnder() {
        val g = HeartGate(110)
        for (s in 0..20) g.reading(100, s * 1000L)
        assertEquals(HeartState.NO_READING, g.state(20_000 + HeartGate.STALE_MS + 1))
        g.reading(100, 60_000)
        assertEquals("the gap isn't filled in", HeartState.SETTLING, g.state(60_000))
        for (s in 61..90) g.reading(null.takeIf { s % 5 == 0 } ?: 100, s * 1000L)
        assertEquals("one lost reading is fine", HeartState.SETTLED, g.state(90_000))
    }

    @Test
    fun aNewRestSettlesOnItsOwn() {
        val g = HeartGate(110)
        for (s in 0..40) g.reading(90, s * 1000L)
        assertEquals(HeartState.SETTLED, g.state(40_000))
        g.newRest()
        g.reading(90, 41_000)
        assertEquals(HeartState.SETTLING, g.state(41_000))
    }

    @Test
    fun theLowerCeilingCounts() {
        assertEquals(105, HeartGate.ceiling(120, 105))
        assertEquals(100, HeartGate.ceiling(100, 105))
        assertEquals(120, HeartGate.ceiling(120, null))
        assertNull(HeartGate.ceiling(null, null))
    }

    @Test
    fun theButtonOpensEarlyOnlyWhenSettledAndNeverOnAGentleDay() {
        for (s in HeartState.entries) {
            assertTrue("the minimum rest always opens it", HeartGate.open(60, 60, s, longerOnPurpose = true))
            assertFalse("a longer rest is never cut short", HeartGate.open(59, 60, s, longerOnPurpose = true))
            assertEquals(s == HeartState.SETTLED, HeartGate.open(35, 60, s, longerOnPurpose = false))
        }
    }
}
