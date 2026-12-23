package app.tandem.core.moves

import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.game.Game
import app.tandem.core.game.Position
import app.tandem.core.session.DayAdjuster
import app.tandem.core.session.Pace
import app.tandem.core.session.SessionPlan
import app.tandem.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelOptionsTest {

    private val gentle = LevelDefaults.forLevel(MoveLevel.GENTLE)

    @Test
    fun gentleDefaultsAreCalm() {
        assertFalse(gentle.jumping)
        assertEquals(Stance.BOTH, gentle.stance)
        assertFalse(LevelDefaults.isCustomized(MoveLevel.GENTLE, gentle))
        assertTrue(LevelDefaults.isCustomized(MoveLevel.GENTLE, gentle.copy(stance = Stance.SEATED)))
    }

    @Test
    fun paceIsOneSettingThatPlusAlwaysMakesGentler() {
        assertEquals(Pace.DEFAULT_SEC, Settings().paceSec)
        assertEquals(5, Pace.more(4))
        assertEquals(3, Pace.less(4))
        assertEquals(Pace.MAX_SEC, Pace.more(Pace.MAX_SEC))
        assertEquals(Pace.MIN_SEC, Pace.less(Pace.MIN_SEC))
        assertFalse(Pace.canAddMore(Pace.MAX_SEC))
        assertFalse(Pace.canTakeLess(Pace.MIN_SEC))
        assertEquals(0, Pace.less(1))
        assertEquals("1 second", Pace.words(1))
        assertEquals("0 seconds", Pace.words(0))
        // Switching level leaves pace alone.
        val s = Settings(paceSec = 6).withLevel(MoveLevel.EXPERT)
        assertEquals(6, s.paceSec)
    }

    @Test
    fun jumpingOffHidesJumpsAtEveryLevel() {
        val o = LevelDefaults.forLevel(MoveLevel.EXPERT).copy(jumping = false)
        assertFalse(MoveFilter.allows(RehabSet.jumpIn, MoveLevel.EXPERT, o))
        assertTrue(MoveFilter.allows(RehabSet.jumpIn, MoveLevel.EXPERT, o.copy(jumping = true)))
        assertEquals("step_in", MoveFilter.forOptions("jump_in", o))
        assertEquals("squat", MoveFilter.forOptions("squat", o))
        assertEquals("jump_in", MoveFilter.forOptions("jump_in", o.copy(jumping = true)))
    }

    @Test
    fun jumpingOnStillRespectsTheLevel() {
        // Jumps start at Beginner, so Gentle never shows them even with jumping on.
        assertFalse(MoveFilter.allows(RehabSet.jumpIn, MoveLevel.GENTLE, gentle.copy(jumping = true)))
    }

    @Test
    fun libraryScopeNarrowsTheMoves() {
        val db = Move(
            "db_x", "Calf stretch", "Stretch.", "Bodyweight", Effort.LOWER, "In a chair.",
            minLevel = MoveLevel.GENTLE, source = MoveSource.FREE_EXERCISE_DB,
        )
        val dbHarder = db.copy(id = "db_y", minLevel = MoveLevel.BEGINNER)
        val all = RehabSet.all + db + dbHarder
        val beginner = LevelDefaults.forLevel(MoveLevel.BEGINNER)
        val rehabOnly = MoveFilter.count(all, MoveLevel.BEGINNER, beginner.copy(library = LibraryScope.REHAB_ONLY))
        val plusGentle = MoveFilter.count(all, MoveLevel.BEGINNER, beginner.copy(library = LibraryScope.REHAB_PLUS_GENTLE))
        val upTo = MoveFilter.count(all, MoveLevel.BEGINNER, beginner.copy(library = LibraryScope.UP_TO_LEVEL))
        assertTrue(rehabOnly < plusGentle)
        assertTrue(plusGentle < upTo)
        assertFalse(MoveFilter.allows(db, MoveLevel.BEGINNER, beginner.copy(library = LibraryScope.REHAB_ONLY)))
    }

    @Test
    fun equipmentIsOffUnlessChosen() {
        LevelDefaults.all.values.forEach { assertEquals(Equipment.NONE, it.equipment) }
        assertEquals(Equipment.NONE, Equipment.of("body only"))
        assertEquals(Equipment.NONE, Equipment.of(null))
        assertEquals(Equipment.HOME, Equipment.of("dumbbell"))
        assertEquals(Equipment.HOME, Equipment.of("bands"))
        assertEquals(Equipment.GYM, Equipment.of("machine"))
        assertEquals(Equipment.GYM, Equipment.of("barbell"))

        val curl = ExerciseMapper.toMove(
            ExerciseEntry("Dumbbell_Bicep_Curl", "Dumbbell Bicep Curl", "beginner", "strength", equipment = "dumbbell", art = "Dumbbell_Bicep_Curl"),
        )
        val press = ExerciseMapper.toMove(
            ExerciseEntry("Leg_Press", "Leg Press", "beginner", "strength", equipment = "machine"),
        )
        assertEquals("art/Dumbbell_Bicep_Curl.webp", curl.art)
        assertEquals(null, press.art)
        assertTrue(curl.position.startsWith("Dumbbell"))

        val beginner = LevelDefaults.forLevel(MoveLevel.BEGINNER)
        assertFalse(MoveFilter.allows(curl, MoveLevel.BEGINNER, beginner))
        assertTrue(MoveFilter.allows(curl, MoveLevel.BEGINNER, beginner.copy(equipment = Equipment.HOME)))
        assertFalse(MoveFilter.allows(press, MoveLevel.BEGINNER, beginner.copy(equipment = Equipment.HOME)))
        assertTrue(MoveFilter.allows(press, MoveLevel.BEGINNER, beginner.copy(equipment = Equipment.GYM)))
        // Bodyweight moves stay in at every equipment step.
        assertTrue(MoveFilter.allows(RehabSet.all.first { it.id == "march" }, MoveLevel.BEGINNER, beginner.copy(equipment = Equipment.GYM)))
    }

    @Test
    fun legLiftBackIsGentleSeatedAndDrawn() {
        val m = RehabSet.legLiftBack
        assertTrue(m in RehabSet.all)
        assertTrue(MoveFilter.allows(m, MoveLevel.GENTLE, gentle.copy(library = LibraryScope.REHAB_ONLY)))
        assertTrue(m.seatedOption.startsWith("Seated"))
        assertEquals(Equipment.NONE, m.equipment)
    }

    @Test
    fun everyDrawingAMovePointsToIsBundled() {
        val assets = java.io.File("src/main/assets")
        // Every original rehab move has both drawings; adaptive moves may have none yet, but what they name exists.
        RehabSet.all.filter { it.category == AdaptiveSet.CATEGORY }.forEach { m ->
            listOfNotNull(m.art, m.seatedArt).forEach { assertTrue("${m.id}: $it", java.io.File(assets, it).isFile) }
        }
        RehabSet.all.filter { it.category != AdaptiveSet.CATEGORY }.forEach { m ->
            listOf(m.art, m.seatedArt).forEach { assertTrue("${m.id}: $it", it != null && java.io.File(assets, it).isFile) }
        }
        val text = java.io.File(assets, "exercises.json").readText()
        val entries = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .decodeFromString(kotlinx.serialization.builtins.ListSerializer(ExerciseEntry.serializer()), text)
        val moves = entries.map { ExerciseMapper.toMove(it) }
        val drawn = moves.mapNotNull { it.art }
        val seated = moves.mapNotNull { it.seatedArt }
        assertTrue(drawn.size > 250)
        assertTrue(seated.size > 100)
        (drawn + seated).forEach { assertTrue(it, java.io.File(assets, it).isFile) }
        // A seated drawing always comes with a main one.
        assertTrue(moves.none { it.seatedArt != null && it.art == null })
    }

    @Test
    fun handFixesReachTheBundledMoves() {
        val text = java.io.File("src/main/assets/exercises.json").readText()
        val moves = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .decodeFromString(kotlinx.serialization.builtins.ListSerializer(ExerciseEntry.serializer()), text)
            .associate { it.id to ExerciseMapper.toMove(it) }
        // Every fix names an entry that exists, so a typo can't silently do nothing.
        (ExerciseOverrides.equipment.keys + ExerciseOverrides.rewrites.keys).forEach { assertTrue(it, it in moves) }

        assertEquals(Equipment.HOME, moves.getValue("Flutter_Kicks").equipment)
        assertTrue(moves.getValue("Butt-Ups").seatedOption.contains("lift one leg"))
        moves.getValue("Trail_Running_Walking").seatedOption.let { assertTrue(it, it.startsWith("Roll or walk") && "wheelchair" in it) }
        // "Walk" never stands alone in a seated caption: it always comes as "roll or walk".
        moves.values.forEach { m ->
            val s = m.seatedOption.lowercase()
            if (Regex("\\bwalk").containsMatchIn(s)) assertTrue("${m.id}: $s", "roll or walk" in s)
        }
        assertEquals(Equipment.HOME, moves.getValue("Crunch_-_Legs_On_Exercise_Ball").equipment)
        assertEquals(Equipment.HOME, moves.getValue("Push-Ups_With_Feet_Elevated").equipment)
        assertEquals(Equipment.GYM, moves.getValue("Natural_Glute_Ham_Raise").equipment)
        assertTrue(moves.getValue("Flutter_Kicks").position.startsWith("Bench"))

        // Hidden at the default No equipment.
        val beginner = LevelDefaults.forLevel(MoveLevel.BEGINNER)
        assertFalse(MoveFilter.allows(moves.getValue("Flutter_Kicks"), MoveLevel.BEGINNER, beginner))

        val boxing = moves.getValue("Shadow_Boxing")
        assertEquals("Shadow Boxing, slow and seated", boxing.name)
        assertEquals(Effort.LOWER, boxing.effort)
        assertTrue(boxing.instructions.none { it.contains("footwork", ignoreCase = true) || it.contains("calori", ignoreCase = true) })
        assertEquals(Equipment.NONE, boxing.equipment)
    }

    @Test
    fun aFoggyDayNeverSpeedsUpACustomPace() {
        listOf(2, 4, 8).forEach { pace ->
            val usual = SessionPlan(Game.COLORED_SHAPES, repsChallenge = false, pauseBetweenCuesSec = pace)
            listOf(null to null, Energy.SOME to Fog.A_BIT, Energy.LOW to Fog.FOGGY, Energy.GOOD to Fog.CLEAR).forEach { (e, f) ->
                val today = DayAdjuster.adjust(usual, e, f).plan
                assertTrue("pace $pace with $e/$f", today.pauseBetweenCuesSec >= pace)
            }
        }
    }

    @Test
    fun switchingLevelFollowsItsOptions() {
        val s = Settings(slotMoves = listOf("jump_in", "jump_out", "squat", "march"))
        val seatedNoJumps = LevelDefaults.forLevel(MoveLevel.BEGINNER).copy(stance = Stance.SEATED, jumping = false)
        val next = s.withOptions(MoveLevel.BEGINNER, seatedNoJumps).withLevel(MoveLevel.BEGINNER)
        assertEquals(MoveLevel.BEGINNER, next.moveLevel)
        assertEquals(Position.SEATED, next.position)
        assertEquals(listOf("step_in", "step_out", "squat", "march"), next.slotMoves)
        assertEquals(seatedNoJumps, next.options)
        // Other levels keep their own choices.
        assertEquals(LevelDefaults.forLevel(MoveLevel.EXPERT), next.levelOptions[MoveLevel.EXPERT])
    }

    @Test
    fun editingAnotherLevelLeavesTheCurrentOneAlone() {
        val s = Settings()
        val next = s.withOptions(MoveLevel.EXPERT, LevelDefaults.forLevel(MoveLevel.EXPERT).copy(stance = Stance.SEATED))
        assertEquals(MoveLevel.GENTLE, next.moveLevel)
        assertEquals(s.options, next.options)
        assertEquals(Position.ON_THE_MOVE, next.position)
        assertEquals(Stance.SEATED, next.levelOptions.getValue(MoveLevel.EXPERT).stance)
    }
}
