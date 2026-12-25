package app.tandem.core.moves

import app.tandem.core.game.Position

/** How someone does the moves. "Roll or walk" covers wheels and feet alike. */
enum class Stance(val title: String, val detail: String) {
    ON_THE_MOVE("Roll or walk", "Standing or in a wheelchair, moving where you are"),
    SEATED("Seated", "Every move done in your seat"),
    BOTH("Both", "Moves show their seated version too"),
}

/** Which part of the move library is in play. */
enum class LibraryScope(val title: String, val detail: String) {
    REHAB_ONLY("Tandem rehab set only", "The moves written for Tandem"),
    REHAB_PLUS_GENTLE("Rehab set plus gentle extras", "Adds gentle stretches from the wider library"),
    UP_TO_LEVEL("Everything up to this level", "The whole library up to this level"),
}

/**
 * The choices under one starting level's "More options": which moves, and how they are done.
 * Pace is not here; it is one setting for everything (see core.session.Pace).
 */
@kotlinx.serialization.Serializable
data class LevelOptions(
    val stance: Stance,
    val jumping: Boolean,
    val library: LibraryScope,
    /** No equipment unless someone chooses more. */
    val equipment: Equipment = Equipment.NONE,
) {
    /** The position games start from with this stance. */
    val position: Position get() = if (stance == Stance.SEATED) Position.SEATED else Position.ON_THE_MOVE

    /** Seated versions are shown when someone trains seated or wants both. */
    val showSeated: Boolean get() = stance != Stance.ON_THE_MOVE
}

object LevelDefaults {

    fun forLevel(level: MoveLevel): LevelOptions = when (level) {
        MoveLevel.GENTLE -> LevelOptions(Stance.BOTH, jumping = false, library = LibraryScope.REHAB_PLUS_GENTLE)
        MoveLevel.BEGINNER -> LevelOptions(Stance.ON_THE_MOVE, jumping = false, library = LibraryScope.UP_TO_LEVEL)
        MoveLevel.INTERMEDIATE -> LevelOptions(Stance.ON_THE_MOVE, jumping = true, library = LibraryScope.UP_TO_LEVEL)
        MoveLevel.EXPERT -> LevelOptions(Stance.ON_THE_MOVE, jumping = true, library = LibraryScope.UP_TO_LEVEL)
    }

    val all: Map<MoveLevel, LevelOptions> = MoveLevel.entries.associateWith { forLevel(it) }

    fun isCustomized(level: MoveLevel, options: LevelOptions): Boolean = options != forLevel(level)
}

/** Which moves a level and its options let in. Jumping off always wins. */
object MoveFilter {

    /** Lower-impact swaps used whenever jumping is off. */
    val stepSwap: Map<String, String> = mapOf("jump_in" to "step_in", "jump_out" to "step_out")

    fun allows(move: Move, level: MoveLevel, options: LevelOptions): Boolean {
        // Someone's own moves are always theirs to use.
        if (move.source == MoveSource.CUSTOM) return true
        if (!move.visibleAt(level)) return false
        if (move.jumping && !options.jumping) return false
        if (move.equipment > options.equipment) return false
        return when (options.library) {
            LibraryScope.REHAB_ONLY -> move.source == MoveSource.TANDEM
            LibraryScope.REHAB_PLUS_GENTLE -> move.source == MoveSource.TANDEM || move.minLevel == MoveLevel.GENTLE
            LibraryScope.UP_TO_LEVEL -> true
        }
    }

    /** What [allows] lets in, as a sentence. */
    fun inWords(level: MoveLevel, options: LevelOptions): String {
        val moves = if (level == MoveLevel.GENTLE) "gentle moves" else "moves up to ${level.title.lowercase()} level,"
        val kit = when (options.equipment) {
            Equipment.NONE -> "no equipment"
            Equipment.HOME -> "some home equipment"
            Equipment.GYM -> "some home and gym equipment"
        }
        val from = when (options.library) {
            LibraryScope.REHAB_ONLY -> "the Tandem rehab set"
            LibraryScope.REHAB_PLUS_GENTLE -> "the Tandem rehab set and gentle extras"
            LibraryScope.UP_TO_LEVEL -> "the whole library"
        }
        return "Showing $moves with ${if (options.jumping) "" else "no jumping and "}$kit, from $from."
    }

    fun count(moves: Collection<Move>, level: MoveLevel, options: LevelOptions): Int =
        moves.count { allows(it, level, options) }

    /** The move id to use for a key: a jump becomes its step version when jumping is off. */
    fun forOptions(id: String, options: LevelOptions): String =
        if (!options.jumping) stepSwap[id] ?: id else id
}
