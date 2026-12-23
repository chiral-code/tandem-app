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
 * A soft, warm two-note chime made on the fly. Slow attack so it never
 * starts sharply, low level, and it follows the phone's media volume.
 */
object Chime {
    private const val RATE = 22050
    private const val PEAK = 0.16

    private fun render(): ShortArray {
        val notes = listOf(392.0 to 0.0, 523.25 to 0.28) // G4, then C5
        val length = (RATE * 1.4).toInt()
        val out = DoubleArray(length)
        for ((freq, start) in notes) {
            val offset = (start * RATE).toInt()
            for (i in 0 until length - offset) {
                val t = i.toDouble() / RATE
                val attack = min(1.0, t / 0.08)
                val decay = exp(-t * 3.2)
                out[offset + i] += sin(2 * PI * freq * t) * attack * decay * PEAK
            }
        }
        return ShortArray(length) { (out[it].coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort() }
    }

    suspend fun play() = withContext(Dispatchers.Default) {
        val pcm = render()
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
            delay(1500)
        } finally {
            track.release()
        }
    }
}
