package app.tandem.core.moves

import app.tandem.core.game.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShownMoveTest {

    @Test
    fun seatedPeopleSeeTheSeatedVersion() {
        val m = ShownMove.of(RehabSet.march, Position.SEATED)
        assertEquals("Marching in place, seated", m.spoken)
        assertEquals(RehabSet.march.seatedArt, m.art)
        assertEquals(RehabSet.march.art, ShownMove.of(RehabSet.march, Position.ON_THE_MOVE).art)
    }

    @Test
    fun repsAreSaidOnlyWhenThereAreSeveral() {
        val m = ShownMove.of(RehabSet.march, Position.SEATED)
        assertEquals("Marching in place, seated, 10 reps", m.copy(reps = 10).spoken)
        assertEquals("Marching in place, seated", m.copy(reps = 1).spoken)
    }

    @Test
    fun aMoveThatIsAlwaysSeatedDoesNotSayItTwice() {
        assertFalse(ShownMove.of(RehabSet.armReaches, Position.SEATED).seated)
    }

    @Test
    fun aStandingDrawingIsNeverShownForASeatedMove() {
        val m = ShownMove.of(RehabSet.march.copy(seatedArt = null), Position.SEATED)
        assertNull(m.art)
        assertTrue(m.how.isNotBlank())
    }

    @Test
    fun trimClosesOnlyTheGapBetweenThePoses() {
        fun columns(s: String) = BooleanArray(s.length) { s[it] == '#' }
        // Empty edges go, a small gap inside a pose stays, and the wide middle gap closes.
        assertEquals(listOf(1..4, 11..13), ArtTrim.keep(columns(".##.#" + "......" + "###."), gapPx = 2))
        assertEquals(listOf(1..3), ArtTrim.keep(columns(".#.#."), gapPx = 2))
        assertEquals(emptyList<IntRange>(), ArtTrim.keep(columns("...."), gapPx = 2))
    }
}
