package app.tandem.core.moves

import app.tandem.core.Letters
/** A move someone wrote themselves. Kept per profile. */
data class CustomMove(
    val id: Long,
    val name: String,
    val line: String,
    /** Done seated rather than standing. */
    val seated: Boolean,
    val effort: Effort,
    /** How to do it seated, in their words. Blank uses a plain default. */
    val seatedLine: String = "",
)

object CustomMoves {
    const val PREFIX = "custom_"
    const val NAME_MAX = 40
    const val LINE_MAX = 140

    fun idFor(id: Long): String = "$PREFIX$id"

    fun isCustom(moveId: String): Boolean = moveId.startsWith(PREFIX)

    /** The same move, whoever wrote it and wherever it is kept. */
    fun same(a: Move, b: Move): Boolean =
        a.name == b.name && a.line == b.line && a.seatedOption == b.seatedOption && a.position == b.position && a.effort == b.effort

    /** Every move needs a seated option; this one is used when none is written. */
    fun defaultSeatedLine(seated: Boolean): String =
        if (seated) "Already seated. In a wheelchair, set the brakes first."
        else "Seated: the same move, sitting tall, within a comfortable range."

    /** Trimmed, single-spaced and kept short. Null when the name or line is blank. */
    fun clean(c: CustomMove): CustomMove? {
        fun tidy(s: String, max: Int) = Letters.first(s.trim().replace(Regex("\\s+"), " "), max)
        val name = tidy(c.name, NAME_MAX)
        val line = tidy(c.line, LINE_MAX)
        if (name.isBlank() || line.isBlank()) return null
        return c.copy(name = name, line = line, seatedLine = tidy(c.seatedLine, LINE_MAX))
    }

    fun toMove(c: CustomMove): Move = Move(
        id = idFor(c.id),
        name = c.name,
        line = c.line,
        position = if (c.seated) "Your move · Seated" else "Your move · Standing",
        effort = c.effort,
        seatedOption = c.seatedLine.ifBlank { defaultSeatedLine(c.seated) },
        minLevel = MoveLevel.GENTLE,
        source = MoveSource.CUSTOM,
        clinicianNote = "Written by you. Check new moves with your clinician.",
        // Written by the person themselves, so it fits however they move.
        suits = MoveAbility.entries.toSet() - MoveAbility.PICK_MYSELF,
        category = "custom",
    )
}
