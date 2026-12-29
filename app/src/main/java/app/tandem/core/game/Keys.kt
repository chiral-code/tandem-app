package app.tandem.core.game

import kotlin.random.Random

/**
 * A pattern always travels with its color, so color is never the only clue.
 * Patterns are coarse and few: one shaded half, two waves, three dots, four
 * petals, one ring, one plus sign. No stripes or fine grids, which can bother people with
 * pattern-sensitive seizures.
 */
enum class KeyPattern(val word: String, val phrase: String) {
    HALF("half", "Lower half shaded"),
    WAVES("waves", "With waves"),
    DOTS("dots", "With dots"),
    PETALS("petals", "With petals"),
    RING("ring", "With a ring"),
    PLUS("plus", "With a plus sign"),
}

/**
 * Key colors. The standard set sits at about the same brightness, so a change
 * reads as a new hue and never as a jump in light. The color-blind set uses
 * Okabe-Ito hues, which stay apart for the common types of color blindness,
 * with a softer yellow that is about as bright as the blue.
 * Six is as many as stay easy to tell apart, and name, in both sets.
 * Names stay the same in both sets. No saturated red.
 *
 * The order is the one new games start with. Teal comes last, because it sits closest to blue.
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
    PURPLE("Purple", 0xFFB38CE6, 0xFF4E3478, 0xFFA56CF0, 0xFF32105E, KeyPattern.PLUS),
    BLUE("Blue", 0xFF51AAE3, 0xFF1B4A68, 0xFF56B4E9, 0xFF3B5B6D, KeyPattern.WAVES),
    YELLOW("Yellow", 0xFFBDA552, 0xFF5C4D1A, 0xFFB9AE32, 0xFF58520E, KeyPattern.DOTS),
    PINK("Pink", 0xFFC990B4, 0xFF78305D, 0xFFCC79A7, 0xFF701F4C, KeyPattern.PETALS),
    ORANGE("Orange", 0xFFE58E62, 0xFF6F3A1C, 0xFFCF7040, 0xFF4B3220, KeyPattern.RING),
    TEAL("Teal", 0xFF4FB48E, 0xFF1C5140, 0xFF009E73, 0xFF00402F, KeyPattern.HALF),
    ;

    fun argb(colorBlindPalette: Boolean): Long = if (colorBlindPalette) colorBlindArgb else argb

    fun shade(colorBlindPalette: Boolean): Long = if (colorBlindPalette) colorBlindShade else shade

    /** "Blue, waves pattern": the color word and its pattern, together. */
    val withPattern: String get() = "$word, ${pattern.word} pattern"

    companion object {
        /** Someone's own order when it holds every color once, otherwise the usual one. */
        fun arranged(colors: List<KeyColor>?): List<KeyColor> =
            colors?.takeIf { it.size == entries.size && it.toSet().size == entries.size } ?: entries

        /** Gives [slot] this [color]. Whichever pair had it takes the other one, so no color is used twice. */
        fun swapped(colors: List<KeyColor>, slot: Int, color: KeyColor): List<KeyColor> {
            val now = arranged(colors)
            val at = slot % now.size
            return now.map { if (it == color) now[at] else if (it == now[at]) color else it }
        }
    }
}

enum class KeyShape(val word: String) {
    CIRCLE("circle"),
    SQUARE("square"),
    TRIANGLE("triangle"),
    DIAMOND("diamond"),
    STAR("star"),
    HEART("heart"),
}

/** Simple pictures, for when letters are hard (for example with aphasia). */
enum class KeyPicture(val word: String) {
    APPLE("Apple"),
    BOAT("Boat"),
    CROWN("Crown"),
    DUCK("Duck"),
    FISH("Fish"),
    HOUSE("House"),
    KEY("Key"),
    LEAF("Leaf"),
    MOON("Moon"),
    SUN("Sun"),
    TREE("Tree"),
    CUP("Cup"),
    BELL("Bell"),
    UMBRELLA("Umbrella"),
    CAR("Car"),
    BOOK("Book"),
    CLOCK("Clock"),
    BALLOON("Balloon"),
    GLASSES("Glasses"),
    ENVELOPE("Envelope"),
}

/**
 * One pairing: a color (with its pattern), a shape, a letter and a picture. Past six pairs the
 * colors come round again with other shapes, so a color and its shape together are still one of a kind.
 * Each slot has one exercise. Colors only move when someone picks them, so the
 * exercise you picked for purple stays with purple; shuffling only moves the
 * shapes, letters and pictures around.
 */
data class Slot(
    val index: Int,
    val color: KeyColor,
    val shape: KeyShape,
    val letter: String,
    val picture: KeyPicture,
) {
    /** "Purple circle" */
    val coloredShape: String get() = "${color.word} ${shape.word}"

    /** "Purple A" */
    val coloredLetter: String get() = "${color.word} $letter"
}

object Slots {
    const val MIN_PAIRS = 2
    const val MAX_PAIRS = 20

    /** The most for a game that tells its pairs apart by color, pattern or shape alone. */
    val MAX_ALONE = KeyColor.entries.size

    /** Leaves out letters that are easy to take for another letter or a number. */
    val LETTERS = "ABCDEFGHJKLMNPRSTUXY".map { it.toString() }

    /**
     * The slots in play. With [shuffleSeed] set, shapes, letters and pictures
     * get new partners for the session ("Today, purple is C"). [colors] is someone's own order.
     */
    fun build(pairs: Int, shuffleSeed: Long? = null, colors: List<KeyColor> = KeyColor.entries): List<Slot> {
        val palette = KeyColor.arranged(colors)
        val n = pairs.coerceIn(MIN_PAIRS, MAX_PAIRS)
        val idx = (0 until n).toList()
        val r = shuffleSeed?.let { Random(it) }
        fun order(of: List<Int> = idx): List<Int> = if (r == null) of else of.shuffled(r)
        val shapes = order(idx.take(KeyShape.entries.size))
        val letters = order()
        val pictures = order()
        val around = palette.size
        return idx.map { i ->
            Slot(
                index = i,
                color = palette[i % around],
                // One shape further along each time a color comes round again.
                shape = KeyShape.entries[shapes[(i % around + i / around) % shapes.size]],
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
