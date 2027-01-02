package com.yp.jupiter.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.DefaultAccent
import com.yp.jupiter.ui.designsystem.theme.accentBorder
import com.yp.jupiter.ui.designsystem.theme.jupiterColors
import com.yp.jupiter.ui.feature.settings.accentSwatches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JupiterDesignTest {
    @Test fun matchingAccentFillsGetAVisibleBoundary() {
        for (dark in listOf(true, false)) {
            val fill = if (dark) Color.Black else Color.White
            val colors = jupiterColors(dark, fill)
            assertNotNull(colors.accentBorder)
            assertTrue(colors.onPrimaryContainer != fill)
            assertNull(jupiterColors(dark, if (dark) Color.White else Color.Black).accentBorder)
        }
    }

    @Test fun customAccentLabelsStayReadable() {
        fun contrast(a: Color, b: Color): Float {
            val x = a.luminance() + .05f
            val y = b.luminance() + .05f
            return maxOf(x, y) / minOf(x, y)
        }
        for (dark in listOf(true, false)) {
            for (accent in listOf(Color.Black, Color.White, Color.Blue, Color.Red, Color.Gray, DefaultAccent) + accentSwatches.map { Color(it) }) {
                val colors = jupiterColors(dark, accent)
                assertEquals(accent, colors.primaryContainer)
                assertTrue(contrast(colors.primary, colors.surfaceContainer) >= 4.5f)
                assertTrue(contrast(colors.onPrimaryContainer, accent) >= 4.5f)
                assertTrue(contrast(colors.onPrimary, colors.primary) >= 4.5f)
                assertTrue(contrast(colors.onSurfaceVariant, colors.surfaceContainer) >= 4.5f)
            }
        }
    }

    @Test
    fun lightThemeDarkensForegroundAccentAndPreservesControlFill() {
        val dark = jupiterColors(dark = true, accent = DefaultAccent)
        val light = jupiterColors(dark = false, accent = DefaultAccent)
        assertEquals(Color.White, dark.primary)
        assertTrue(light.primary.luminance() < light.primaryContainer.luminance())
        assertEquals(dark.primary, light.primaryContainer)
        val custom = jupiterColors(dark = false, accent = Color.Red)
        assertEquals(Color.Red, custom.primaryContainer)
        assertEquals(Color(0xFF6B0F14), custom.primary)
    }

    @Test
    fun allPrototypeIconsParseWithLucideViewportAndRoundedOutline() {
        val icons = with(JupiterIcons) {
            listOf(
                ArrowUp, Check, ChevronLeft, ChevronRight, CircleAlert, EllipsisVertical,
                Folder, Heart, House, LockKeyhole, Music, Pause, Play, Plus, RefreshCw,
                Repeat, Search, Shuffle, SkipBack, SkipForward, UserRound, X,
            )
        }
        assertEquals(22, icons.map { it.name }.distinct().size)
        for (icon in icons) {
            assertEquals(icon.name, 24.dp, icon.defaultWidth)
            assertEquals(icon.name, 24.dp, icon.defaultHeight)
            assertEquals(icon.name, 24f, icon.viewportWidth, 0f)
            assertEquals(icon.name, 24f, icon.viewportHeight, 0f)
            assertTrue(icon.name, icon.root.size > 0)
            for (node in icon.root) {
                val path = node as VectorPath
                assertTrue(icon.name, path.pathData.isNotEmpty())
                assertNull(icon.name, path.fill)
                assertNotNull(icon.name, path.stroke)
                assertEquals(icon.name, 2f, path.strokeLineWidth, 0f)
                assertEquals(icon.name, StrokeCap.Round, path.strokeLineCap)
                assertEquals(icon.name, StrokeJoin.Round, path.strokeLineJoin)
            }
        }
    }
}
