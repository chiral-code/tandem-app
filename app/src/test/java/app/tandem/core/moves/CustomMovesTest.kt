package app.tandem.core.moves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomMovesTest {

    private val wave = CustomMove(7, "  Big   wave ", " Wave one arm overhead, slowly. ", seated = false, effort = Effort.LOWER)

    @Test
    fun namesAndLinesAreTidiedAndBlankOnesRefused() {
        val c = CustomMoves.clean(wave)!!
        assertEquals("Big wave", c.name)
        assertEquals("Wave one arm overhead, slowly.", c.line)
        assertNull(CustomMoves.clean(wave.copy(name = "  ")))
        assertNull(CustomMoves.clean(wave.copy(line = "")))
        assertEquals(CustomMoves.NAME_MAX, CustomMoves.clean(wave.copy(name = "a".repeat(99)))!!.name.length)
    }

    @Test
    fun everyCustomMoveHasASeatedOption() {
        val standing = CustomMoves.toMove(CustomMoves.clean(wave)!!)
        assertEquals(CustomMoves.defaultSeatedLine(false), standing.seatedOption)
        val seated = CustomMoves.toMove(wave.copy(seated = true, seatedLine = ""))
        assertTrue(seated.seatedOption.startsWith("Already seated"))
        val own = CustomMoves.toMove(wave.copy(seatedLine = "Wave from your chair."))
        assertEquals("Wave from your chair.", own.seatedOption)
        assertEquals("custom_7", own.id)
        assertTrue(CustomMoves.isCustom(own.id))
    }

    @Test
    fun customMovesShowAtEveryLevelAndFitEveryAnswer() {
        val m = CustomMoves.toMove(wave)
        MoveLevel.entries.forEach { level ->
            val strict = LevelDefaults.forLevel(level).copy(library = LibraryScope.REHAB_ONLY)
            assertTrue(MoveFilter.allows(m, level, strict))
        }
        MoveAbility.entries.forEach { a -> assertTrue(MoveFit.fits(m, setOf(a))) }
        assertTrue(MoveFit.fits(m, setOf(MoveAbility.WHEELCHAIR, MoveAbility.LIMITED_ARMS, MoveAbility.ONE_SIDE)))
    }
}
