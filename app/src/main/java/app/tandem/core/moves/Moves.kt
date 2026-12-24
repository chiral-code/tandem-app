package app.tandem.core.moves

import kotlinx.serialization.Serializable

/** Starting level. Gentle bodyweight is everyone's default. */
enum class MoveLevel(val title: String, val detail: String) {
    GENTLE("Gentle bodyweight", "Default. Slow pace, seated options, no jumping"),
    BEGINNER("Beginner", "Bodyweight moves, short rounds"),
    INTERMEDIATE("Intermediate", "More bodyweight moves"),
    EXPERT("Expert", "The full bodyweight library"),
}

enum class Effort(val word: String) { LOWER("Lower effort"), MEDIUM("Medium effort"), HIGHER("Higher effort") }

/** What a move needs. Each step includes the ones before it; no equipment is everyone's default. */
enum class Equipment(val title: String, val detail: String) {
    NONE("No equipment", "Bodyweight moves only"),
    HOME("Home equipment", "Adds bands, dumbbells, kettlebells, an exercise ball, a bench or a step"),
    GYM("Gym equipment", "Adds barbells, cables, machines and weight benches"),
    ;

    companion object {
        /** Maps a free-exercise-db equipment name to the step that covers it. */
        fun of(raw: String?): Equipment = when (raw?.lowercase()) {
            null, "", "body only" -> NONE
            "bands", "dumbbell", "kettlebells", "exercise ball", "medicine ball", "foam roll" -> HOME
            else -> GYM
        }
    }
}

enum class MoveSource(val credit: String) {
    TANDEM("Tandem rehab set"),
    FREE_EXERCISE_DB("free-exercise-db, The Unlicense"),
    CUSTOM("Your own move"),
}

data class Move(
    val id: String,
    val name: String,
    val line: String,
    val position: String,
    val effort: Effort,
    /** Every move has one. Shown when the person trains seated. */
    val seatedOption: String,
    val minLevel: MoveLevel,
    val source: MoveSource,
    val clinicianNote: String? = null,
    val jumping: Boolean = false,
    val instructions: List<String> = emptyList(),
    val category: String = "rehab",
    val equipment: Equipment = Equipment.NONE,
    /** Asset path of a still drawing (start and end position), or null. */
    val art: String? = null,
    /** Asset path of the same move drawn in a chair or wheelchair, or null. */
    val seatedArt: String? = null,
    /** Which "How do you move best?" answers this move suits. */
    val suits: Set<MoveAbility> = setOf(MoveAbility.STANDING),
) {
    fun visibleAt(level: MoveLevel): Boolean = minLevel.ordinal <= level.ordinal
}

/** The moves written for Tandem. They come first in the library. */
object RehabSet {

    /** Leg moves done standing or in a chair; no hands needed, one side at a time is fine. */
    private val FEET = setOf(MoveAbility.STANDING, MoveAbility.CHAIR, MoveAbility.LIMITED_ARMS, MoveAbility.ONE_SIDE)
    private val ANY_WAY = setOf(MoveAbility.STANDING, MoveAbility.CHAIR, MoveAbility.WHEELCHAIR)

