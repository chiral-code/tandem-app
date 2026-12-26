package app.tandem.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import app.tandem.core.game.DemoMove
import app.tandem.core.game.GameDemo
import kotlin.math.PI
import kotlin.math.cos

/**
 * The simple person in a game's example: a round head, a body and limbs, about 100 units tall, with the
 * floor at y = 0 and up as minus. A pose is where every joint is, so any pose can ease into any other.
 */
internal class Pose(private val at: FloatArray) {

    fun mixed(to: Pose, t: Float) = Pose(FloatArray(at.size) { at[it] + (to.at[it] - at[it]) * t })

    /** The same pose facing the other way. */
    fun turned() = Pose(FloatArray(at.size) { if (it % 2 == 0) -at[it] else at[it] })

    /** The left and right limbs trade places as well, for the other half of a move seen from the front. */
    fun mirrored(): Pose {
        val t = turned()
        return Pose(t.at.copyOf().also { o ->
            for (i in 0 until 6) { o[LEFT_ARM * 2 + i] = t.at[RIGHT_ARM * 2 + i]; o[RIGHT_ARM * 2 + i] = t.at[LEFT_ARM * 2 + i] }
            for (i in 0 until 6) { o[LEFT_LEG * 2 + i] = t.at[RIGHT_LEG * 2 + i]; o[RIGHT_LEG * 2 + i] = t.at[LEFT_LEG * 2 + i] }
        })
    }

    /** This pose with some joints moved: each entry is a joint, then its x and y. */
    fun with(vararg moved: Pair<Int, Offset>) = Pose(at.copyOf().also { o -> moved.forEach { (j, p) -> o[j * 2] = p.x; o[j * 2 + 1] = p.y } })

    private fun joint(i: Int, origin: Offset, unit: Float) = Offset(origin.x + at[i * 2] * unit, origin.y + at[i * 2 + 1] * unit)

    /** [origin] is the spot on the floor under the person. [far] is the limb on the other side, a little softer. */
    fun DrawScope.drawPerson(origin: Offset, unit: Float, ink: Color, back: Color) {
        val far = lerp(ink, back, 0.35f)
        fun limb(first: Int, color: Color, width: Float) {
            val (a, b, c) = Triple(joint(first, origin, unit), joint(first + 1, origin, unit), joint(first + 2, origin, unit))
            drawLine(color, a, b, width * unit, StrokeCap.Round)
            drawLine(color, b, c, width * unit, StrokeCap.Round)
        }
        limb(RIGHT_ARM, far, 7f)
        limb(RIGHT_LEG, far, 9f)
        limb(LEFT_LEG, ink, 9f)
        drawLine(ink, joint(NECK, origin, unit) + Offset(0f, 8f * unit), joint(HIP, origin, unit) - Offset(0f, 4f * unit), 21f * unit, StrokeCap.Round)
        drawCircle(ink, 11f * unit, joint(HEAD, origin, unit))
        // A thin gap in the background color keeps the near arm apart from the body.
        val (s, e, h) = Triple(joint(LEFT_ARM, origin, unit), joint(LEFT_ARM + 1, origin, unit), joint(LEFT_ARM + 2, origin, unit))
        drawLine(back, s, e, 10f * unit, StrokeCap.Round)
        drawLine(back, e, h, 10f * unit, StrokeCap.Round)
        limb(LEFT_ARM, ink, 7f)
    }

