package app.tandem.core.program

import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Position
import app.tandem.core.session.CuesMove
import app.tandem.core.session.DayAdjuster
import app.tandem.core.session.Suggestion
import app.tandem.data.GameSetup
import app.tandem.data.GentleSteps
import app.tandem.data.Settings
import app.tandem.data.allowed
import app.tandem.data.apply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ProgramLimitsTest {

    private fun <T> Random.maybe(pick: () -> T): T? = if (nextBoolean()) pick() else null

    private fun anyLimits(r: Random) = ProgramLimits(
        games = r.maybe { Game.entries.shuffled(r).take(1 + r.nextInt(6)).toSet() },
        moves = r.maybe { ProgramLimits.SHARED_MOVES.shuffled(r).take(1 + r.nextInt(6)).toSet() },
        seatedOnly = r.nextBoolean(),
        maxPairs = r.maybe { r.nextInt(2, 5) },
        maxList = r.maybe { r.nextInt(3, 8) },
        maxBack = r.maybe { r.nextInt(1, 3) },
        minPaceSec = r.maybe { r.nextInt(1, 9) },
        minBeatSec = r.maybe { r.nextInt(2, 9) },
        maxReps = r.maybe { r.nextInt(1, 16) },
        repsChallenge = r.nextBoolean(),
        minRestSec = r.maybe { r.nextInt(60, 301) },
        maxRounds = r.maybe { r.nextInt(1, 6) },
        maxRoundSec = r.maybe { r.nextInt(20, 121) },
        maxSessionMin = r.maybe { r.nextInt(5, 61) },
        heartCeiling = r.maybe { r.nextInt(70, 181) },
    ).sane()

    private fun anySettings(r: Random) = Settings(
        game = Game.entries.random(r),
        gameOptions = GameOptions(
            pairs = r.nextInt(2, 5), sequenceLength = r.nextInt(2, 8), recallLength = r.nextInt(3, 8), back = r.nextInt(1, 3),
        ),
        slotMoves = List(4) { (ProgramLimits.SHARED_MOVES + "custom_7" + "Pushups").random(r) },
        slotReps = List(4) { r.nextInt(1, 16) },
        paceSec = r.nextInt(0, 9),
        cuesMove = CuesMove.entries.random(r),
        beatSec = r.nextInt(2, 9),
        roundSec = r.nextInt(20, 121),
        repsChallenge = r.nextBoolean(),
        position = Position.entries.random(r),
        heartCeiling = r.maybe { r.nextInt(70, 181) },
    )

    private fun assertInside(l: ProgramLimits, s: Settings) {
        assertTrue(l.allows(s.game))
        assertTrue(s.slotMoves.all(l::allowsMove))
        l.maxPairs?.let { assertTrue(s.gameOptions.pairs <= it) }
        l.maxList?.let { assertTrue(s.gameOptions.sequenceLength <= it && s.gameOptions.recallLength <= it) }
        l.maxBack?.let { assertTrue(s.gameOptions.back <= it) }
        l.minPaceSec?.let { assertTrue(s.paceSec >= it) }
        l.minBeatSec?.let { assertTrue(s.beatSec >= it) }
        l.maxReps?.let { m -> assertTrue(s.slotReps.all { it <= m }) }
        l.maxRoundSec?.let { assertTrue(s.roundSec <= it) }
        if (!l.repsChallenge) assertFalse(s.repsChallenge)
        if (l.seatedOnly) assertEquals(Position.SEATED, s.position)
    }

    @Test
    fun nothingGetsPastALimitWhateverTheSettingsTheDayOrTheSavedGame() {
        val r = Random(4)
        repeat(6_000) {
            val l = anyLimits(r)
            val s = l.apply(anySettings(r))
            assertInside(l, s)
            assertEquals("already inside, so nothing changes", s, l.apply(s))

            // A saved game made before the program still can't go past it.
            val saved = GameSetup.from(anySettings(r))
            val loaded = l.apply(saved.applyTo(s))
            assertInside(l, loaded)

            val usual = l.limit(loaded.usualPlan())
            for (e in listOf(null) + Energy.entries) for (f in listOf(null) + Fog.entries) {
                val day = l.limit(DayAdjuster.adjust(usual, e, f))
                val p = day.plan
                assertTrue(l.allows(p.game))
                l.maxRounds?.let { assertTrue(p.rounds <= it) }
                l.heartCeiling?.let { assertTrue(p.heartCeiling!! <= it) }
                if (l.minRestSec != null || p.minRestSec > 60) assertTrue("never cut short", p.restLongerOnPurpose)
                l.minRestSec?.let { assertTrue(p.minRestSec >= it) }
                l.maxPairs?.let { assertTrue(p.pairs <= it) }
                l.maxList?.let { assertTrue(p.listLength <= it) }
                l.maxRoundSec?.let { if (p.onABeat) assertTrue(p.roundSec <= it) }
                l.minBeatSec?.let { b -> p.beatSec?.let { assertTrue(it >= b) } }
                l.minPaceSec?.let { assertTrue(p.pauseBetweenCuesSec >= it) }
                assertEquals(l.maxSessionMin, p.maxMinutes)
                if (!l.repsChallenge) assertFalse(p.repsChallenge || day.offerMoreChallenge)
                day.lighterGame?.let { assertTrue(l.allows(it)) }
            }
        }
    }

    @Test
    fun goingEasierIsAlwaysAllowed() {
        val l = ProgramLimits(maxPairs = 3, maxList = 4, minPaceSec = 4, maxReps = 5, maxRoundSec = 60, minBeatSec = 4)
        val gentler = Settings(gameOptions = GameOptions(pairs = 2, sequenceLength = 2), paceSec = 8, beatSec = 8, roundSec = 20, position = Position.SEATED)
        assertEquals(gentler, l.apply(gentler))
    }

    @Test
    fun noProgramChangesNothing() {
        val r = Random(9)
        repeat(200) { anySettings(r).let { assertEquals(it, ProgramLimits.NONE.apply(it)) } }
        assertTrue(ProgramLimits.NONE.inWords().isEmpty())
    }

    @Test
    fun ideasStayInsideTheProgram() {
        val s = Settings(game = Game.SEQUENCE, gameOptions = GameOptions(sequenceLength = 3))
        val up = GentleSteps.suggest(s, up = true)!!
        assertEquals(up, ProgramLimits(maxList = 4).allowed(up, s))
        assertEquals(Suggestion.None, ProgramLimits(maxList = 3).allowed(up, s))
        val down = GentleSteps.suggest(s, up = false)!!
        assertEquals("easier is always fine", down, ProgramLimits(maxList = 3).allowed(down, s))
        val only = ProgramLimits(games = setOf(Game.COLORS), repsChallenge = false)
        assertEquals(Suggestion.None, only.allowed(Suggestion.TryNewGame(Game.PICTURES), s))
        assertEquals(Suggestion.None, only.allowed(Suggestion.TryRepsChallenge, s))
        assertEquals(Suggestion.RepsOff, only.allowed(Suggestion.RepsOff, s))
    }

    @Test
    fun wordsCoverEveryLimit() {
        val all = ProgramLimits(
            setOf(Game.COLORS), setOf("squat"), true, 2, 3, 1, 5, 5, 4, false, 90, 3, 40, 20, 3, 110,
        )
        assertEquals(16, all.inWords().size)
        assertTrue("At least 90 seconds of rest between rounds" in all.inWords())
        // Never tells anyone they missed something.
        assertTrue(all.inWords().none { it.contains("missed") || it.contains("must") })
    }
}

