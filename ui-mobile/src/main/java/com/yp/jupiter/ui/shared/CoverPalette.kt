package com.yp.jupiter.ui.shared

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.scale

internal class CoverPalette(private val samples: List<Color>) {
    fun colors(light: Boolean) = List(8) { i ->
        val color = samples[i * samples.size / 8]
        val tint = if (light) Color.Black else Color.White
        var adjusted = androidx.compose.ui.graphics.lerp(color, tint, .14f + i % 4 * .065f)
        // Keep translucent strokes readable even on monochrome artwork.
        repeat(4) {
            if (if (light) adjusted.luminance() <= .20f else adjusted.luminance() >= .32f) return@List adjusted
            adjusted = androidx.compose.ui.graphics.lerp(adjusted, tint, .30f)
        }
        adjusted
    }
}

// Quantize the decoded cover once. Neutral covers retain their grayscale palette.
/** Use the player's cover palette, keeping the widget dark enough for white controls. */
fun widgetTint(bitmap: android.graphics.Bitmap?): Int {
    val base = Color(0xff141518)
    val color = bitmap?.let { coverPalette(it.asImageBitmap()) }?.colors(light = true)?.firstOrNull()
    return if (color == null) base.toArgb() else androidx.compose.ui.graphics.lerp(base, color, .16f).toArgb()
}

internal fun coverPalette(image: ImageBitmap): CoverPalette? {
    val sample = image.asAndroidBitmap().scale(24, 24, filter = true)
    val pixels = IntArray(576)
    sample.getPixels(pixels, 0, 24, 0, 0, 24, 24)
    val scores = FloatArray(32)
    val swatches = IntArray(32)
    val best = FloatArray(32)
    val hsv = FloatArray(3)
    for (pixel in pixels) {
        if (android.graphics.Color.alpha(pixel) < 128) continue
        android.graphics.Color.colorToHSV(pixel, hsv)
        val bin = if (hsv[1] < .12f) 24 + (hsv[2] * 7).toInt() else (hsv[0] / 15).toInt() % 24
        val score = .035f + hsv[1] * hsv[2]
        scores[bin] += score
        if (score > best[bin]) {
            best[bin] = score
            swatches[bin] = pixel
        }
    }
    val bins = scores.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }.take(8)
    return if (bins.isEmpty()) null else CoverPalette(bins.map { Color(swatches[it]) })
}