    companion object {
        const val HEAD = 0
        const val NECK = 1
        const val HIP = 2
        const val LEFT_ARM = 3
        const val RIGHT_ARM = 6
        const val LEFT_LEG = 9
        const val RIGHT_LEG = 12

        private fun at(x: Int, y: Int) = Offset(x.toFloat(), y.toFloat())
        private fun pose(vararg n: Int) = Pose(FloatArray(n.size) { n[it].toFloat() })

        // Head, neck, hip; then shoulder, elbow, hand for each arm; then hip, knee, foot for each leg.
        private val STAND = pose(0, -88, 0, -72, 0, -42, -11, -68, -16, -55, -17, -41, 11, -68, 16, -55, 17, -41, -6, -41, -6, -21, -6, -4, 6, -41, 6, -21, 6, -4)
        private val SIDE = pose(0, -88, 0, -72, 0, -42, -1, -67, 2, -54, -1, -41, 1, -67, 4, -54, 1, -41, -2, -41, -3, -21, -2, -4, 2, -41, 2, -21, 3, -4)
        private val SIT = pose(0, -83, 2, -67, 4, -39, 1, -62, 4, -49, -8, -43, 3, -62, 6, -49, -5, -43, 2, -36, -20, -37, -20, -4, 5, -36, -16, -36, -15, -4)

        private val MARCH_A = SIDE.with(LEFT_LEG + 1 to at(-20, -44), LEFT_LEG + 2 to at(-17, -23), RIGHT_ARM + 1 to at(-9, -57), RIGHT_ARM + 2 to at(-20, -64), LEFT_ARM + 1 to at(9, -57), LEFT_ARM + 2 to at(16, -46))
        private val MARCH_B = SIDE.with(RIGHT_LEG + 1 to at(-19, -44), RIGHT_LEG + 2 to at(-16, -23), LEFT_ARM + 1 to at(-11, -57), LEFT_ARM + 2 to at(-22, -64), RIGHT_ARM + 1 to at(11, -57), RIGHT_ARM + 2 to at(18, -46))
        private val STEP_A = pose(-6, -87, -6, -71, -6, -41, -17, -67, -26, -57, -34, -48, 5, -67, 13, -57, 21, -48, -12, -40, -21, -22, -28, -4, 0, -40, 4, -22, 7, -4)
        private val REACH_A = STAND.with(LEFT_ARM + 1 to at(-19, -84), LEFT_ARM + 2 to at(-19, -104))

        private val SIT_MARCH_A = SIT.with(LEFT_LEG + 1 to at(-20, -55), LEFT_LEG + 2 to at(-25, -23), LEFT_ARM + 1 to at(12, -51), LEFT_ARM + 2 to at(5, -39))
        private val SIT_MARCH_B = SIT.with(RIGHT_LEG + 1 to at(-18, -55), RIGHT_LEG + 2 to at(-23, -23), LEFT_ARM + 1 to at(12, -51), LEFT_ARM + 2 to at(5, -39))
        private val SIT_STEP_A = SIT.with(LEFT_LEG + 1 to at(-24, -34), LEFT_LEG + 2 to at(-43, -7))
        private val SIT_STEP_B = SIT.with(RIGHT_LEG + 1 to at(-21, -33), RIGHT_LEG + 2 to at(-39, -7))
        private val SIT_REACH_A = SIT.with(LEFT_ARM + 1 to at(-11, -78), LEFT_ARM + 2 to at(-15, -97))
        private val SIT_REACH_B = SIT.with(RIGHT_ARM + 1 to at(-8, -78), RIGHT_ARM + 2 to at(-11, -97))
        private val SIT_ACROSS = SIT.with(LEFT_ARM + 1 to at(-15, -61), LEFT_ARM + 2 to at(-32, -63), HEAD to at(-3, -83), NECK to at(-1, -67))

        /** Walking is a smaller, quicker march. */
        private const val WALK_MS = 1_200

        /** From 0 up to 1 and back, starting and ending slowly. */
        private fun swell(t: Float) = (1 - cos(2 * PI * t).toFloat()) / 2

        /** One side, then the other, each easing out and back from [rest]. */
        private fun swing(rest: Pose, a: Pose, b: Pose, ms: Int, period: Int, much: Float = 1f): Pose {
            val t = (ms % period) / period.toFloat() * 2
            return if (t < 1f) rest.mixed(a, swell(t) * much) else rest.mixed(b, swell(t - 1) * much)
        }

        /** Where the joints are [ms] into a move. */
        fun of(move: DemoMove, ms: Int, seated: Boolean): Pose {
            val period = GameDemo.MOVE_MS
            return when (move) {
                DemoMove.STILL -> if (seated) SIT else STAND
                DemoMove.MARCH -> if (seated) swing(SIT, SIT_MARCH_A, SIT_MARCH_B, ms, period) else swing(SIDE, MARCH_A, MARCH_B, ms, period)
                DemoMove.SIDE_STEP -> if (seated) swing(SIT, SIT_STEP_A, SIT_STEP_B, ms, period) else swing(STAND, STEP_A, STEP_A.mirrored(), ms, period)
                DemoMove.REACH -> if (seated) swing(SIT, SIT_REACH_A, SIT_REACH_B, ms, period) else swing(STAND, REACH_A, REACH_A.mirrored(), ms, period)
                DemoMove.TRAVEL -> swing(SIDE, MARCH_A, MARCH_B, ms, WALK_MS, 0.6f).turned()
                DemoMove.REACH_ACROSS -> SIT.mixed(SIT_ACROSS, swell((ms / (period / 2f)).coerceAtMost(1f) / 2))
            }
        }
    }
}

/** A plain chair, for the seated person. */
internal fun DrawScope.drawChair(origin: Offset, unit: Float, color: Color) {
    fun line(x1: Int, y1: Int, x2: Int, y2: Int) =
        drawLine(color, origin + Offset(x1 * unit, y1 * unit), origin + Offset(x2 * unit, y2 * unit), 4f * unit, StrokeCap.Round)
    line(-9, -28, 17, -28)
    line(17, -28, 20, -62)
    line(-7, -28, -8, -2)
    line(17, -28, 18, -2)
}
