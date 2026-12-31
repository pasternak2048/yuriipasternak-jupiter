package com.yp.jupiter.ui

import com.yp.jupiter.core.DEFAULT_ACCENT
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object JupiterSpacing {
    val section @Composable get() = if (LocalWideLayout.current) 20.dp else 28.dp
    val card = 12.dp
    val related = 8.dp
    val subtitle = 3.dp

    // A 48 dp action row already adds 12 dp around its 24 dp title.
    val actionHeadingTop @Composable get() = section - 12.dp
}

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

private val JupiterShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), // Thumbnails
    small = RoundedCornerShape(6.dp), // Cards, mini-player, artwork and empty icons
    medium = RoundedCornerShape(12.dp), // Actions
)

private val JupiterTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 23.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.7).sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        lineHeight = 26.sp,
    ),
    titleSmall = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 17.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 15.sp),
)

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

@Composable
internal fun JupiterTheme(
    dark: Boolean = true,
    accent: Color = DefaultAccent,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = remember(dark, accent) { jupiterColors(dark, accent) },
        typography = JupiterTypography,
        shapes = JupiterShapes,
        content = content,
    )
}
