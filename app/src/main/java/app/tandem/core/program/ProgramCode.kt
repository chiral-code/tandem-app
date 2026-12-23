package app.tandem.core.program

import kotlinx.serialization.json.Json

/** A program's limits as a code. It carries settings only: no name, no dates and no results. */
object ProgramCode {
    private const val PREFIX = "TANDEM1"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = false
    }

    fun encode(limits: ProgramLimits): String =
        CodeText.encode(PREFIX, json.encodeToString(ProgramLimits.serializer(), limits.sane()).toByteArray())

    /** The limits, or null when the text isn't a whole, unbroken program code. */
    fun decode(text: String): ProgramLimits? = runCatching {
        json.decodeFromString(ProgramLimits.serializer(), String(CodeText.decode(PREFIX, text) ?: return null)).sane()
    }.getOrNull()
}