class ProgramCodeTest {

    private val program = ProgramLimits(games = setOf(Game.COLORS, Game.SEQUENCE), moves = setOf("squat", "march"), seatedOnly = true, maxPairs = 3, minPaceSec = 5, heartCeiling = 110)

    @Test
    fun aCodeReadsBackExactly() {
        for (l in listOf(ProgramLimits.NONE, program, ProgramLimits(repsChallenge = false, maxRounds = 2))) {
            assertEquals(l.sane(), ProgramCode.decode(ProgramCode.encode(l)))
        }
    }

    @Test
    fun spacesCaseAndLookAlikesDoNotMatter() {
        val code = ProgramCode.encode(program)
        assertEquals(program.sane(), ProgramCode.decode("  " + code.lowercase().replace("-", " ") + "\n"))
        assertEquals(program.sane(), ProgramCode.decode(code.removePrefix("TANDEM1-").replace('0', 'o').replace('1', 'l').let { "tandem1 $it" }))
    }

    @Test
    fun aMistypedLetterIsAlwaysCaught() {
        val code = ProgramCode.encode(program)
        val r = Random(2)
        val letters = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        repeat(3_000) {
            val i = r.nextInt("TANDEM1-".length, code.length - 1)
            if (code[i] == '-') return@repeat
            val other = letters.filter { it != code[i] }.random(r)
            assertNull(ProgramCode.decode(code.substring(0, i) + other + code.substring(i + 1)))
        }
        assertNull(ProgramCode.decode(code.dropLast(6)))
    }

