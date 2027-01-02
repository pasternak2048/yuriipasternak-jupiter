package com.yp.jupiter.ui.shared

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Retain only a bounded working set for the lifetime of the mobile model. */
internal class ArtworkCache(private val catalog: Catalog) {
    // Track includes the revision, availability and album metadata used for fallback artwork.
    data class Key(val track: Track, val edge: Int)

    private val budget = minOf(Runtime.getRuntime().maxMemory() / 16, 16L * 1024 * 1024).toInt()
    private val images = object : LruCache<Key, ImageBitmap>(budget) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.width * value.height * 4
    }
    private val decoders = Semaphore(2)

    operator fun get(key: Key): ImageBitmap? = images[key]

    suspend fun load(key: Key): ImageBitmap? = decoders.withPermit {
        images[key] ?: withContext(Dispatchers.IO) {
            val bytes = catalog.artwork(key.track.id, key.edge) ?: return@withContext null
            ensureActive()
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
            bitmap.prepareToDraw()
            bitmap.asImageBitmap().also { images.put(key, it) }
        }
    }
}
