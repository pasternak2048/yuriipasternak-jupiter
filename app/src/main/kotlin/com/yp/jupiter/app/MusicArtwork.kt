package com.yp.jupiter.app

import android.graphics.*
import android.util.LruCache
import com.yp.jupiter.core.MissingArtwork
import com.yp.jupiter.core.Track
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.io.ByteArrayOutputStream
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object ArtworkModule {
    @Provides @Singleton
    fun missingArtwork(): MissingArtwork = MusicArtwork()
}

internal class MusicArtwork : MissingArtwork {
    private val cache = object : LruCache<Pair<Int, Int>, ByteArray>(4 * 1024 * 1024) {
        override fun sizeOf(key: Pair<Int, Int>, value: ByteArray) = value.size
    }

    override fun render(track: Track, maxPixels: Int): ByteArray {
        // Keep compilation tracks together. Untagged albums share a color by folder.
        val album = track.album.trim().ifBlank { track.folder }
        val shade = album.lowercase().hashCode().mod(27)
        val edge = maxPixels.coerceIn(1, 1024)
        val key = shade to edge
        val png = cache[key] ?: draw(shade, edge).also { cache.put(key, it) }
        return png.copyOf()
    }

    private fun draw(shade: Int, edge: Int): ByteArray {
        fun gray(value: Int) = Color.rgb(value, value, value)
        val image = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.scale(edge / 1000f, edge / 1000f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 1000f, 1000f,
            gray(230 - shade), gray(52 + shade), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1000f, 1000f, paint)
        paint.shader = null
        paint.color = Color.WHITE
        canvas.drawCircle(500f, 500f, 325f, paint)

        // Match PlaylistCover's 65% disc and 56% Lucide Music glyph.
        canvas.translate(500f, 500f)
        canvas.scale(364f / 24f, 364f / 24f)
        canvas.translate(-12f, -12f)
        paint.color = gray(18)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(Path().apply {
            moveTo(9f, 18f)
            lineTo(9f, 5f)
            lineTo(21f, 3f)
            lineTo(21f, 16f)
        }, paint)
        canvas.drawCircle(6f, 18f, 3f, paint)
        canvas.drawCircle(18f, 16f, 3f, paint)

        return ByteArrayOutputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            image.recycle()
            it.toByteArray()
        }
    }
}
