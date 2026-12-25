package app.tandem.core

/**
 * Counts and cuts text the way people see it: an emoji is one letter, however many pieces it is made of,
 * and an accent belongs to the letter it sits on.
 */
object Letters {

    fun count(text: String): Int = ends(text).size

    /** The first [max] letters, never half of one. Letters piled high with marks stop counting as short. */
    fun first(text: String, max: Int): String =
        if (text.length <= max) text else text.substring(0, ends(text).take(max).lastOrNull { it <= max * PIECES } ?: 0)

    /** Where each letter ends. */
    private fun ends(text: String): List<Int> {
        val out = mutableListOf<Int>()
        var i = 0
        var joined = false
        var flagHalves = 0
        while (i < text.length) {
            val c = text.codePointAt(i)
            val flagHalf = c in 0x1F1E6..0x1F1FF
            val partOfLast = joined || belongsToLast(c) || (flagHalf && flagHalves % 2 == 1)
            if (i > 0 && !partOfLast) out += i
            joined = c == JOINER
            flagHalves = if (flagHalf) flagHalves + 1 else 0
            i += Character.charCount(c)
        }
        if (text.isNotEmpty()) out += text.length
        return out
    }

    /** Accents, emoji styles, skin tones and the hidden letters inside some flags. */
    private fun belongsToLast(c: Int): Boolean = c == JOINER || c in 0x1F3FB..0x1F3FF || c in 0xE0020..0xE007F ||
        Character.getType(c).toByte() in setOf(Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK)

    private const val JOINER = 0x200D
    private const val PIECES = 12
}