    @Test
    fun nonsenseIsTurnedAway() {
        for (t in listOf("", "hello", "TANDEM1", "TANDEM1-0000", "https://example.com", "TANDEM2-ABCD", "TANDEM1-" + "Z".repeat(9_000))) {
            assertNull(t, ProgramCode.decode(t))
        }
    }

    @Test
    fun aCodeFitsInAQrPictureAndHoldsNothingPersonal() {
        val full = ProgramLimits(
            Game.entries.drop(1).toSet(), ProgramLimits.SHARED_MOVES.toSet(), true, 2, 3, 1, 5, 5, 4, false, 90, 3, 40, 20, 3, 110,
        )
        val code = ProgramCode.encode(full)
        assertTrue("${code.length}", code.length < 1_800)
        assertTrue(code.all { it in "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-" })
    }

    @Test
    fun impossibleNumbersArePulledIntoRange() {
        val s = ProgramLimits(maxPairs = 99, minPaceSec = -4, minRestSec = 9_999, games = emptySet(), moves = setOf("custom_3")).sane()
        assertEquals(20, s.maxPairs)
        assertEquals(1, s.minPaceSec)
        assertEquals(300, s.minRestSec)
        assertNull(s.games)
        assertNull("someone's own move means nothing on another phone", s.moves)
    }
}

class PinTest {

    @Test
    fun aPinIsKeptOnlyAsASaltedHash() {
        val a = Pin.hash("482913", rounds = 1_000)
        val b = Pin.hash("482913", rounds = 1_000)
        assertFalse("a new salt each time", a.hash.contentEquals(b.hash))
        assertTrue(Pin.matches("482913", a))
        assertFalse(Pin.matches("482914", a))
        assertFalse(Pin.matches("", a))
        assertEquals(32, a.hash.size)
        assertNotEquals("482913", String(a.hash))
        assertTrue(Pin.ROUNDS >= 210_000)
    }

    @Test
    fun onlyFourToEightDigits() {
        assertTrue(listOf("0000", "12345678").all(Pin::isValid))
        assertFalse(listOf("123", "123456789", "12a4", "", "١٢٣٤").any(Pin::isValid))
    }

    @Test
    fun wrongTriesWaitLongerEachTimeAndNeverForever() {
        var t = PinTries()
        repeat(4) { t = t.afterWrong(1_000); assertEquals(0, t.waitSeconds(1_000)) }
        val waits = (1..8).map { t = t.afterWrong(1_000); t.waitSeconds(1_000) }
        assertEquals(listOf(30, 60, 120, 240, 480, 900, 900, 900), waits)
        assertEquals(0, t.waitSeconds(1_000 + 900_000))
        assertEquals("a clock moved back", 900, t.waitSeconds(-10_000_000))
        repeat(100) { t = t.afterWrong(1_000) }
        assertEquals(900, t.waitSeconds(1_000))
    }
}