    val jumpIn = Move(
        "jump_in", "Jump forward, both feet", "Hop a short way forward with both feet together.",
        "Standing", Effort.HIGHER,
        seatedOption = "Seated: lift both feet a little and set them down forward.",
        minLevel = MoveLevel.BEGINNER, source = MoveSource.TANDEM, jumping = true,
        clinicianNote = "Highest impact and fastest heart-rate rise. Needs steady landings; use the step version for balance or impact limits.",
        art = "art/jump_in_out.webp", seatedArt = "art/jump_in_out_seated.webp",
    )
    val jumpOut = Move(
        "jump_out", "Jump back, both feet", "Hop a short way back with both feet together.",
        "Standing", Effort.HIGHER,
        seatedOption = "Seated: slide both feet apart, then back together.",
        minLevel = MoveLevel.BEGINNER, source = MoveSource.TANDEM, jumping = true,
        clinicianNote = "Highest impact. Use step back for anyone with balance or impact limits.",
        art = "art/jump_in_out.webp", seatedArt = "art/jump_in_out_seated.webp",
    )
    val squat = Move(
        "squat", "Squat", "Bend at hips and knees as if to sit, then stand tall.",
        "Standing", Effort.MEDIUM,
        seatedOption = "Seated: lean forward from the hips, then sit tall again.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Depth set by comfort; a chair behind for safety.",
        art = "art/squat.webp", seatedArt = "art/squat_seated.webp", suits = FEET,
    )
    val stepIn = Move(
        "step_in", "Step forward", "Step forward, one foot then the other, then back.",
        "Standing", Effort.LOWER,
        seatedOption = "Seated: tap one foot forward, then the other.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Lower-impact swap for jump forward.",
        art = "art/step_in_out.webp", seatedArt = "art/step_in_out_seated.webp", suits = FEET,
    )
    val stepOut = Move(
        "step_out", "Step back", "Step back, one foot then the other, then forward again.",
        "Standing", Effort.LOWER,
        seatedOption = "Seated: tap one foot back, then the other.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Lower-impact swap for jump back.",
        art = "art/step_in_out.webp", seatedArt = "art/step_in_out_seated.webp", suits = FEET,
    )
    val sideSteps = Move(
        "side_steps", "Side steps", "Step to the side and bring the other foot to meet it.",
        "Standing", Effort.LOWER,
        seatedOption = "Seated: tap one foot out to the side, then the other.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Clear floor space; watch for feet crossing.",
        art = "art/side_steps.webp", seatedArt = "art/side_steps_seated.webp", suits = FEET,
    )
    val march = Move(
        "march", "Marching in place", "Lift one knee, then the other, at an easy pace.",
        "Standing or seated", Effort.LOWER,
        seatedOption = "Seated march: lift one knee, then the other.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Seated option; a counter to hold if balance is limited.",
        art = "art/march.webp", seatedArt = "art/march_seated.webp", suits = FEET,
    )
    val heelRaises = Move(
        "heel_raises", "Heel raises", "Rise onto the balls of your feet, then lower slowly.",
        "Standing, a chair to hold if needed", Effort.LOWER,
        seatedOption = "Seated: lift both heels, then lower them.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Hold a chair or counter.",
        art = "art/heel_raises.webp", seatedArt = "art/heel_raises_seated.webp", suits = FEET,
    )
    val toeTaps = Move(
        "toe_taps", "Toe taps", "Tap one foot forward, then the other.",
        "Standing or seated", Effort.LOWER,
        seatedOption = "Seated: lift your toes, keeping heels down, then lower.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Seated option; standing needs something to hold.",
        art = "art/toe_taps.webp", seatedArt = "art/toe_taps_seated.webp", suits = FEET,
    )
    val armReaches = Move(
        "arm_reaches", "Seated arm reaches", "Reach one arm forward, then the other, within a comfortable range.",
        "Seated", Effort.LOWER,
        seatedOption = "Seated: reach one arm forward, then the other.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Sturdy chair without wheels; reach only within a comfortable range.",
        art = "art/arm_reaches.webp", seatedArt = "art/arm_reaches_seated.webp",
        suits = setOf(MoveAbility.CHAIR, MoveAbility.WHEELCHAIR, MoveAbility.ONE_SIDE),
    )

    val legLiftBack = Move(
        "leg_lift_back", "Leg lift back, holding a chair",
        "Hold the back of a chair, lift one straight leg a little way behind you, then lower it. Then the other leg.",
        "Standing, holding a chair", Effort.LOWER,
        seatedOption = "Seated: sit tall and slide one heel back under the chair, then the other.",
        minLevel = MoveLevel.GENTLE, source = MoveSource.TANDEM,
        clinicianNote = "Sturdy chair that won't slide. A small lift is enough; keep the back upright, no arching.",
        art = "art/leg_lift_back.webp", seatedArt = "art/leg_lift_back_seated.webp",
        suits = setOf(MoveAbility.STANDING, MoveAbility.CHAIR, MoveAbility.ONE_SIDE),
    )

