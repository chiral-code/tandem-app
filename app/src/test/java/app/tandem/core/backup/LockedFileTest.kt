package app.tandem.core.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockedFileTest {
    private val quick = 1_000
    private val secret = "14 sessions, and how each one felt".repeat(20).toByteArray()
    private fun lock(password: String) = LockedFile.lock(secret, password, quick)
    private fun opened(file: ByteArray, password: String) = (LockedFile.open(file, password) as? Unlocked.Open)?.bytes

    @Test
    fun onlyItsPasswordOpensIt() {
        val file = lock("quiet green river")
        assertArrayEquals(secret, opened(file, "quiet green river"))
        listOf("quiet green rivers", "Quiet green river", "", "quietgreenriver").forEach { assertEquals(it, Unlocked.WontOpen, LockedFile.open(file, it)) }
        assertFalse("nothing readable is left in the file", String(file, Charsets.ISO_8859_1).contains("sessions"))
    }

    @Test
    fun spacesAtTheEndsAndHowAnAccentIsTypedDontMatter() {
        assertNotNull(opened(lock(" caf\u00e9 river "), "cafe\u0301 river"))
        assertNotNull(opened(lock("\ud83c\udf3f\ud83c\udf3f quiet"), "\ud83c\udf3f\ud83c\udf3f quiet"))
    }

    @Test
    fun theSamePasswordNeverMakesTheSameFileTwice() = assertFalse(lock("quiet green river").contentEquals(lock("quiet green river")))

    /** Every part of the file is covered: the header, the scrambled contents and the seal at the end. */
    @Test
    fun aChangeAnywhereKeepsItFromOpening() {
        val file = lock("quiet green river")
        file.indices.step(7).plus(file.lastIndex).forEach { i ->
            val bad = file.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            // A changed count of rounds could ask for millions; that one is checked on its own below.
            if (i !in 12..15) assertNull("byte $i", opened(bad, "quiet green river"))
        }
        listOf(0, 5, 20, 48, file.size - 1).forEach { n -> assertNull("cut to $n", opened(file.copyOf(n), "quiet green river")) }
    }

    @Test
    fun aFileCantAskForEndlessWorkOrNone() {
        listOf(0, 1, -1, Int.MAX_VALUE).forEach { rounds ->
            val bad = lock("quiet green river")
            java.nio.ByteBuffer.wrap(bad).putInt(12, rounds)
            val began = System.nanoTime()
            assertEquals(Unlocked.WontOpen, LockedFile.open(bad, "quiet green river"))
            assertTrue((System.nanoTime() - began) < 1_000_000_000L)
        }
    }

    @Test
    fun otherFilesAndNewerCopiesSaySo() {
        assertEquals(Unlocked.NotACopy, LockedFile.open("%PDF-1.7 ".repeat(40).toByteArray(), "quiet green river"))
        assertEquals(Unlocked.NotACopy, LockedFile.open(ByteArray(0), "quiet green river"))
        assertEquals(Unlocked.FromANewerTandem, LockedFile.open(lock("quiet green river").also { it[11] = 2 }, "quiet green river"))
    }

    @Test
    fun passwordsAreLongEnoughAndTypedTheSameTwice() {
        assertNotNull(CopyPassword.problem("short", "short"))
        assertNotNull("spaces don't make it longer", CopyPassword.problem("   abc    ", "   abc    "))
        assertNotNull(CopyPassword.problem("quiet green river", "quiet green rover"))
        assertNull(CopyPassword.problem("quiet green river", "quiet green river "))
    }
}
