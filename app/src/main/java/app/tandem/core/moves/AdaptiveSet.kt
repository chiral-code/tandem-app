package app.tandem.core.moves

import app.tandem.core.moves.MoveAbility.CHAIR
import app.tandem.core.moves.MoveAbility.LIMITED_ARMS
import app.tandem.core.moves.MoveAbility.ONE_SIDE
import app.tandem.core.moves.MoveAbility.STANDING
import app.tandem.core.moves.MoveAbility.WHEELCHAIR

/**
 * Original moves for every answer to "How do you move best?": upper-body,
 * trunk and wheelchair moves, so each answer has at least three to choose from.
 * Part of the Tandem set.
 */
object AdaptiveSet {

    /** Most of these have no drawing yet and show the plain line icon. */
    const val CATEGORY = "adaptive"

    private fun move(
        id: String,
        name: String,
        line: String,
        position: String,
        seated: String,
        note: String,
        suits: Set<MoveAbility>,
        effort: Effort = Effort.LOWER,
        art: String? = null,
        seatedArt: String? = null,
    ) = Move(
        id = id, name = name, line = line, position = position, effort = effort,
        seatedOption = seated, minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = note, suits = suits, category = CATEGORY, art = art, seatedArt = seatedArt,
    )

    val wheelchairPush = move(
        "wheelchair_push", "Wheelchair push forward and back",
        "Push your wheels forward a short way, then pull them back to where you started.",
        "In a wheelchair",
        "In a chair without wheels: slide your palms forward along your thighs, then back.",
        "Clear space in front and behind. A short, smooth push is enough.",
        setOf(WHEELCHAIR),
        art = "art/Trail_Running_Walking_seated.webp", seatedArt = "art/Trail_Running_Walking_seated.webp",
    )
    val reachLeft = move(
        "reach_left", "Reach left",
        "Sit or stand tall and reach one arm out to the left, then come back to the middle.",
        "Standing or seated",
        "Seated: reach out to the left with either arm, then back to the middle.",
        "In a wheelchair, brakes on. Reach only as far as stays steady.",
        setOf(STANDING, CHAIR, WHEELCHAIR, ONE_SIDE),
    )
    val reachRight = move(
        "reach_right", "Reach right",
        "Sit or stand tall and reach one arm out to the right, then come back to the middle.",
        "Standing or seated",
        "Seated: reach out to the right with either arm, then back to the middle.",
        "In a wheelchair, brakes on. Reach only as far as stays steady.",
        setOf(STANDING, CHAIR, WHEELCHAIR, ONE_SIDE),
    )
    val trunkLean = move(
        "trunk_lean", "Trunk lean",
        "Sit or stand tall, lean your upper body a little to one side, back to the middle, then to the other side.",
        "Standing or seated",
        "Seated: sit tall and lean a little to one side, then the other. Hands can rest in your lap.",
        "A small lean. Brakes on in a wheelchair; stop if it feels unsteady.",
        setOf(STANDING, CHAIR, WHEELCHAIR, LIMITED_ARMS, ONE_SIDE),
    )
    val pressureShift = move(
        "pressure_shift", "Pressure-relief shift",
        "Shift your weight onto one side for a slow count of three, then onto the other side.",
        "Standing or seated",
        "Seated: shift your weight onto one hip for a slow count of three, then the other.",
        "Also a pressure-relief habit for wheelchair users. Shift only as far as is comfortable.",
        setOf(STANDING, CHAIR, WHEELCHAIR, LIMITED_ARMS, ONE_SIDE),
    )
    val shoulderShrug = move(
        "shoulder_shrug", "Shoulder shrug",
        "Lift your shoulders toward your ears, hold for a moment, then let them drop.",
        "Standing or seated",
        "Seated: the same shrug, sitting tall.",
        "No hands needed. One shoulder at a time is fine.",
        setOf(STANDING, CHAIR, WHEELCHAIR, LIMITED_ARMS, ONE_SIDE),
    )
    val headTurn = move(
        "head_turn", "Head turn",
        "Turn your head slowly to look left, back to the middle, then to look right.",
        "Standing or seated",
        "Seated: the same slow turn, sitting tall.",
        "Slow and small. Stop if you feel dizzy. After a recent concussion, check with your clinician first.",
        setOf(STANDING, CHAIR, WHEELCHAIR, LIMITED_ARMS, ONE_SIDE),
    )
    val oneArmReach = move(
        "one_arm_reach", "One-arm reach forward",
        "Reach one arm forward at shoulder height, then bring it back. Use the arm that feels best.",
        "Standing or seated",
        "Seated: reach one arm forward, then bring it back.",
        "Within a comfortable range. Either arm, or the stronger one only.",
        setOf(STANDING, CHAIR, WHEELCHAIR, ONE_SIDE),
        art = "art/arm_reaches.webp", seatedArt = "art/arm_reaches_seated.webp",
    )
    val crossReach = move(
        "cross_reach", "Reach across your body",
        "Reach one hand across your body toward the other knee, then come back. Then the other hand if you like.",
        "Standing or seated",
        "Seated: reach one hand across toward the other knee, then back.",
        "A gentle twist only. One hand is fine.",
        setOf(STANDING, CHAIR, WHEELCHAIR, ONE_SIDE),
    )
    val armSwing = move(
        "arm_swing", "Big arm swing",
        "Swing both arms forward and up in a big, easy arc, then let them come down.",
        "Standing or seated",
        "Seated: swing your arms forward and up, then down, sitting tall.",
        "Slow and easy; shoulder height is plenty.",
        setOf(STANDING, CHAIR, WHEELCHAIR),
    )
    val tallBreath = move(
        "tall_breath", "Sit or stand tall and breathe",
        "Breathe in slowly as you sit or stand tall, then breathe out slowly and soften.",
        "Standing or seated",
        "Seated: breathe in as you sit tall, then breathe out and soften.",
        "A calm move for low-energy days. No hands needed.",
        setOf(STANDING, CHAIR, WHEELCHAIR, LIMITED_ARMS, ONE_SIDE),
    )

    val all: List<Move> = listOf(
        reachLeft, reachRight, wheelchairPush, trunkLean, pressureShift,
        shoulderShrug, headTurn, oneArmReach, crossReach, armSwing, tallBreath,
    )
}