    val all: List<Move> = listOf(
        jumpIn, jumpOut, squat, stepIn, stepOut, sideSteps, march, heelRaises, toeTaps, armReaches, legLiftBack,
    ) + AdaptiveSet.all
}

/** The shape of one entry in assets/exercises.json (trimmed free-exercise-db). */
@Serializable
data class ExerciseEntry(
    val id: String,
    val name: String,
    val level: String,
    val category: String,
    val force: String? = null,
    val mechanic: String? = null,
    val primaryMuscles: List<String> = emptyList(),
    val instructions: List<String> = emptyList(),
    val equipment: String = "body only",
    /** Name of the drawing in assets/art/ (without .webp), or null. Several moves can share one. */
    val art: String? = null,
    /** Name of the seated drawing in assets/art/, or null. */
    val seatedArt: String? = null,
)

object ExerciseMapper {

    fun levelFor(entry: ExerciseEntry): MoveLevel = when (entry.level) {
        "beginner" -> if (entry.category == "stretching") MoveLevel.GENTLE else MoveLevel.BEGINNER
        "intermediate" -> MoveLevel.INTERMEDIATE
        else -> MoveLevel.EXPERT
    }

    fun seatedOptionFor(muscles: List<String>): String {
        val m = muscles.firstOrNull().orEmpty()
        return when (m) {
            "calves" -> "In a chair: lift both heels, then lower them."
            "quadriceps", "hamstrings", "glutes", "adductors", "abductors" ->
                "In a chair: lift one knee, then the other, for the same count."
            "biceps", "triceps", "forearms", "shoulders", "chest", "lats", "middle back", "traps" ->
                "In a chair: reach forward or overhead within a comfortable range."
            "abdominals", "lower back" -> "In a chair: sit tall, then lean gently side to side."
            "neck" -> "In a chair: the same move, slowly, within a comfortable range."
            else -> "In a chair: a gentle version of the same move, or swap in a seated move."
        }
    }

    /** "Bodyweight", "Dumbbell", "E-z curl bar" and so on. */
    fun equipmentWord(raw: String): String =
        if (Equipment.of(raw) == Equipment.NONE) "Bodyweight" else raw.replaceFirstChar { it.uppercase() }

    private val legMuscles = setOf("quadriceps", "hamstrings", "glutes", "calves", "adductors", "abductors")

    /** Gym-library moves are written for standing; leg-only bodyweight moves need no hands. */
    fun suitsFor(entry: ExerciseEntry): Set<MoveAbility> {
        val legsOnly = entry.primaryMuscles.isNotEmpty() && entry.primaryMuscles.all { it in legMuscles }
        return if (legsOnly && Equipment.of(entry.equipment) == Equipment.NONE) setOf(MoveAbility.STANDING, MoveAbility.LIMITED_ARMS)
        else setOf(MoveAbility.STANDING)
    }

