package com.yp.jupiter.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class LauncherIconTest {
    @Test fun rendersInsideDeviceMask() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val icon = context.packageManager.getApplicationIcon(context.packageName) as AdaptiveIconDrawable
        val image = Bitmap.createBitmap(384, 192, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        icon.setBounds(0, 0, 192, 192)
        icon.draw(canvas)
        // Sample the solid planet, play triangle, eye, three bands and four moons.
        fun checkEclipse(left: Int) {
            val ink = image.getPixel(left + 96, 96)
            val background = image.getPixel(left + 96, 12)
            check(ink != background)
            for ((x, y) in listOf(113 to 107, 157 to 49, 21 to 116, 32 to 140, 53 to 161)) {
                check(image.getPixel(left + x, y) == ink) { "Missing foreground at ($x, $y)" }
            }
            for ((x, y) in listOf(113 to 96, 89 to 73, 72 to 119, 108 to 137)) {
                check(image.getPixel(left + x, y) == background) { "Missing cutout at ($x, $y)" }
            }
        }
        checkEclipse(0)
        if (InstrumentationRegistry.getArguments().getString("screenshots") == "true") {
            val output = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            val stream = output?.let { java.io.File(it, "launcher.png").outputStream() }
                ?: context.openFileOutput("launcher.png", Context.MODE_PRIVATE)
            stream.use {
                check(Bitmap.createBitmap(image, 0, 0, 192, 192).compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            val mono = AdaptiveIconDrawable(null, checkNotNull(icon.monochrome))
            mono.setBounds(192, 0, 384, 192)
            mono.draw(canvas)
            checkEclipse(192)
        }
    }
}
