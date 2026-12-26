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
        check(image.getPixel(96, 96) != image.getPixel(96, 12))
        if (InstrumentationRegistry.getArguments().getString("screenshots") == "true") {
            context.openFileOutput("launcher.png", Context.MODE_PRIVATE).use {
                check(Bitmap.createBitmap(image, 0, 0, 192, 192).compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            val mono = AdaptiveIconDrawable(null, checkNotNull(icon.monochrome))
            mono.setBounds(192, 0, 384, 192)
            mono.draw(canvas)
            check(image.getPixel(288, 96) != 0)
        }
    }
}
