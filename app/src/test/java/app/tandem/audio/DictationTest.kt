package app.tandem.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class DictationTest {

    @Test
    fun aSearchStartsOverAndOtherBoxesAddOn() {
        assertEquals("heel raises", Dictation.fill("squat", "heel raises.", replace = true))
        assertEquals("Lift one arm slowly", Dictation.fill("Lift one arm ", "slowly", replace = false))
        assertEquals("Window", Dictation.fill("", " Window ", replace = false))
    }

    @Test
    fun theFullStopARecognizerAddsIsLeftOff() {
        // "Squat." would find nothing in the move list.
        assertEquals("Squat", Dictation.fill("", "Squat.", replace = true))
        assertEquals("ready", Dictation.fill("", "ready?", replace = true))
    }
}
