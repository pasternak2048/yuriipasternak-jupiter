package com.yp.jupiter.app

import android.content.Context
import android.graphics.*
import android.util.LruCache
import com.yp.jupiter.core.MissingArtwork
import com.yp.jupiter.core.Track
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.ByteArrayOutputStream
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object ArtworkModule {
    @Provides @Singleton
    fun missingArtwork(@ApplicationContext context: Context): MissingArtwork = PlanetArtwork(context)
}

internal class PlanetArtwork(private val context: Context) : MissingArtwork {
    private val cache = object : LruCache<Pair<Int, Int>, ByteArray>(4 * 1024 * 1024) {
        override fun sizeOf(key: Pair<Int, Int>, value: ByteArray) = value.size
    }

    override fun render(track: Track, maxPixels: Int): ByteArray {
        // Keep compilation tracks together. Untagged albums share a color by folder.
        val album = track.album.trim().ifBlank { track.folder }
        val hue = 132 + album.lowercase().hashCode().mod(61)
        val edge = maxPixels.coerceIn(1, 1024)
        val key = hue to edge
        val png = cache[key] ?: draw(hue.toFloat(), edge).also { cache.put(key, it) }
        return png.copyOf()
    }

    private fun draw(hue: Float, edge: Int): ByteArray {
        fun shade(h: Float, s: Float, v: Float) = Color.HSVToColor(floatArrayOf(h, s, v))
        val image = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.scale(edge / 1000f, edge / 1000f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(200f, 0f, 800f, 1000f,
            shade(hue + 10, .76f, .29f), shade(hue + 33, .68f, .10f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1000f, 1000f, paint)
        val planet = requireNotNull(context.getDrawable(R.drawable.launcher_planet)).mutate()
        val tint = shade(hue, .71f, .91f)
        planet.colorFilter = ColorMatrixColorFilter(floatArrayOf(
            Color.red(tint) / 67f, 0f, 0f, 0f, 0f,
            0f, Color.green(tint) / 232f, 0f, 0f, 0f,
            0f, 0f, Color.blue(tint) / 121f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ))
        planet.setBounds(-284, -284, 1284, 1284)
        planet.draw(canvas)

        return ByteArrayOutputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            image.recycle()
            it.toByteArray()
        }
    }
}
