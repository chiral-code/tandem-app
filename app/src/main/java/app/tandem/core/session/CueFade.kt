package app.tandem.core.session

import app.tandem.core.a11y.Contrast

/**
 * The crossfade from one cue to the next.
 *
 * On screen the old cue is drawn at alpha 1 − t and the new one is added on top
 * at alpha t, inside its own layer, before that layer is laid over the stage.
 * Where the two cues overlap this is a straight blend from old to new, so the
 * light never dips toward the dark stage and back up in the middle of a fade.
 * Where only one cue has paint, it blends to or from the stage. Every pixel
 * therefore changes in one direction only during a fade.
 *
 * Between cues there are two of these fades: the finished cue fades out to a few
 * words on the bare stage, and after the pause the next cue fades in. The pause is
 * longer than a fade, so the light goes down and comes back up well over a second apart.
 * With no rest between cues there is just one, straight from cue to cue.
 */
object CueFade {
    const val DEFAULT_MS = 800

    /** Never quicker than this, whatever pace or later settings ask for. */
    const val MIN_MS = 400

    /** One frame at 60 Hz, rounded down, so sampling is a little stricter than a real screen. */
    const val FRAME_MS = 16

    fun guard(requestedMs: Int): Int = requestedMs.coerceAtLeast(MIN_MS)

    /** The fade used for a pace: at most two fifths of the rest, never past the default, never under the guard. No rest gets the full, slow fade. */
    fun forPace(paceSec: Int): Int = if (paceSec <= 0) DEFAULT_MS else guard(minOf(DEFAULT_MS, paceSec * 1000 * 2 / 5))

    /** Fade progress (0 to 1) at each frame of a fade, first frame to last. */
    fun samples(durationMs: Int): List<Double> {
        val d = guard(durationMs)
        val steps = d / FRAME_MS
        return (0..steps).map { it * FRAME_MS / d.toDouble() } + 1.0
    }

    /** What one pixel shows at fade progress [t], for each way the two cues can cover it. */
    data class Frame(val overlap: Long, val oldOnly: Long, val newOnly: Long) {
        val all: List<Long> get() = listOf(overlap, oldOnly, newOnly)
    }

    fun frame(old: Long, new: Long, stage: Long, t: Double): Frame = Frame(
        overlap = Contrast.mix(old, new, t),
        oldOnly = Contrast.mix(old, stage, t),
        newOnly = Contrast.mix(stage, new, t),
    )
}

/**
 * WCAG 2.x general flash and red flash checks over a run of frames.
 * A flash is a pair of opposing changes in relative luminance of 10% or more,
 * where the darker state is under 0.80. A saturated red is R / (R + G + B) of 0.8 or more.
 */
object FlashCheck {
    const val LUMINANCE_STEP = 0.10
    const val DARKER_BELOW = 0.80
    const val SATURATED_RED = 0.8

    /** The biggest change in relative luminance from one frame to the next. */
    fun maxStep(colors: List<Long>): Double =
        colors.zipWithNext().maxOfOrNull { (a, b) -> kotlin.math.abs(Contrast.luminance(a) - Contrast.luminance(b)) } ?: 0.0

    /**
     * Flashes in a run of frames: the luminance path is cut into rising and falling
     * stretches; stretches of 10% or more (with the darker end under 0.80) count as
     * transitions, and each opposing pair of transitions is one flash.
     */
    fun flashes(colors: List<Long>): Int {
        val lum = colors.map(Contrast::luminance)
        val transitions = mutableListOf<Int>() // +1 rising, −1 falling
        var start = 0
        var dir = 0
        fun close(end: Int) {
            if (dir == 0) return
            val a = lum[start]
            val b = lum[end]
            if (kotlin.math.abs(a - b) >= LUMINANCE_STEP && minOf(a, b) < DARKER_BELOW) transitions += dir
        }
        for (i in 1 until lum.size) {
            val d = lum[i] - lum[i - 1]
            val step = when {
                d > 1e-9 -> 1
                d < -1e-9 -> -1
                else -> 0
            }
            if (step == 0) continue
            if (dir != 0 && step != dir) {
                close(i - 1)
                start = i - 1
            }
            dir = step
        }
        close(lum.lastIndex)
        return transitions.zipWithNext().count { (a, b) -> a != b }
    }

    /** True for a saturated red, in either gamma-encoded or linear channel values. */
    fun isSaturatedRed(argb: Long): Boolean {
        fun ch(shift: Int) = ((argb shr shift) and 0xFF) / 255.0
        fun lin(c: Double) = if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        val (r, g, b) = Triple(ch(16), ch(8), ch(0))
        fun share(r: Double, g: Double, b: Double) = if (r + g + b == 0.0) 0.0 else r / (r + g + b)
        return share(r, g, b) >= SATURATED_RED || share(lin(r), lin(g), lin(b)) >= SATURATED_RED
    }
}
