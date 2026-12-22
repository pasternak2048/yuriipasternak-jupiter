package com.yp.jupiter.ui

import android.graphics.*
import java.io.ByteArrayOutputStream
import kotlin.math.sin

// Synthetic artwork keeps README captures independent of the device's media library.
internal fun sampleCover(seed: Int): ByteArray {
    val bitmap = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val hue = (seed * 73 + 164) % 360f
    fun tint(shift: Float, saturation: Float, value: Float) =
        Color.HSVToColor(floatArrayOf((hue + shift) % 360f, saturation, value))
    paint.shader = LinearGradient(0f, 0f, 0f, 650f,
        intArrayOf(tint(0f, .76f, .38f), tint(75f, .55f, .91f), tint(145f, .58f, 1f)),
        null, Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    paint.shader = null
    paint.color = Color.rgb(255, 238, 190)
    canvas.drawCircle(175f + seed * 193 % 450, 320f, 165f, paint)
    repeat(8) { layer ->
        paint.color = tint(25f, .78f, .65f - layer * .078f)
        val ridge = Path()
        ridge.moveTo(0f, 800f)
        for (x in 0..800 step 2) {
            val a = x * .009 + seed * 1.7 + layer * 4
            ridge.lineTo(x.toFloat(), (425 + layer * 49 + 67 * sin(a) + 24 * sin(a * 2.8) + 6 * sin(a * 9)).toFloat())
        }
        ridge.lineTo(800f, 800f)
        canvas.drawPath(ridge, paint)
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}