    fun toMove(entry: ExerciseEntry): Move {
        val muscles = entry.primaryMuscles.joinToString(", ")
        val level = levelFor(entry)
        val kitFix = ExerciseOverrides.equipment[entry.id]
        val kit = kitFix?.first ?: equipmentWord(entry.equipment)
        return Move(
            id = "db_${entry.id}",
            name = entry.name,
            line = entry.instructions.firstOrNull() ?: "Works the $muscles.",
            position = if (muscles.isBlank()) kit else "$kit · $muscles",
            effort = when (level) {
                MoveLevel.GENTLE, MoveLevel.BEGINNER -> Effort.LOWER
                MoveLevel.INTERMEDIATE -> Effort.MEDIUM
                MoveLevel.EXPERT -> Effort.HIGHER
            },
            seatedOption = seatedOptionFor(entry.primaryMuscles),
            minLevel = level,
            source = MoveSource.FREE_EXERCISE_DB,
            clinicianNote = "Imported from a gym library, not yet reviewed for rehab. Check with your clinician.",
            instructions = entry.instructions,
            category = entry.category,
            equipment = kitFix?.second ?: Equipment.of(entry.equipment),
            art = entry.art?.let { "art/$it.webp" },
            seatedArt = entry.seatedArt?.let { "art/$it.webp" },
            suits = suitsFor(entry),
        ).let { ExerciseOverrides.rewrites[entry.id]?.invoke(it) ?: it }
    }
}

/**
 * Hand fixes to free-exercise-db entries, kept in code so a data refresh keeps them.
 * Equipment: entries listed as "body only" that need something to lie, rest or kneel on.
 * Rewrites: moves kept for Tandem in a calmer form than the source describes.
 */
object ExerciseOverrides {

    val equipment: Map<String, Pair<String, Equipment>> = mapOf(
        "Crunch_-_Legs_On_Exercise_Ball" to ("Exercise ball" to Equipment.HOME),
        "Flutter_Kicks" to ("Bench" to Equipment.HOME),
        "Push-Ups_With_Feet_Elevated" to ("Step" to Equipment.HOME),
        "Natural_Glute_Ham_Raise" to ("Machine" to Equipment.GYM),
    )

    val rewrites: Map<String, (Move) -> Move> = mapOf(
        // Seated captions that match their drawings, instead of the caption picked by muscle group.
        "Butt-Ups" to { m ->
            m.copy(seatedOption = "In a chair: sit tall, lift one leg a little way, then lower it. Then the other leg.")
        },
        "Trail_Running_Walking" to { m ->
            m.copy(seatedOption = "Roll or walk: in a wheelchair, push your wheels along a clear, level path at an easy pace.")
        },
        "Shadow_Boxing" to { m ->
            m.copy(
                name = "Shadow Boxing, slow and seated",
                line = "Sit tall with your hands up near your face. Reach one arm forward in a slow, soft punch, " +
                    "bring it back, then the other arm.",
                position = "Seated · shoulders, arms",
                effort = Effort.LOWER,
                seatedOption = "Already seated. In a wheelchair, set the brakes first.",
                suits = setOf(MoveAbility.CHAIR, MoveAbility.WHEELCHAIR, MoveAbility.ONE_SIDE),
                instructions = listOf(
                    "Sit tall in a sturdy chair, or in a wheelchair with the brakes on. Feet flat if you can.",
                    "Bring both hands up near your face, elbows soft.",
                    "Slowly reach one arm forward at shoulder height, as if pressing into a soft pillow, then bring it back.",
                    "Switch arms. Keep it slow and smooth: there is nothing to hit and no need to hurry.",
                ),
                clinicianNote = "Rewritten from a fast, standing boxing drill as a slow, seated arm move. " +
                    "Keep the reach within a comfortable range; no twisting at speed.",
            )
        },
    )
}

/**
 * The exercises each key starts with: gentle moves, all done in place. There are fifteen, so the last
 * few keys start with one that came earlier.
 */
object SlotDefaults {
    private val gentle = listOf(
        "march", "side_steps", "heel_raises", "toe_taps", "arm_reaches", "shoulder_shrug", "reach_left", "reach_right",
        "trunk_lean", "step_in", "step_out", "arm_swing", "cross_reach", "one_arm_reach", "tall_breath",
    )

    val moves: List<String> = forEveryKey(gentle)

    /** As many as there can be keys, starting over when [ids] runs out. */
    fun forEveryKey(ids: List<String>): List<String> = List(app.tandem.core.game.Slots.MAX_PAIRS) { ids[it % ids.size] }
}
