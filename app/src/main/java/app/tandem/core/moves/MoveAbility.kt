package app.tandem.core.moves

import app.tandem.core.game.Position
import app.tandem.core.game.Slots

/**
 * "How do you move best?" Pick any. The first three are ways of moving: a move fits
 * if it suits any of the ways picked. The next two are limits: a move fits only if
 * it suits each limit picked. "I'll pick moves myself" turns the matching off.
 */
enum class MoveAbility(val title: String, val detail: String, val isLimit: Boolean = false) {
    STANDING("Standing", "On your feet, with something to hold if you like"),
    CHAIR("Seated in a chair", "In a sturdy chair"),
    WHEELCHAIR("Wheelchair", "Moves that work in your chair, with the brakes on"),
    LIMITED_ARMS("Limited arm or hand movement", "Moves that need little or no use of your hands", isLimit = true),
    ONE_SIDE("One side stronger than the other", "Moves you can do with your stronger side, or one side at a time", isLimit = true),
    PICK_MYSELF("I'll pick moves myself", "Show every move; you choose. This clears the choices above."),
}

object MoveFit {

    /** Matching is on when anything other than "I'll pick moves myself" is picked. */
    fun active(abilities: Set<MoveAbility>): Boolean =
        abilities.isNotEmpty() && MoveAbility.PICK_MYSELF !in abilities

    fun fits(move: Move, abilities: Set<MoveAbility>): Boolean {
        if (!active(abilities)) return true
        val ways = abilities.filter { !it.isLimit }
        val limits = abilities.filter { it.isLimit }
        return (ways.isEmpty() || ways.any { it in move.suits }) && limits.all { it in move.suits }
    }

    /** "I'll pick moves myself" stands alone; picking anything else clears it. */
    fun toggle(current: Set<MoveAbility>, a: MoveAbility): Set<MoveAbility> = when {
        a in current -> current - a
        a == MoveAbility.PICK_MYSELF -> setOf(a)
        else -> current - MoveAbility.PICK_MYSELF + a
    }

    /** Where games start: seated when a chair is the only way picked. */
    fun position(abilities: Set<MoveAbility>): Position? {
        if (!active(abilities)) return null
        val ways = abilities.filter { !it.isLimit }.toSet()
        return when {
            ways == setOf(MoveAbility.CHAIR) -> Position.SEATED
            ways.isNotEmpty() -> Position.ON_THE_MOVE
            else -> null
        }
    }

    /** The first moves to try for each way, gentlest way first. */
    private val preferred: Map<MoveAbility, List<String>> = mapOf(
        MoveAbility.WHEELCHAIR to listOf("reach_left", "reach_right", "wheelchair_push", "trunk_lean", "shoulder_shrug", "pressure_shift"),
        MoveAbility.CHAIR to listOf("march", "toe_taps", "heel_raises", "arm_reaches", "trunk_lean", "shoulder_shrug"),
        MoveAbility.STANDING to SlotDefaults.moves,
    )

    /** The exercises the keys start with, all from the Tandem set and all fitting. */
    fun startingMoves(abilities: Set<MoveAbility>): List<String> {
        if (!active(abilities)) return SlotDefaults.moves
        val byId = RehabSet.all.associateBy { it.id }
        val ways = listOf(MoveAbility.WHEELCHAIR, MoveAbility.CHAIR, MoveAbility.STANDING).filter { it in abilities }
        val candidates = ways.flatMap { preferred[it].orEmpty() } + preferred.values.flatten() + RehabSet.all.map { it.id }
        val picked = candidates.distinct()
            .mapNotNull { byId[it] }
            .filter { !it.jumping && fits(it, abilities) }
            .map { it.id }
            .take(Slots.MAX_PAIRS)
        // Starting over beats filling up with moves that don't fit.
        return if (picked.isEmpty()) SlotDefaults.moves else SlotDefaults.forEveryKey(picked)
    }
}
