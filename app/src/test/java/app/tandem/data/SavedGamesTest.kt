package app.tandem.data

import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.game.CueLook
import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.PairKind
import app.tandem.core.session.DayAdjuster
import app.tandem.data.db.SavedGameDao
import app.tandem.data.db.SavedGameEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A stand-in for the Room table, kept in memory. */
private class FakeSavedGameDao : SavedGameDao {
    val rows = MutableStateFlow<List<SavedGameEntity>>(emptyList())
    private var nextId = 1L
    private fun of(p: Long) = rows.value.filter { it.profileId == p }.sortedWith(compareBy({ it.created }, { it.id }))
    override fun observe(profileId: Long): Flow<List<SavedGameEntity>> = rows.map { of(profileId) }
    override suspend fun all(profileId: Long) = of(profileId)
    override suspend fun get(profileId: Long, id: Long) = of(profileId).firstOrNull { it.id == id }
    override suspend fun insert(row: SavedGameEntity): Long {
        val r = row.copy(id = nextId++)
        rows.value = rows.value + r
        return r.id
    }
    override suspend fun update(row: SavedGameEntity) { rows.value = rows.value.map { if (it.id == row.id) row else it } }
    override suspend fun delete(profileId: Long, id: Long) { rows.value = rows.value.filterNot { it.profileId == profileId && it.id == id } }
}

class SavedGamesTest {

    private var clock = 1_000L
    private val dao = FakeSavedGameDao()
    private val store = SavedGames(dao, profileId = 1L, now = { clock })

    private val settings = Settings(
        game = Game.REMEMBER_PAIR,
        gameOptions = GameOptions(pairs = 2, pairKind = PairKind.COLOR_SHAPE),
        slotMoves = listOf("squat", "march", "toe_taps", "side_steps"),
        pairHints = false,
        shufflePairs = true,
        repsChallenge = true,
        cueVoice = CueVoice.SCREEN_AND_VOICE,
        paceSec = 5,
    )

    @Test
    fun setupRoundTripsAsText() {
        val setup = GameSetup.from(settings)
        assertEquals(setup, GameSetupCodec.decode(GameSetupCodec.encode(setup)))
        assertNull(GameSetupCodec.decode("not a setup"))
        // Out-of-range numbers from a damaged or newer save are kept in range.
        val odd = GameSetupCodec.encode(setup).replace("\"paceSec\":5", "\"paceSec\":40").replace("\"pairs\":2", "\"pairs\":9")
        val back = GameSetupCodec.decode(odd)!!
        assertEquals(8, back.paceSec)
        // This game goes by color, so it stops at six.
        assertEquals(6, back.pairs)
        assertEquals(6, back.moves.size)
    }

    @Test
    fun gamesSavedBeforeJustColorStillOpenWithTheirShapes() {
        val now = GameSetup.from(settings.copy(cueLook = CueLook.JUST_COLOR, game = Game.ONE_BACK))
        assertEquals(CueLook.JUST_COLOR, GameSetupCodec.decode(GameSetupCodec.encode(now))!!.cueLook)
        // A save from before has no such line at all.
        val old = GameSetupCodec.encode(now).replace(Regex(",\"cueLook\":\"[A-Z_]+\""), "")
        assertFalse(old.contains("cueLook"))
        assertEquals(CueLook.COLOR_AND_SHAPE, GameSetupCodec.decode(old)!!.cueLook)
    }

    @Test
    fun repsAreSavedWithTheGameAndOlderSavesHaveOneEach() {
        val s = settings.copy(gameOptions = settings.gameOptions.copy(pairs = 2), slotReps = listOf(10, 5, 3, 2))
        val setup = GameSetup.from(s)
        assertEquals(listOf(10, 5), GameSetupCodec.decode(GameSetupCodec.encode(setup))!!.reps)
        // Keys beyond the pairs in play keep the reps they had.
        assertEquals(listOf(10, 5, 7, 7), setup.applyTo(Settings(slotReps = listOf(7, 7, 7, 7))).slotReps.take(4))
        val old = GameSetupCodec.encode(setup).replace(Regex(",\"reps\":\\[[0-9,]*]"), "")
        assertFalse(old.contains("\"reps\""))
        val back = GameSetupCodec.decode(old)!!
        assertEquals(listOf(1, 1), back.applyTo(Settings()).slotReps.take(2))
        // An old save and the same game with one rep each are the same game.
        assertTrue(back.matches(setup.copy(reps = listOf(1, 1))))
        assertFalse(back.matches(setup))
    }

    @Test
    fun theLookOnlyMattersWhereItChangesTheGame() {
        val shapes = settings.copy(game = Game.COLORED_SHAPES)
        assertTrue(GameSetup.from(shapes).matches(GameSetup.from(shapes.copy(cueLook = CueLook.JUST_COLOR))))
        val back = settings.copy(game = Game.ONE_BACK)
        assertFalse(GameSetup.from(back).matches(GameSetup.from(back.copy(cueLook = CueLook.JUST_COLOR))))
    }

