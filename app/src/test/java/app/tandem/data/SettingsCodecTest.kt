package app.tandem.data

import app.tandem.core.game.Game
import app.tandem.core.game.GameOptions
import app.tandem.core.game.Position
import app.tandem.core.moves.MoveFit
import app.tandem.core.moves.MoveAbility
import app.tandem.core.moves.LevelOptions
import app.tandem.core.moves.LibraryScope
import app.tandem.core.moves.MoveLevel
import app.tandem.core.moves.Stance
import app.tandem.core.session.Pace
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsCodecTest {

    private val custom = Settings(
        onboarded = true,
        theme = ThemeChoice.CUSTOM,
        customAccent = Accent.PEACH,
        font = FontChoice.ATKINSON,
        textSize = TextSize.LARGE,
        chime = true,
        moveLevel = MoveLevel.BEGINNER,
        game = Game.GAME_ROOM,
        gameOptions = GameOptions(pairs = 4, spots = listOf("Window", "Door")),
        slotMoves = List(20) { listOf("squat", "march", "toe_taps", "side_steps")[it % 4] },
        cueVoice = CueVoice.VOICE_ONLY,
        position = Position.SEATED,
        paceSec = 7,
        name = "Sam",
        pronouns = "they/them",
        homeCompanion = Companion.SPROUT,
        levelOptions = Settings().levelOptions + (MoveLevel.BEGINNER to LevelOptions(Stance.SEATED, false, LibraryScope.REHAB_ONLY)),
    )

    @Test
    fun everySettingRoundTrips() {
        assertEquals(Settings(), SettingsCodec.decode(SettingsCodec.encode(Settings())))
        // Level options live in their own table, so the text leaves them out.
        assertEquals(custom.copy(levelOptions = Settings().levelOptions), SettingsCodec.decode(SettingsCodec.encode(custom)))
        assertEquals(false, "levelOptions" in SettingsCodec.encode(custom))
    }

    @Test
    fun levelOptionsRoundTripThroughTheirRows() {
        val rows = LevelOptionsRows.toRows(1L, custom.levelOptions)
        assertEquals(custom.levelOptions, LevelOptionsRows.fromRows(rows))
        // A level with no row, or with a name from a later version, uses its defaults.
        val partial = rows.filter { it.level == "BEGINNER" }.map { it.copy(stance = "FLOATING") }
        val back = LevelOptionsRows.fromRows(partial)
        assertEquals(Settings().levelOptions[MoveLevel.GENTLE], back[MoveLevel.GENTLE])
        assertEquals(Stance.ON_THE_MOVE, back.getValue(MoveLevel.BEGINNER).stance)
        assertEquals(LibraryScope.REHAB_ONLY, back.getValue(MoveLevel.BEGINNER).library)
        assertEquals(setOf(MoveLevel.BEGINNER), LevelOptionsRows.changed(Settings().levelOptions, custom.levelOptions).keys)
    }

    @Test
    fun levelOptionsFromAnOlderSettingsTextAreFound() {
        val old = "{\"onboarded\":true,\"levelOptions\":{\"BEGINNER\":{\"stance\":\"SEATED\",\"jumping\":false,\"library\":\"REHAB_ONLY\"}}}"
        val found = SettingsCodec.oldLevelOptions(old)!!
        assertEquals(LevelOptions(Stance.SEATED, false, LibraryScope.REHAB_ONLY), found[MoveLevel.BEGINNER])
        assertEquals(null, SettingsCodec.oldLevelOptions(SettingsCodec.encode(custom)))
        assertEquals(null, SettingsCodec.oldLevelOptions("not json"))
    }

    @Test
    fun brokenOrUnknownValuesFallBackToDefaults() {
        val text = SettingsCodec.encode(custom)
            .replace("\"ATKINSON\"", "\"A_FONT_FROM_LATER\"")
            .replace("\"paceSec\":7", "\"paceSec\":99")
        val back = SettingsCodec.decode(text)
        assertEquals(Settings().font, back.font)
        assertEquals(Pace.MAX_SEC, back.paceSec)
        assertEquals("Sam", back.name)
        assertEquals(Settings(), SettingsCodec.decode("not json"))
        assertEquals(Settings(onboarded = true), SettingsCodec.decode("{\"onboarded\":true,\"somethingNew\":[1,2]}"))
    }

    @Test
    fun outOfRangeGameNumbersAreKeptInRange() {
        val text = SettingsCodec.encode(custom).replace("\"pairs\":4", "\"pairs\":99")
        assertEquals(20, SettingsCodec.decode(text).gameOptions.pairs)
        val short = SettingsCodec.encode(custom.copy(slotMoves = listOf("squat")))
        assertEquals(listOf("squat", "side_steps", "heel_raises", "toe_taps"), SettingsCodec.decode(short).slotMoves.take(4))
    }

    @Test
    fun keysAddedSinceTheseWereSavedGetMovesThatSuitThePerson() {
        for (way in listOf(MoveAbility.WHEELCHAIR, MoveAbility.CHAIR)) {
            val start = MoveFit.startingMoves(setOf(way))
            // Saved when there were four keys.
            val old = SettingsCodec.encode(Settings(moveAbilities = setOf(way), slotMoves = listOf("squat") + start.drop(1).take(3), slotReps = listOf(5, 1, 1, 1)))
            val now = SettingsCodec.decode(old)
            assertEquals(listOf("squat") + start.drop(1), now.slotMoves)
            assertEquals(20, now.slotReps.size)
            assertEquals(5, now.slotReps.first())
        }
    }

    @Test
    fun openDyslexicTopsOutAtLarge() {
        assertEquals(TextSize.LARGE, TextSize.forFont(FontChoice.OPEN_DYSLEXIC, TextSize.EXTRA_LARGE))
        assertEquals(TextSize.SMALL, TextSize.forFont(FontChoice.OPEN_DYSLEXIC, TextSize.SMALL))
        assertEquals(TextSize.EXTRA_LARGE, TextSize.forFont(FontChoice.ATKINSON, TextSize.EXTRA_LARGE))
    }

    @Test
    fun aCharacterFromAnEarlierDefaultIsNotAChoice() {
        val old = SettingsCodec.encode(Settings()).replace("{\"onboarded\"", "{\"companion\":\"PUP\",\"onboarded\"")
        assertEquals(Companion.NONE, SettingsCodec.decode(old).homeCompanion)
        assertEquals(Companion.SPROUT, SettingsCodec.decode(SettingsCodec.encode(Settings(homeCompanion = Companion.SPROUT))).homeCompanion)
    }
}
