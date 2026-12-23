package app.tandem.core.session

import org.junit.Assert.assertEquals
import org.junit.Test

class BrightnessCapTest {

    @Test
    fun noCapLeavesThePhoneAlone() {
        assertEquals(-1f, BrightnessCap.windowValue(100, 0.9f))
        assertEquals(-1f, BrightnessCap.windowValue(100, null))
    }

    @Test
    fun aCapOnlyEverDims() {
        assertEquals(0.5f, BrightnessCap.windowValue(50, 0.9f))
        assertEquals(0.5f, BrightnessCap.windowValue(50, null))
        // Already dimmer than the cap: nothing changes.
        assertEquals(-1f, BrightnessCap.windowValue(50, 0.3f))
    }

    @Test
    fun capsAreKeptInRange() {
        assertEquals(0.2f, BrightnessCap.windowValue(5, 0.9f))
        assertEquals(-1f, BrightnessCap.windowValue(150, 0.9f))
    }
}
