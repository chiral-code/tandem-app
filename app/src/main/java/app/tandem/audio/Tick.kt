package app.tandem.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * A soft, low tick for cues on a beat. It swells in rather than clicking, sits well under the
 * chime's level, and follows the phone's media volume. Off unless someone turns it on.
 */
object Tick {
    private const val RATE = 22050
    private const val PEAK = 0.07
    private const val PITCH = 220.0
    private const val SECONDS = 0.28

    private val pcm: ShortArray by lazy {
        val n = (RATE * SECONDS).toInt()
        ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            val attack = min(1.0, t / 0.05)
            val release = min(1.0, (SECONDS - t) / 0.05)
            (sin(2 * PI * PITCH * t) * attack * release * exp(-t * 9) * PEAK * Short.MAX_VALUE).toInt().toShort()
        }
    }

    suspend fun play() = withContext(Dispatchers.Default) {
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            delay(400)
        } finally {
            track.release()
        }
    }
}
