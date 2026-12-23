package app.tandem.core.a11y

import kotlin.math.pow

/** WCAG 2.x contrast math, used by tests to keep every text pair at AA or better. */
object Contrast {
    const val AA_TEXT = 4.5
    const val AA_LARGE = 3.0

    fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    fun ratio(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Mix two opaque colors; t = 0 gives a, t = 1 gives b. */
    fun mix(a: Long, b: Long, t: Double): Long {
        fun ch(c: Long, shift: Int) = ((c shr shift) and 0xFF).toDouble()
        fun m(shift: Int) = Math.round(ch(a, shift) + (ch(b, shift) - ch(a, shift)) * t) and 0xFF
        return (0xFFL shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
    }

    /**
     * Darken a pastel accent toward ink until it reads as text on every given background.
     * Pastels make lovely fills but fail AA as text on light surfaces.
     */
    fun deepenForText(accent: Long, ink: Long, backgrounds: List<Long>, target: Double = AA_TEXT): Long {
        var t = 0.0
        var c = accent
        while (t < 1.0 && backgrounds.any { ratio(c, it) < target }) {
            t += 0.02
            c = mix(accent, ink, t.coerceAtMost(1.0))
        }
        return c
    }
}
