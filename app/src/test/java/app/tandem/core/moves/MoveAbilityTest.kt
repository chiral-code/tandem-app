package app.tandem.core.moves

import app.tandem.core.game.Position
import app.tandem.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveAbilityTest {

    private val ways = listOf(MoveAbility.STANDING, MoveAbility.CHAIR, MoveAbility.WHEELCHAIR)
    private val limits = listOf(MoveAbility.LIMITED_ARMS, MoveAbility.ONE_SIDE)

    /** Every way on its own and with any mix of limits, plus limits on their own. */
    private fun answers(): List<Set<MoveAbility>> {
        val limitSets = listOf(emptySet(), setOf(limits[0]), setOf(limits[1]), limits.toSet())
        val waySets = ways.map { setOf(it) } + listOf(ways.toSet(), setOf(MoveAbility.CHAIR, MoveAbility.WHEELCHAIR), emptySet())
        return waySets.flatMap { w -> limitSets.map { w + it } }.filter { it.isNotEmpty() }
    }

    @Test
    fun everyAnswerHasAtLeastThreeTandemMoves() {
        answers().forEach { a ->
            val fitting = RehabSet.all.filter { !it.jumping && MoveFit.fits(it, a) }
            assertTrue("$a has ${fitting.size} moves", fitting.size >= 3)
        }
    }

    @Test
    fun startingMovesFillEveryKeyWithFittingMovesAndTheFirstFourDiffer() {
        val byId = RehabSet.all.associateBy { it.id }
        answers().forEach { a ->
            val start = MoveFit.startingMoves(a)
            assertEquals(20, start.size)
            assertEquals("$a: $start", 4, start.take(4).toSet().size)
            start.forEach { id ->
                val m = byId.getValue(id)
                assertFalse(m.jumping)
                assertTrue("$id should fit $a", MoveFit.fits(m, a))
            }
        }
    }

    @Test
    fun wheelchairStartsWithReachesAndPushes() {
        val start = MoveFit.startingMoves(setOf(MoveAbility.WHEELCHAIR))
        assertTrue("reach_left" in start)
        assertTrue("march" !in start)
    }

    @Test
    fun everyAdaptiveMoveHasASeatedOptionAndRollOrWalkWording() {
        AdaptiveSet.all.forEach { m ->
            assertTrue(m.seatedOption.isNotBlank())
            val text = (m.line + " " + m.seatedOption).lowercase()
            if (" walk" in text) assertTrue("${m.id} says walk without roll", "roll" in text)
        }
    }

    @Test
    fun pickMyselfStandsAlone() {
        val a = MoveFit.toggle(setOf(MoveAbility.CHAIR, MoveAbility.ONE_SIDE), MoveAbility.PICK_MYSELF)
        assertEquals(setOf(MoveAbility.PICK_MYSELF), a)
        assertEquals(setOf(MoveAbility.STANDING), MoveFit.toggle(a, MoveAbility.STANDING))
        assertEquals(emptySet<MoveAbility>(), MoveFit.toggle(setOf(MoveAbility.STANDING), MoveAbility.STANDING))
    }

    @Test
    fun pickMyselfAndNoAnswerShowEverything() {
        assertFalse(MoveFit.active(emptySet()))
        assertFalse(MoveFit.active(setOf(MoveAbility.PICK_MYSELF)))
        RehabSet.all.forEach { assertTrue(MoveFit.fits(it, setOf(MoveAbility.PICK_MYSELF))) }
        assertEquals(SlotDefaults.moves, MoveFit.startingMoves(emptySet()))
    }

    @Test
    fun limitsMustAllHoldWaysAnyOne() {
        val jump = RehabSet.all.first { it.id == "jump_in" }
        assertFalse(MoveFit.fits(jump, setOf(MoveAbility.CHAIR)))
        assertTrue(MoveFit.fits(jump, setOf(MoveAbility.CHAIR, MoveAbility.STANDING)))
        val reaches = RehabSet.all.first { it.id == "arm_reaches" }
        assertFalse(MoveFit.fits(reaches, setOf(MoveAbility.CHAIR, MoveAbility.LIMITED_ARMS)))
    }

    @Test
    fun chairOnlyStartsSeatedAndKeepsItAcrossLevels() {
        assertEquals(Position.SEATED, MoveFit.position(setOf(MoveAbility.CHAIR, MoveAbility.ONE_SIDE)))
        assertEquals(Position.ON_THE_MOVE, MoveFit.position(setOf(MoveAbility.WHEELCHAIR)))
        assertNull(MoveFit.position(setOf(MoveAbility.LIMITED_ARMS)))
        val s = Settings().withAbilities(setOf(MoveAbility.CHAIR)).withLevel(MoveLevel.BEGINNER)
        assertEquals(Position.SEATED, s.position)
    }

    @Test
    fun changingAnswerKeepsKeysSomeonePicked() {
        val fresh = Settings().withAbilities(setOf(MoveAbility.WHEELCHAIR))
        assertEquals(MoveFit.startingMoves(setOf(MoveAbility.WHEELCHAIR)), fresh.slotMoves)
        val picked = fresh.copy(slotMoves = listOf("squat", "march", "heel_raises", "toe_taps"))
        assertEquals(picked.slotMoves, picked.withAbilities(setOf(MoveAbility.CHAIR)).slotMoves)
    }

    @Test
    fun importedLegMovesSuitLimitedArms() {
        val e = ExerciseEntry("Bodyweight_Squat", "Bodyweight Squat", "beginner", "strength", primaryMuscles = listOf("quadriceps"))
        assertTrue(MoveAbility.LIMITED_ARMS in ExerciseMapper.toMove(e).suits)
        val curl = e.copy(primaryMuscles = listOf("biceps"), equipment = "dumbbell")
        assertEquals(setOf(MoveAbility.STANDING), ExerciseMapper.toMove(curl).suits)
    }

    @Test
    fun theMovesPageSaysWhatItShowsInOneSentence() {
        fun words(l: MoveLevel, o: LevelOptions = LevelDefaults.forLevel(l)) = MoveFilter.inWords(l, o)
        assertEquals("Showing gentle moves with no jumping and no equipment, from the Tandem rehab set and gentle extras.", words(MoveLevel.GENTLE))
        assertEquals("Showing moves up to expert level, with no equipment, from the whole library.", words(MoveLevel.EXPERT))
        assertEquals(
            "Showing moves up to beginner level, with no jumping and some home equipment, from the Tandem rehab set.",
            words(MoveLevel.BEGINNER, LevelDefaults.forLevel(MoveLevel.BEGINNER).copy(equipment = Equipment.HOME, library = LibraryScope.REHAB_ONLY)),
        )
    }
}
