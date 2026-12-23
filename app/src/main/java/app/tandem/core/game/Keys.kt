package app.tandem.core.game

import kotlin.random.Random

/**
 * A pattern always travels with its color, so color is never the only clue.
 * Patterns are coarse and few: one shaded half, two waves, three dots, four
 * petals. No stripes or fine grids, which can bother people with
 * pattern-sensitive seizures.
 */
enum class KeyPattern(val word: String, val phrase: String) {
    HALF("half", "Lower half shaded"),
    WAVES("waves", "With waves"),
    DOTS("dots", "With dots"),
    PETALS("petals", "With petals"),
}

/**
 * Key colors. The standard set sits at about the same brightness, so a change
 * reads as a new hue and never as a jump in light. The color-blind set uses
 * Okabe-Ito hues, which stay apart for the common types of color blindness,
 * with a softer yellow that is about as bright as the blue.
 * Names stay the same in both sets. No saturated red.
 *
 * The shade is a deeper tone of the same hue, for the shape, pattern, letter or
 * picture drawn on the color. It is at least 3:1 on its color: enough for
 * graphics and large letters, but not for small text.
 */
enum class KeyColor(
    val word: String,
    val argb: Long,
    val shade: Long,
    val colorBlindArgb: Long,
    val colorBlindShade: Long,
    val pattern: KeyPattern,
) {
    TEAL("Teal", 0xFF5FB3A8, 0xFF20544E, 0xFF009E73, 0xFF00402F, KeyPattern.HALF),
    BLUE("Blue", 0xFF7F9FD6, 0xFF3B4E6E, 0xFF56B4E9, 0xFF3B5B6D, KeyPattern.WAVES),
    YELLOW("Yellow", 0xFFBDA552, 0xFF5C4D1A, 0xFFB9AE32, 0xFF58520E, KeyPattern.DOTS),
    PINK("Pink", 0xFFC990B4, 0xFF78305D, 0xFFCC79A7, 0xFF701F4C, KeyPattern.PETALS),
    ;

    fun argb(colorBlindPalette: Boolean): Long = if (colorBlindPalette) colorBlindArgb else argb

    fun shade(colorBlindPalette: Boolean): Long = if (colorBlindPalette) colorBlindShade else shade

    /** "Blue, waves pattern": the color word and its pattern, together. */
    val withPattern: String get() = "$word, ${pattern.word} pattern"
}

enum class KeyShape(val word: String) {
    CIRCLE("circle"),
    SQUARE("square"),
    TRIANGLE("triangle"),
    DIAMOND("diamond"),
}

/** Simple pictures, for when letters are hard (for example with aphasia). */
enum class KeyPicture(val word: String) {
    APPLE("Apple"),
    BOAT("Boat"),
    CROWN("Crown"),
    DUCK("Duck"),
}

/**
 * One pairing: a color (with its pattern), a shape, a letter and a picture.
 * Each slot has one exercise. Colors never move between slots, so the
 * exercise you picked for teal stays with teal; shuffling only moves the
 * shapes, letters and pictures around.
 */
data class Slot(
    val index: Int,
    val color: KeyColor,
    val shape: KeyShape,
    val letter: String,
    val picture: KeyPicture,
) {
    /** "Teal circle" */
    val coloredShape: String get() = "${color.word} ${shape.word}"

    /** "Teal A" */
    val coloredLetter: String get() = "${color.word} $letter"
}

object Slots {
    const val MIN_PAIRS = 2
    const val MAX_PAIRS = 4
    val LETTERS = listOf("A", "B", "C", "D")

    /**
     * The slots in play. With [shuffleSeed] set, shapes, letters and pictures
     * get new partners for the session ("Today, teal is C").
     */
    fun build(pairs: Int, shuffleSeed: Long? = null): List<Slot> {
        val n = pairs.coerceIn(MIN_PAIRS, MAX_PAIRS)
        val idx = (0 until n).toList()
        val r = shuffleSeed?.let { Random(it) }
        fun order(): List<Int> = if (r == null) idx else idx.shuffled(r)
        val shapes = order()
        val letters = order()
        val pictures = order()
        return idx.map { i ->
            Slot(
                index = i,
                color = KeyColor.entries[i],
                shape = KeyShape.entries[shapes[i]],
                letter = LETTERS[letters[i]],
                picture = KeyPicture.entries[pictures[i]],
            )
        }
    }
}

/** Where the person does the moves. */
enum class Position(val title: String, val detail: String) {
    ON_THE_MOVE("Roll or walk", "Moves where you are, standing or in a wheelchair"),
    SEATED("Seated, in place", "Every move done in your seat"),
}
