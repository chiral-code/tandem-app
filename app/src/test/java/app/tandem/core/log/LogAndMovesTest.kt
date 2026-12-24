package app.tandem.core.log

import app.tandem.core.checkin.CheckIn
import app.tandem.core.checkin.Energy
import app.tandem.core.checkin.Fog
import app.tandem.core.moves.Effort
import app.tandem.core.moves.SlotDefaults
import app.tandem.core.moves.ExerciseEntry
import app.tandem.core.moves.ExerciseMapper
import app.tandem.core.moves.MoveLevel
import app.tandem.core.moves.RehabSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class LogStatsTest {

    @Test
    fun countsOneCheckInPerDayLatestWins() {
        val data = LogData(
            checkIns = listOf(
                CheckIn("2026-12-03", Energy.LOW, Fog.FOGGY, savedAtMillis = 1),
                CheckIn("2026-12-03", Energy.GOOD, Fog.CLEAR, savedAtMillis = 2),
                CheckIn("2026-12-05", Energy.LOW, Fog.FOGGY, savedAtMillis = 3),
                CheckIn("2026-12-06", null, Fog.A_BIT, savedAtMillis = 4),
                CheckIn("2026-11-30", Energy.LOW, Fog.FOGGY, savedAtMillis = 5),
            ),
            sessions = listOf(
                SessionRecord("2026-12-03", 5, 5, 40, "EASY"),
                SessionRecord("2026-11-02", 2, 5, 10, "EASY"),
            ),
        )
        val s = LogStats.forMonth(YearMonth.of(2026, 12), data)
        assertEquals(3, s.checkInDays)
        assertEquals(1, s.lowEnergyDays)
        assertEquals(1, s.foggyDays)
        assertEquals(1, s.sessionsDone)
        assertEquals(Energy.GOOD, s.byDay[3]?.energy)
        assertEquals(1, s.fog[Fog.A_BIT])
    }

    @Test
    fun emptyMonthIsAllZeros() {
        val s = LogStats.forMonth(YearMonth.of(2026, 1), LogData())
        assertEquals(0, s.checkInDays)
        assertTrue(s.byDay.isEmpty())
    }
}

class MovesTest {

    @Test
    fun everyRehabMoveHasASeatedOption() {
        RehabSet.all.forEach { assertTrue(it.name, it.seatedOption.isNotBlank()) }
    }

    @Test
    fun gentleLevelHasNoJumping() {
        RehabSet.all.filter { it.visibleAt(MoveLevel.GENTLE) }.forEach { assertFalse(it.name, it.jumping) }
    }

    @Test
    fun theFiveGentleMovesAreThere() {
        val ids = RehabSet.all.filter { it.visibleAt(MoveLevel.GENTLE) }.map { it.id }
        listOf("side_steps", "march", "heel_raises", "toe_taps", "arm_reaches").forEach { assertTrue(it, it in ids) }
    }

    @Test
    fun everyKeyStartsWithAGentleMoveThatHasASeatedVersion() {
        assertEquals(20, SlotDefaults.moves.size)
        assertEquals(15, SlotDefaults.moves.take(15).toSet().size)
        SlotDefaults.moves.forEach { id ->
            val m = RehabSet.all.first { it.id == id }
            assertFalse(m.jumping)
            assertEquals(Effort.LOWER, m.effort)
            assertTrue(m.visibleAt(MoveLevel.GENTLE))
            assertTrue(m.seatedOption.isNotBlank())
        }
    }

    @Test
    fun importedMovesGetLevelsAndASeatedOption() {
        val stretch = ExerciseEntry("x", "Neck stretch", "beginner", "stretching", primaryMuscles = listOf("neck"))
        val strength = ExerciseEntry("y", "Wall sit", "intermediate", "strength", primaryMuscles = listOf("quadriceps"))
        assertEquals(MoveLevel.GENTLE, ExerciseMapper.levelFor(stretch))
        assertEquals(MoveLevel.INTERMEDIATE, ExerciseMapper.levelFor(strength))
        val m = ExerciseMapper.toMove(strength)
        assertTrue(m.seatedOption.isNotBlank())
        assertFalse(m.visibleAt(MoveLevel.BEGINNER))
        assertTrue(m.visibleAt(MoveLevel.EXPERT))
    }
}
