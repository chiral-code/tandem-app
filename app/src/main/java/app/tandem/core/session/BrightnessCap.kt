package app.tandem.core.session

/**
 * The brightness cap for the session screen, in percent. 100 means no cap: the phone's
 * own brightness is used. Below that, the session screen is never brighter than the cap,
 * and stays as it is when the phone is already dimmer.
 */
object BrightnessCap {
    const val NONE = 100
    val RANGE = 20..100
    const val STEP = 10

    fun clamp(pct: Int): Int = pct.coerceIn(RANGE)

    /**
     * The value for the window's screenBrightness: -1 leaves the phone's brightness alone.
     * [phoneLevel] is the phone's own brightness from 0 to 1, when known.
     */
    fun windowValue(capPct: Int, phoneLevel: Float?): Float {
        val cap = clamp(capPct)
        if (cap >= NONE) return -1f
        val capLevel = cap / 100f
        return if (phoneLevel != null && phoneLevel <= capLevel) -1f else capLevel
    }
}