    @Test
    fun theSetupNeverHoldsTheCheckIn() {
        val text = GameSetupCodec.encode(GameSetup.from(settings)).lowercase()
        listOf("energy", "fog", "feeling", "checkin").forEach { assertFalse(it, it in text) }
    }

    @Test
    fun matchesAnExistingSavedGame() = runBlocking<Unit> {
        store.save("Pairs practice", GameSetup.from(settings))
        assertNotNull(store.matching(GameSetup.from(settings)))
        // Options that don't change this game, and moves on keys not in play, don't matter.
        val same = settings.copy(gameOptions = settings.gameOptions.copy(flipEvery = 4, sequenceLength = 3), slotMoves = listOf("squat", "march", "heel_raises", "heel_raises"))
        assertNotNull(store.matching(GameSetup.from(same)))
        assertFalse(shouldAskToSave(same, store.all()))
        // Anything that plays differently is a new game.
        assertNull(store.matching(GameSetup.from(settings.copy(paceSec = 6))))
        assertNull(store.matching(GameSetup.from(settings.copy(gameOptions = settings.gameOptions.copy(pairKind = PairKind.COLOR_LETTER)))))
        assertNull(store.matching(GameSetup.from(settings.copy(slotMoves = listOf("march", "squat", "toe_taps", "side_steps")))))
        assertTrue(shouldAskToSave(settings.copy(paceSec = 6), store.all()))
        assertFalse(shouldAskToSave(settings.copy(paceSec = 6, askToSaveGames = false), store.all()))
    }

    @Test
    fun saveRenameAndDelete() = runBlocking<Unit> {
        val id = store.save("  Morning   pairs ", GameSetup.from(settings))
        val other = store.save("", GameSetup.from(settings.copy(game = Game.COLORED_SHAPES, gameOptions = GameOptions(pairs = 3))))
        var games = store.games.first()
        assertEquals(listOf("Morning pairs", "Colored Shapes, 3 pairs"), games.map { it.name })

        clock = 2_000L
        store.rename(id, "x".repeat(60))
        games = store.games.first()
        assertEquals(SavedGames.NAME_MAX, games.first { it.id == id }.name.length)
        assertEquals(2_000L, games.first { it.id == id }.updatedMillis)
        assertEquals(1_000L, games.first { it.id == id }.createdMillis)
        store.rename(id, "   ")
        assertEquals("Remember the Pair, 2 pairs", store.all().first { it.id == id }.name)

        store.delete(id)
        assertEquals(listOf(other), store.all().map { it.id })
        store.delete(id) // deleting twice is harmless
        assertEquals(1, store.all().size)
    }

    @Test
    fun loadingASavedGameBringsBackEveryPart() {
        val setup = GameSetup.from(settings)
        val loaded = setup.applyTo(Settings())
        assertEquals(setup, GameSetup.from(loaded))
        assertEquals(listOf("squat", "march"), loaded.slotMoves.take(2))
        assertEquals(20, loaded.slotMoves.size)
    }

    @Test
    fun loadingASavedGameOnAFoggyDayStillSlowsIt() {
        val loaded = GameSetup.from(settings).applyTo(Settings())
        val usual = loaded.usualPlan()
        val foggy = DayAdjuster.adjust(usual, Energy.SOME, Fog.FOGGY).plan
        assertTrue(foggy.pauseBetweenCuesSec > usual.pauseBetweenCuesSec)
        assertFalse(foggy.repsChallenge)
        assertTrue(foggy.pairs <= usual.pairs)
        // Never sped up, whatever the day.
        listOf(null, Energy.GOOD).forEach { e ->
            listOf(null, Fog.CLEAR).forEach { f ->
                val p = DayAdjuster.adjust(usual, e, f).plan
                assertTrue(p.pauseBetweenCuesSec >= usual.pauseBetweenCuesSec)
                assertTrue(p.pairs <= usual.pairs)
            }
        }
    }

    @Test
    fun aLongNameIsNeverCutThroughAnEmoji() {
        val setup = GameSetup.from(Settings())
        val name = "a".repeat(39) + "\uD83D\uDE42 more"
        assertEquals("an emoji is one letter, so it is the 40th", "a".repeat(39) + "\uD83D\uDE42", SavedGames.cleanName(name, setup))
        assertEquals("a".repeat(40), SavedGames.cleanName("a".repeat(40) + "\uD83D\uDE42", setup))
        assertEquals("a".repeat(38) + "\uD83D\uDE42", SavedGames.cleanName("a".repeat(38) + "\uD83D\uDE42 more", setup))
        assertEquals(SavedGames.NAME_MAX, SavedGames.cleanName("b".repeat(200), setup).length)
    }
}
