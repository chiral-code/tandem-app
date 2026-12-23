package app.tandem.core.program

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Bytes as text that can be shown as a QR picture, pasted, read out or typed: packed small, in
 * letters that don't look alike, with a check at the end that catches a mistyped one. A code either
 * reads exactly as it was made or not at all. The prefix says what kind of code it is.
 */
object CodeText {
    /** Crockford's Base32: no I, L, O or U, so nothing looks like something else. */
    private const val LETTERS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val GROUP = 4
    private const val CHECK_BYTES = 4

    /** Far more than any real code needs; a made-up one can't fill the memory. */
    private const val MAX_TEXT = 4_000
    private const val MAX_BYTES = 16_384

    fun encode(prefix: String, bytes: ByteArray): String {
        val packed = deflate(bytes)
        return prefix + "-" + toLetters(packed + check(packed)).chunked(GROUP).joinToString("-")
    }

    fun decode(prefix: String, text: String): ByteArray? {
        if (text.length > MAX_TEXT) return null
        val plain = text.uppercase().filter { it.isLetterOrDigit() }
        if (!plain.startsWith(prefix)) return null
        val bytes = fromLetters(plain.removePrefix(prefix)) ?: return null
        if (bytes.size <= CHECK_BYTES) return null
        val packed = bytes.copyOf(bytes.size - CHECK_BYTES)
        if (!check(packed).contentEquals(bytes.copyOfRange(packed.size, bytes.size))) return null
        return inflate(packed)
    }

    private fun check(bytes: ByteArray): ByteArray {
        val v = CRC32().apply { update(bytes) }.value
        return ByteArray(CHECK_BYTES) { (v shr (8 * (CHECK_BYTES - 1 - it))).toByte() }
    }

    private fun deflate(bytes: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION, true)
        d.setInput(bytes)
        d.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }

    private fun inflate(bytes: ByteArray): ByteArray? {
        val i = Inflater(true)
        try {
            i.setInput(bytes)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!i.finished()) {
                val n = i.inflate(buf)
                if (n == 0 && (i.needsInput() || i.needsDictionary())) return null
                out.write(buf, 0, n)
                if (out.size() > MAX_BYTES) return null
            }
            return out.toByteArray()
        } finally {
            i.end()
        }
    }

    private fun toLetters(bytes: ByteArray): String = buildString {
        var bits = 0
        var held = 0
        for (b in bytes) {
            held = (held shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                append(LETTERS[(held shr bits) and 31])
            }
            held = held and ((1 shl bits) - 1)
        }
        if (bits > 0) append(LETTERS[(held shl (5 - bits)) and 31])
    }

    private fun fromLetters(text: String): ByteArray? {
        val out = ByteArrayOutputStream()
        var bits = 0
        var held = 0
        for (c in text) {
            // Letters that are easy to mix up read as what they look like.
            val v = LETTERS.indexOf(when (c) { 'O' -> '0'; 'I', 'L' -> '1'; else -> c })
            if (v < 0) return null
            held = (held shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write((held shr bits) and 0xFF)
                held = held and ((1 shl bits) - 1)
            }
        }
        return out.toByteArray()
    }
}
