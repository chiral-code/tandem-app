package app.tandem.core.heart

/** Reads the standard Bluetooth "Heart Rate Measurement" message (characteristic 0x2A37). */
object HeartMessage {
    private const val SIXTEEN_BIT = 0x01
    private const val CONTACT_KNOWN = 0x04
    private const val CONTACT_NOW = 0x02

    /** Outside this, a reading is a glitch and not a heart. */
    val BELIEVABLE = 30..240

    /** Beats a minute, or null when the message is broken, unbelievable, or the sensor lost the skin. */
    fun beats(bytes: ByteArray): Int? {
        if (bytes.size < 2) return null
        val flags = bytes[0].toInt()
        if (flags and CONTACT_KNOWN != 0 && flags and CONTACT_NOW == 0) return null
        val beats = if (flags and SIXTEEN_BIT == 0) bytes[1].toInt() and 0xFF else {
            if (bytes.size < 3) return null
            (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8)
        }
        return beats.takeIf { it in BELIEVABLE }
    }
}

/** What the rest screen can say about the heart rate. */
enum class HeartState {
    /** No sensor was picked, or no ceiling is set. The rest screen says nothing about it. */
    OFF,

    /** A sensor was picked, but nothing has come in for a while. */
    NO_READING,
    ABOVE,

    /** At or under the ceiling, but not for long enough yet. */
    SETTLING,

    /** At or under the ceiling for [HeartGate.HOLD_SEC] in a row. */
    SETTLED,
}

/**
 * The gate between rounds. It is told about each reading, and the time, and says whether the heart
 * rate has settled. No clocks of its own, so it is easy to test.
 */
class HeartGate(val ceiling: Int) {
    var latest: Int? = null
        private set
    private var latestAt = 0L
    private var underSince: Long? = null

    /** The highest reading since [newRound]. */
    var peak: Int? = null
        private set

    fun reading(beats: Int?, now: Long) {
        // A gap means nobody knows what happened in between, so the 30 seconds start again.
        if (latest != null && now - latestAt > STALE_MS) underSince = null
        if (beats == null) return
        latest = beats
        latestAt = now
        peak = maxOf(peak ?: beats, beats)
        underSince = if (beats <= ceiling) underSince ?: now else null
    }

    fun state(now: Long): HeartState {
        if (latest == null || now - latestAt > STALE_MS) return HeartState.NO_READING
        val since = underSince ?: return HeartState.ABOVE
        return if (now - since >= HOLD_SEC * 1000L) HeartState.SETTLED else HeartState.SETTLING
    }

    /** Each rest has to settle on its own. */
    fun newRest() { underSince = null }

    fun newRound() { peak = null }

    companion object {
        const val HOLD_SEC = 30

        /** Sensors send about one reading a second. This long without one is a drop-out. */
        const val STALE_MS = 8_000L

        /** The person's own ceiling and the program's: the lower one counts. */
        fun ceiling(own: Int?, program: Int?): Int? = listOfNotNull(own, program).minOrNull()

        /**
         * Whether "I'm ready" may open. The minimum rest always opens it. A settled heart rate can
         * open it sooner, unless the rest was made longer on purpose.
         */
        fun open(restSec: Int, minRestSec: Int, state: HeartState, longerOnPurpose: Boolean): Boolean =
            restSec >= minRestSec || (state == HeartState.SETTLED && !longerOnPurpose)
    }
}
