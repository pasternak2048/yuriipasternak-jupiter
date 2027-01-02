package com.yp.jupiter.ui.designsystem.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.DEFAULT_ACCENT

internal val DefaultAccent = Color(DEFAULT_ACCENT)
internal val ColorScheme.isLight get() = surface == Color(0xFFF8F9FB)

// Preserve the chosen fill, even when it matches the surrounding panel.
internal val ColorScheme.accentBorder: BorderStroke?
    get() {
        val fill = primaryContainer.luminance() + .05f
        val panel = surfaceContainer.luminance() + .05f
        return if (maxOf(fill, panel) < 3f * minOf(fill, panel)) BorderStroke(1.dp, primary) else null
    }

internal fun Modifier.accentOutline(colors: ColorScheme, active: Boolean = true): Modifier {
    val stroke = if (active) colors.accentBorder else null
    return if (stroke == null) this else border(stroke, CircleShape)
}

// Preserve the chosen fill. Adjust only foregrounds that fall below 4.5:1.
private fun Color.readableOn(background: Color): Color {
    val base = background.luminance() + .05f
    val target = if (base > .229f) Color.Black else Color.White
    for (step in 0..20) {
        val candidate = if (step == 0) this else lerp(this, target, step / 20f)
        val ratio = (candidate.luminance() + .05f) / base
        if (ratio >= 4.5f || ratio <= 1f / 4.5f) return candidate
    }
    return target
}

internal fun jupiterColors(dark: Boolean, accent: Color) = if (dark) {
    val foreground = accent.readableOn(Color(0xFF181A1E))
    darkColorScheme(
        primary = foreground,
        primaryContainer = accent,
        onPrimary = Color(0xFF101410).readableOn(foreground),
        onPrimaryContainer = Color(0xFF101410).readableOn(accent),
        background = Color(0xFF0B0C0E),
        onBackground = Color(0xFFF5F5F5),
        surface = Color(0xFF0B0C0E),
        onSurface = Color(0xFFF5F5F5),
        surfaceContainer = Color(0xFF181A1E),
        surfaceVariant = Color(0x22888888),
        onSurfaceVariant = Color(0xFFA5A9B1),
        outline = Color(0x22777777),
        outlineVariant = Color.Transparent,
    )
} else {
    val ink = Color(0xFF101820)
    lightColorScheme(
        primary = accent.copy(alpha = 0.38f).compositeOver(ink).readableOn(Color(0xFFEDF0F4)),
        primaryContainer = accent,
        onPrimary = Color.White,
        onPrimaryContainer = ink.readableOn(accent),
        background = Color(0xFFF8F9FB),
        onBackground = Color(0xFF171B22),
        surface = Color(0xFFF8F9FB),
        onSurface = Color(0xFF171B22),
        surfaceContainer = Color(0xFFEDF0F4),
        surfaceVariant = Color(0xFFE5E9EF),
        onSurfaceVariant = Color(0xFF535D6B),
        outline = Color(0xFFD5DAE2),
        outlineVariant = Color(0xFFD5DAE2),
    )
}
