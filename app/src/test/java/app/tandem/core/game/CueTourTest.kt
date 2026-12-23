package app.tandem.core.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CueTourTest {

    private val steps = CueTour.steps()

    @Test
    fun tourCoversEveryColorShapePatternPictureAndGame() {
        val faces = steps.flatMap { it.display.faces }
        KeyColor.entries.forEach { c -> assertTrue(c.word, faces.any { it is Face.Swatch && it.color == c }) }
        KeyShape.entries.forEach { s -> assertTrue(s.word, faces.any { it is Face.Glyph && it.shape == s }) }
        KeyPattern.entries.forEach { p -> assertTrue(p.word, faces.any { it is Face.PatternOnly && it.pattern == p }) }
        KeyPicture.entries.forEach { p -> assertTrue(p.word, faces.any { it is Face.Picture && it.picture == p }) }
        Slots.LETTERS.forEach { l -> assertTrue(l, faces.any { it is Face.Glyph && it.label == l }) }
        Game.entries.forEach { g -> assertEquals(g.title, 2, steps.count { it.caption.startsWith("${g.title}:") }) }
    }

    @Test
    fun tourIsTheSameEveryTime() {
        assertEquals(steps.map { it.caption }, CueTour.steps().map { it.caption })
        steps.forEach { assertTrue(it.caption, it.display.description.isNotBlank()) }
    }
}
