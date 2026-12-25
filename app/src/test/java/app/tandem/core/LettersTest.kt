package app.tandem.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LettersTest {

    private val smile = "\uD83D\uDE42"
    private val wave = "\uD83D\uDC4B\uD83C\uDFFD" // with a skin tone
    private val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
    private val heart = "\u2764\uFE0F"
    private val flags = "\uD83C\uDDE8\uD83C\uDDE6\uD83C\uDDEB\uD83C\uDDF7" // two flags side by side

    @Test
    fun anEmojiIsOneLetterHoweverItIsMade() {
        listOf(smile, wave, family, heart, "1\uFE0F\u20E3").forEach { assertEquals(1, Letters.count(it)) }
        assertEquals(2, Letters.count(flags))
        assertEquals(0, Letters.count(""))
        assertEquals(5, Letters.count("caf\u00E9s"))
        assertEquals("an accent typed on its own joins its letter", 5, Letters.count("cafe\u0301s"))
    }

    @Test
    fun nothingIsEverCutInHalf() {
        assertEquals("ab$family", Letters.first("ab${family}cd", 3))
        assertEquals("ab", Letters.first("ab${family}cd", 2))
        assertEquals(flags.take(4), Letters.first(flags, 1))
        assertEquals("a$wave", Letters.first("a$wave$wave", 2))
        assertEquals("short", Letters.first("short", 40))
        assertEquals("x".repeat(40), Letters.first("x".repeat(90), 40))
    }

    @Test
    fun aLetterPiledWithMarksCannotRunOnForever() {
        val piled = "a" + "\u0301".repeat(5_000)
        assertEquals("", Letters.first(piled, 40))
        assertEquals("bc", Letters.first("bc$piled", 40))
    }
}