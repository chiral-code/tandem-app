package app.tandem.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandem.core.moves.ArtTrim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decoded move drawings, kept small: a thumbnail and a full size per move at most. */
private object ArtCache {
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun load(context: Context, path: String, maxWidthPx: Int): ImageBitmap? {
        val key = "$path@$maxWidthPx"
        cache.get(key)?.let { return it }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxWidthPx) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
                // Trimmed once, then kept that way, so scrolling the list stays smooth.
                ?.let { full -> runCatching { trimmed(full) }.getOrDefault(full) }
        }.getOrNull()?.also { cache.put(key, it) }
    }
}

/** A move's drawing with its two poses brought closer and the empty margins gone. Null if it can't be read. */
fun loadTrimmedArt(context: Context, path: String, maxWidthPx: Int): ImageBitmap? = ArtCache.load(context.applicationContext, path, maxWidthPx)

private fun trimmed(full: ImageBitmap): ImageBitmap {
    val src = full.asAndroidBitmap()
    val w = src.width
    val h = src.height
    val px = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
    fun painted(x: Int, y: Int) = (px[y * w + x] ushr 24) > PAINTED
    val columns = BooleanArray(w) { x -> (0 until h).any { y -> painted(x, y) } }
    val rows = (0 until h).filter { y -> (0 until w).any { x -> painted(x, y) } }
    val gap = (h * ArtTrim.GAP_SHARE).toInt()
    val keep = ArtTrim.keep(columns, gap)
    if (keep.isEmpty() || rows.isEmpty()) return full
    val top = rows.first()
    val height = rows.last() - top + 1
    val out = Bitmap.createBitmap(keep.sumOf { it.count() } + gap * (keep.size - 1), height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    var x = 0
    keep.forEach { part ->
        canvas.drawBitmap(src, Rect(part.first, top, part.last + 1, top + height), Rect(x, 0, x + part.count(), height), null)
        x += part.count() + gap
    }
    return out.asImageBitmap()
}

/** Alpha above this counts as paint; the faint edge of a cut-out does not. */
private const val PAINTED = 24

/**
 * A still drawing of a move: its start and end position side by side. Never animated.
 * Drawn on a light tile in every theme so the sticker outlines keep their contrast.
 */
@Composable
fun MoveArt(path: String, description: String, maxWidthPx: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, path, maxWidthPx) {
        value = withContext(Dispatchers.IO) { loadTrimmedArt(context, path, maxWidthPx) }
    }
    Box(
        modifier
            .background(ArtTile, androidx.compose.material3.MaterialTheme.shapes.medium)
            .padding(4.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Warm sand, the same in light and dark themes. */
private val ArtTile = Color(0xFFF7F1E6)
