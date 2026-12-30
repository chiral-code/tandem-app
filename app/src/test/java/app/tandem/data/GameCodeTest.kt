package app.tandem.data

import app.tandem.core.game.Slots
import app.tandem.core.game.KeyShape
import app.tandem.core.game.KeyPicture
import app.tandem.core.game.KeyPattern
import app.tandem.core.game.CountKind
import app.tandem.core.game.CueLook
import app.tandem.core.game.Game
import app.tandem.core.game.GameGroup
import app.tandem.core.game.GameOptions
import app.tandem.core.game.KeyColor
import app.tandem.core.game.PairDirection
import app.tandem.core.game.PairKind
import app.tandem.core.moves.AdaptiveSet
import app.tandem.core.moves.CustomMove
import app.tandem.core.moves.CustomMoves
import app.tandem.core.moves.Effort
import app.tandem.core.moves.ExerciseEntry
import app.tandem.core.moves.ExerciseMapper
import app.tandem.core.moves.Move
import app.tandem.core.moves.MoveLevel
import app.tandem.core.moves.RehabSet
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.program.CodeText
import app.tandem.core.program.ProgramCode
import app.tandem.core.program.ProgramLimits
import app.tandem.core.session.CuesMove
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.Decoder
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class GameCodeTest {

    private val entries = Json { ignoreUnknownKeys = true }
        .decodeFromString(ListSerializer(ExerciseEntry.serializer()), File("src/main/assets/exercises.json").readText())

    /** Every exercise that comes with the app, in the order the app lists them. */
    private val everyMove: List<Move> = (RehabSet.all + AdaptiveSet.all).distinctBy { it.id } + entries.map(ExerciseMapper::toMove)
    private val phone = everyMove.associateBy { it.id }

    private fun any(r: Random) = GameSetup.from(
        Settings(
            game = Game.entries.random(r),
            gameOptions = GameOptions(
                r.nextInt(2, 5), PairKind.entries.random(r), PairDirection.entries.random(r), r.nextInt(2, 8), r.nextInt(2, 5), r.nextInt(1, 3),
                CountKind.entries.random(r), r.nextInt(3, 8), if (r.nextBoolean()) listOf("Window", "Couch") else emptyList(),
            ),
            slotMoves = List(20) { everyMove.random(r).id },
            slotReps = List(20) { r.nextInt(1, 16) },
            pairHints = r.nextBoolean(), shufflePairs = r.nextBoolean(), repsChallenge = r.nextBoolean(),
            cueVoice = CueVoice.entries.random(r), cueLook = CueLook.entries.random(r),
            paceSec = r.nextInt(0, 9), cuesMove = CuesMove.entries.random(r), beatSec = r.nextInt(2, 9), roundSec = r.nextInt(4, 25) * 5,
            recallGames = Game.entries.filter { r.nextBoolean() }.toSet(),
            cues = if (r.nextInt(4) == 0) null else r.nextInt(1, 41),
            slotColors = if (r.nextInt(3) == 0) KeyColor.entries else KeyColor.entries.shuffled(r),
        ),
    )

    @Test
    fun everyGameReadsBackTheSame() {
        val r = Random(7)
        repeat(500) {
            val g = DesignedGame("Morning ${it % 9}", any(r))
            val back = GameCode.decode(GameCode.encode(g))!!
            assertEquals(g.name, back.name)
            assertTrue(back.setup.same(g.setup))
            assertTrue(GameStory.tell(back.setup) { m -> m }.size >= 5)
        }
    }

    @Test
    fun theTwoKindsOfCodeAreNeverMixedUp() {
        val game = GameCode.encode(DesignedGame("A", GameSetup.from(Settings())))
        assertNull(ProgramCode.decode(game))
        assertNull(GameCode.decode(ProgramCode.encode(ProgramLimits(maxPairs = 2))))
        assertNull(GameCode.decode(game.dropLast(5)))
        assertNull(GameCode.decode(""))
    }

    @Test
    fun aMadeUpCodeCannotSetUpAnythingTheAppWouldNot() {
        fun code(json: String) = CodeText.encode(GameCode.PREFIX, json.toByteArray())
        val g = GameCode.decode(
            code(
                """{"name":"  Too\\n long ${"x".repeat(90)}","setup":{"game":"SEQUENCE","gameOptions":{"pairs":99,"sequenceLength":50,"spots":["${"y".repeat(400)}"]},
                "moves":["custom_9","jump_off_roof"],"pairHints":true,"shufflePairs":false,"repsChallenge":false,"cueVoice":"SCREEN","paceSec":-3,"reps":[900],"beatSec":0,"cues":5000,"cuesMove":"ON_A_BEAT","roundSec":99999}}""",
            ),
        )!!
        assertTrue(g.name.length <= SavedGames.NAME_MAX)
        assertEquals(20, g.setup.pairs)
        assertEquals(7, g.setup.gameOptions.sequenceLength)
        assertEquals(SlotDefaults.moves, g.setup.moves)
        assertEquals(15, g.setup.reps.first())
        assertEquals(0, g.setup.paceSec)
        assertEquals(2, g.setup.beatSec)
        assertEquals(120, g.setup.roundSec)
        assertEquals(40, g.setup.cues)
        assertNull(GameCode.decode(code("{}")))
        assertNull(GameCode.decode(code("""{"setup":{"game":"NO_SUCH_GAME"}}""")))
    }

    private fun nameOf(id: String) = phone[id]?.name

    @Test
    fun aGameOpensFromItsQrCodeItsLinkAndThePagesButton() {
        val r = Random(5)
        repeat(100) {
            val g = DesignedGame("Kitchen", any(r)).let { d -> GameCode.decode(GameCode.encode(d))!! }
            val code = GameCode.encode(g)
            assertEquals(LoadedGame(g, true), GameLink.open(GameLink.forQr(code)))
            assertEquals(LoadedGame(g, false), GameLink.open(GameLink.forSharing(code)))
            val plain = code.replace("-", "")
            assertEquals(LoadedGame(g, true), GameLink.open("tandem://game/$plain?qr"))
            assertEquals(LoadedGame(g, false), GameLink.open("tandem://game/$plain"))
            // A pasted link works where a code does.
            assertEquals(g, GameCode.decode(GameLink.forSharing(code)))
            assertEquals(g, GameCode.decode(GameLink.forQr(code)))
        }
    }

    @Test
    fun aBrokenLinkSaysSoAndAnotherSitesLinkIsIgnored() {
        val code = GameCode.encode(DesignedGame("A", GameSetup.from(Settings())))
        assertEquals(LoadedGame(null, true), GameLink.open(GameLink.forQr(code.dropLast(3))))
        assertEquals(LoadedGame(null, true), GameLink.open(GameLink.PAGE + "?qr#"))
        assertNull(GameLink.open("https://example.com/play.html#$code"))
        assertNull(GameLink.open("https://chiral-code.github.io.example.com/tandem-app/play.html#$code"))
        assertNull(GameLink.open(code))
    }

    @Test
    fun theStoryReadsAsPlainSentences() {
        val s = Settings(slotMoves = listOf("march", "squat", "toe_taps"), slotReps = listOf(1, 2, 1), paceSec = 0)
        val said = GameStory.tell(GameSetup.from(s), moveName = ::nameOf).map { it.text }
        assertTrue(said.toString(), "Purple circle means ${nameOf("march")}, 1 rep." in said)
        assertTrue("Blue square means ${nameOf("squat")}, 2 reps." in said)
        assertTrue("When you finish one, the next comes right away." in said)
        Game.entries.forEach { game ->
            val r = Random(game.ordinal)
            repeat(40) {
                val lines = GameStory.tell(any(r).copy(game = game), moveName = ::nameOf)
                lines.forEach { l ->
                    assertTrue(l.text, l.text.endsWith(".") && l.text.first().let { it.isUpperCase() || it.isDigit() } && ".." !in l.text)
                    assertTrue(l.text, listOf("must", "should", "wrong", "fail").none { w -> Regex("\\b$w\\b", RegexOption.IGNORE_CASE).containsMatchIn(l.text) })
                }
                // Every choice someone may want to change can be reached from its words.
                val choices = lines.flatMap { it.parts }.mapNotNull { it.choice }.toSet()
                assertTrue(choices.containsAll(setOf(StoryChoice.EXERCISE, StoryChoice.VOICE, StoryChoice.PACE, StoryChoice.EXTRAS)))
            }
        }
    }

    @Test
    fun aGameBringsItsNumberOfCuesAndAnOlderOneLeavesYours() {
        val ten = GameSetup.from(Settings(cues = 10))
        assertEquals(10, ten.applyTo(Settings(cues = 25)).cues)
        assertEquals(25, ten.copy(cues = null).applyTo(Settings(cues = 25)).cues)
        assertTrue("a shorter day is still the same game", ten.matches(ten.copy(cues = 4)) && !ten.same(ten.copy(cues = 4)))
        fun said(s: GameSetup) = GameStory.tell(s, moveName = ::nameOf).map { it.text }
        assertTrue("The game is 10 cues long." in said(ten))
        assertTrue("The game is 1 cue long." in said(ten.copy(cues = 1)))
        assertTrue(said(ten.copy(cues = null)).none { "long" in it })
        // A program that allows one round holds it to what will really come.
        assertEquals(8, ProgramLimits(maxRounds = 1).apply(Settings(cues = 10)).cues)
        assertEquals(10, ProgramLimits(maxRounds = 2).apply(Settings(cues = 10)).cues)
        assertNull(ProgramLimits(maxRounds = 1).apply(Settings()).cues)
    }

    @Test
    fun pickedColorsTravelWithAGameAndTheUsualOnesLeaveYours() {
        val mine = KeyColor.swapped(KeyColor.entries, 0, KeyColor.TEAL)
        assertEquals(listOf(KeyColor.TEAL, KeyColor.PURPLE), listOf(mine.first(), mine.last()))
        assertEquals("every color once", KeyColor.entries.toSet(), mine.toSet())
        assertEquals("picked twice is no change", mine, KeyColor.swapped(mine, 6, KeyColor.TEAL))
        assertEquals("a broken list falls back", KeyColor.entries, KeyColor.arranged(List(6) { KeyColor.BLUE }))
        val made = GameSetup.from(Settings(game = Game.COLORED_SHAPES, slotColors = mine))
        val sent = GameCode.decode(GameCode.encode(DesignedGame("Mine", made)))!!.setup
        assertEquals(mine, sent.applyTo(Settings()).slotColors)
        assertTrue(GameStory.tell(sent, moveName = ::nameOf).any { it.text.startsWith("Teal circle means ") })
        // Usual colors are left out of the code, so someone who picked their own keeps them.
        val usual = GameCode.decode(GameCode.encode(DesignedGame("Usual", GameSetup.from(Settings()))))!!.setup
        assertNull(usual.colors)
        assertEquals(mine, usual.applyTo(Settings(slotColors = mine)).slotColors)
        assertTrue(!made.matches(GameSetup.from(Settings(game = Game.COLORED_SHAPES))))
    }

    @Test
    fun yourOwnMovesStayBehind() {
        val s = GameSetup.from(Settings(slotMoves = listOf("custom_4", "squat", "march", "toe_taps")))
        assertTrue(GameCode.leavesMovesBehind(s))
        assertFalse(GameCode.encode(DesignedGame("x", s)).isEmpty())
        assertEquals(listOf(SlotDefaults.moves[0], "squat", "march"), GameCode.decode(GameCode.encode(DesignedGame("x", s)))!!.setup.moves)
    }

    @Test
    fun everyExerciseInTheAppCanTravel() {
        assertEquals("no two share an id", everyMove.size, phone.size)
        everyMove.map { it.id }.chunked(20).forEach { ids ->
            val s = GameSetup.from(Settings(game = Game.COLORED_LETTERS, gameOptions = GameOptions(pairs = ids.size.coerceAtLeast(2)), slotMoves = ids + SlotDefaults.moves.drop(ids.size)))
            assertFalse(GameCode.leavesMovesBehind(s))
            val back = GameCode.decode(GameCode.encode(DesignedGame("All", s)))!!
            assertEquals(s.moves, back.setup.moves)
            assertEquals(s.moves, back.on(phone).moves)
        }
        // One this phone has never heard of becomes a gentle one, once the list can be checked.
        val newer = DesignedGame("Newer", GameSetup.from(Settings(slotMoves = listOf("db_Not_Made_Yet") + SlotDefaults.moves.drop(1))))
        assertEquals(SlotDefaults.moves[0], GameCode.decode(GameCode.encode(newer))!!.on(phone).moves[0])
    }

    private val wave = CustomMove(0, "Big wave", "Wave one arm overhead, slowly.", seated = false, effort = Effort.MEDIUM, seatedLine = "Wave from your chair.")
    private val sway = CustomMove(0, "Sway", "Lean side to side.", seated = true, effort = Effort.LOWER)

    @Test
    fun exercisesWrittenForAGameTravelWithItAndJoinYourOwn() {
        val g = DesignedGame("Mine", GameSetup.from(Settings(slotMoves = listOf("own_1", "march", "own_0") + SlotDefaults.moves.drop(3))), listOf(wave, sway))
        val back = GameCode.decode(GameCode.encode(g))!!
        assertEquals(listOf(sway, wave), back.own)
        assertEquals(listOf("Sway", "Marching in place", "Big wave"), back.setup.moves.map { (back.ownMoves[it] ?: phone[it])!!.name })
        // Not on this phone yet: both are new, and until they are added a gentle one stands in.
        assertEquals(listOf(sway, wave), back.newMoves(phone))
        assertEquals(listOf(SlotDefaults.moves[0], "march", SlotDefaults.moves[2]), back.on(phone).moves)
        // One is here already, under this phone's own id, and isn't added twice.
        val here = phone + CustomMoves.toMove(wave.copy(id = 7)).let { it.id to it }
        assertEquals(listOf(sway), back.newMoves(here))
        assertEquals("custom_7", back.on(here).moves[2])
        assertEquals("one with other words is a different one", listOf(sway, wave), back.newMoves(phone + CustomMoves.toMove(wave.copy(id = 7, line = "Other.")).let { it.id to it }))
    }

    @Test
    fun aMadeUpExerciseIsTidiedLikeOneTypedHere() {
        val json = """{"name":"x","own":[{"name":"  ","line":"a"},{"name":"${"n".repeat(90)}","line":"${"l".repeat(900)}\u0007","effort":"HUGE"},{"name":"Unused","line":"b"}],
            "setup":{"game":"COLORS","gameOptions":{"pairs":3},"moves":["own_0","own_1","own_99"],"pairHints":true,"shufflePairs":false,"repsChallenge":false,"cueVoice":"SCREEN","paceSec":4}}"""
        val g = GameCode.decode(CodeText.encode(GameCode.PREFIX, json.toByteArray()))!!
        val one = g.own.single()
        assertEquals(CustomMoves.NAME_MAX, one.name.length)
        assertEquals(CustomMoves.LINE_MAX, one.line.length)
        assertEquals(Effort.LOWER, one.effort)
        assertEquals(listOf(SlotDefaults.moves[0], "own_0", SlotDefaults.moves[2]), g.setup.moves)
    }

    // ---- The webpage: web/game-designer.html

    private val page = File("../web/game-designer.html")

    private fun groupOf(e: ExerciseEntry) = when {
        e.category == "stretching" -> "Stretches"
        e.primaryMuscles.firstOrNull() in setOf("quadriceps", "hamstrings", "glutes", "calves", "adductors", "abductors") -> "Legs and hips"
        e.primaryMuscles.firstOrNull() in setOf("abdominals", "lower back") -> "Core and back"
        else -> "Arms, chest and shoulders"
    }

    /** What the page needs to know about the app. Written here once, so the two can't drift apart unnoticed. */
    private fun facts(): JsonObject = buildJsonObject {
        put("groups", buildJsonArray { GameGroup.entries.forEach { g -> add(buildJsonObject { put("id", g.name); put("title", g.title); put("detail", g.detail) }) } })
        put("games", buildJsonArray {
            Game.entries.forEach { g -> add(buildJsonObject { put("id", g.name); put("title", g.title); put("group", g.group.name); put("detail", g.detail); put("challenge", g.challenge); put("voiceOnly", g.canBeVoiceOnly) }) }
        })
        put("moves", buildJsonArray {
            val group = entries.associate { "db_${it.id}" to groupOf(it) }
            everyMove.forEach { m ->
                add(buildJsonObject {
                    put("id", m.id); put("name", m.name); put("line", m.line); put("seated", m.seatedOption); put("effort", m.effort.word)
                    put("gentle", m.minLevel == MoveLevel.GENTLE); put("kit", m.equipment.ordinal); put("group", group[m.id] ?: "Tandem rehab set")
                })
            }
        })
        put("colors", buildJsonArray { KeyColor.entries.forEach { c -> add(buildJsonObject { put("word", c.word); put("fill", "#%06X".format(c.argb and 0xFFFFFF)); put("shade", "#%06X".format(c.shade and 0xFFFFFF)); put("pattern", c.pattern.word) }) } })
        fun words(list: List<String>) = buildJsonArray { list.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
        put("letters", words(Slots.LETTERS))
        put("shapes", words(KeyShape.entries.map { it.word }))
        put("pictures", words(KeyPicture.entries.map { it.word }))
        put("patterns", words(KeyPattern.entries.map { it.word }))
        put("start", words(SlotDefaults.moves))
    }

    @Test
    fun thePageKnowsTheSameGamesMovesAndColorsAsTheApp() {
        File("build/designer-facts.json").apply { parentFile?.mkdirs() }.writeText(facts().toString())
        if (!page.exists()) return
        val html = page.readText()
        val inPage = html.substringAfter("<script type=\"application/json\" id=\"facts\">").substringBefore("</script>")
        assertEquals("run this test, then copy build/designer-facts.json into the page", facts(), Json.parseToJsonElement(inPage).jsonObject)
    }

    @Test
    fun codesFromThePageReadInTheApp() {
        val samples = File("src/test/resources/designer-codes.json")
        // Codes the app makes, for the page's own check.
        File("build/app-codes.json").writeText(
            buildJsonArray {
                val r = Random(11)
                repeat(40) { i -> DesignedGame("App game $i", any(r)).let { g -> add(buildJsonObject { put("code", GameCode.encode(g)); put("name", g.name); put("game", g.setup.game.name); put("words", buildJsonArray { GameStory.tell(GameCode.decode(GameCode.encode(g))!!.setup, moveName = ::nameOf).forEach { add(kotlinx.serialization.json.JsonPrimitive(it.text)) } }) }) } }
            }.toString(),
        )
        if (!samples.exists()) return
        val list = Json.parseToJsonElement(samples.readText()).jsonArray
        assertTrue(list.size >= 13)
        list.map { it.jsonObject }.forEach { o ->
            val g = GameCode.decode(o.getValue("code").jsonPrimitive.content)
            assertNotNull(o.toString(), g)
            assertEquals(o.getValue("name").jsonPrimitive.content, g!!.name)
            assertEquals(o.getValue("words").jsonArray.map { it.jsonPrimitive.content }, GameStory.tell(g.setup) { g.ownMoves[it]?.name ?: nameOf(it) }.map { it.text })
            // The QR picture the page draws holds the game's link.
            val rows = o.getValue("qr").jsonArray.map { it.jsonPrimitive.content }
            o["own"]?.let { own -> assertEquals(own.jsonArray.map { it.jsonPrimitive.content }.toSet(), g.own.map { "${it.name}|${it.line}|${it.seated}|${it.effort}|${it.seatedLine}" }.toSet()) }
            val bits = BitMatrix(rows.size).apply { rows.forEachIndexed { y, row -> row.forEachIndexed { x, c -> if (c == '1') set(x, y) } } }
            val link = Decoder().decode(bits).text
            assertEquals(GameLink.forQr(o.getValue("code").jsonPrimitive.content), link)
            assertEquals(LoadedGame(g, fromQr = true), GameLink.open(link))
        }
    }
}
