package app.tandem.core.game

/** What Count and Recall shows. */
enum class CountKind(val title: String) {
    NUMBERS("Numbers"),
    LETTERS("Letters"),
    BOTH("Both"),
}

/** One number or letter: what shows on the circle, and how it is said. */
data class CountItem(val label: String, val word: String)

object CountItems {
    private val numbers = listOf("One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine")
        .mapIndexed { i, w -> CountItem("${i + 1}", w) }

    /** Letters that sound and look different from each other, so none is easy to mix up. */
    private val letters = listOf("A", "F", "H", "K", "L", "M", "R", "S", "X").map { CountItem(it, it) }

    fun of(kind: CountKind): List<CountItem> = when (kind) {
        CountKind.NUMBERS -> numbers
        CountKind.LETTERS -> letters
        CountKind.BOTH -> numbers.take(5) + letters.take(5)
    }
}

/** One thing that can be picked on the recall card. [words] is said by screen readers and matched by voice. */
data class RecallChoice(val id: Int, val face: Face, val words: String)

/**
 * The recall card: after a round (or a list), "what were they, in order?" It is the only way the
 * app can know what someone remembered. "Show me" always gives the answer, nothing is scored on
 * screen, and nothing is held against anyone.
 */
object Recall {
    /** For games that aren't about a list, only the last few cues are asked for. */
    const val LAST_FEW = 3

    /** Said on the card when one of the cues it asks for was skipped. */
    const val SKIPPED_NOTE = "This includes any you skipped."

    /** On unless switched off, for the games that are about remembering a list. */
    fun onByDefault(game: Game): Boolean = game == Game.SEQUENCE || game == Game.COUNT_RECALL

    /** Count and Recall is nothing without its question. */
    fun alwaysOn(game: Game): Boolean = game == Game.COUNT_RECALL

    fun question(game: Game, count: Int): String = when (game) {
        Game.SEQUENCE, Game.COUNT_RECALL -> "What were they, in order?"
        Game.RULE_SWITCH, Game.INK_VS_WORD -> "What were the last $count colors, in order?"
        else -> "What were the last $count cues, in order?"
    }

    fun choices(game: Game, options: GameOptions, slots: List<Slot>, look: CueLook): List<RecallChoice> = when (game) {
        Game.COUNT_RECALL -> CountItems.of(options.countKind).mapIndexed { i, c -> RecallChoice(i, Face.Glyph(null, null, c.label), c.word) }
        // These mix a color with a letter or word, so only the colors are asked for.
        Game.RULE_SWITCH, Game.INK_VS_WORD -> {
            val plain = game.isJustColor(options, look)
            slots.map { RecallChoice(it.index, Face.Swatch(it.color, plain), it.color.word) }
        }
        else -> slots.map { RecallChoice(it.index, GameFormatter.keyFace(game, options, it, game.isJustColor(options, look)), GameFormatter.keyWords(game, options, it, look)) }
    }

    /** The share of places filled with the right thing, 0 to 1. */
    fun share(expected: List<Int>, answer: List<Int>): Double =
        if (expected.isEmpty()) 0.0 else expected.indices.count { answer.getOrNull(it) == expected[it] }.toDouble() / expected.size

    /**
     * The choices named in something said, in the order they were said. Each choice is known by its
     * most telling word: "teal circle" is heard from "teal", unless two choices share that word.
     * With many pairs they do, and then it takes both words.
     */
    fun heard(phrase: String, choices: List<RecallChoice>): List<Int> {
        val byWord = mutableMapOf<String, Int?>()
        choices.forEach { c ->
            c.words.lowercase().split(" ").filter { it != "letter" }.forEach { w -> byWord[w] = if (w in byWord) null else c.id }
        }
        ALSO_HEARD.forEach { (said, means) -> if (said !in byWord) byWord[means]?.let { byWord[said] = it } }
        val whole = choices.map { c -> c.id to c.words.lowercase().split(" ").filter { it != "letter" } }.filter { it.second.size > 1 }
        val out = mutableListOf<Int>()
        val words = phrase.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        var i = 0
        while (i < words.size) {
            val full = whole.firstOrNull { (_, own) -> own.indices.all { k -> words.getOrNull(i + k).let { it == own[k] || ALSO_HEARD[it] == own[k] } } }
            if (full != null) {
                out += full.first
                i += full.second.size
                continue
            }
            val id = byWord[words[i]]
            if (id != null) {
                out += id
                // "teal circle" names one thing, not two.
                val own = choices.first { it.id == id }.words.lowercase().split(" ")
                while (i + 1 < words.size && words[i + 1] in own && words[i + 1] != words[i]) i++
            }
            i++
        }
        return out
    }

    /** What a speech recognizer often writes for a number or a single letter. */
    private val ALSO_HEARD = mapOf(
        "1" to "one", "won" to "one", "2" to "two", "to" to "two", "too" to "two", "3" to "three", "4" to "four", "for" to "four",
        "5" to "five", "6" to "six", "7" to "seven", "8" to "eight", "ate" to "eight", "9" to "nine",
        "ay" to "a", "eh" to "a", "bee" to "b", "be" to "b", "see" to "c", "sea" to "c", "dee" to "d", "ef" to "f", "eff" to "f",
        "aitch" to "h", "kay" to "k", "okay" to "k", "el" to "l", "ell" to "l", "em" to "m", "are" to "r", "ar" to "r", "ess" to "s", "ex" to "x",
    )
}
