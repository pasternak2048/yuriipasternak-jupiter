package com.yp.jupiter.ui

import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val DefaultAccent = Color(0xFF43E879)
internal val ColorScheme.isLight get() = surface == Color(0xFFF8F9FB)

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
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 17.sp),
    bodySmall = TextStyle(fontSize = 13.33.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 15.sp),
)

// The reference uses the accent unchanged for filled controls. Light mode
// mixes 38% of the accent with #101820 in sRGB for text and line art.
internal fun jupiterColors(dark: Boolean, accent: Color) = if (dark) {
    darkColorScheme(
        primary = accent,
        primaryContainer = accent,
        onPrimary = Color(0xFF101410),
        onPrimaryContainer = Color(0xFF101410),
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
        primary = accent.copy(alpha = 0.38f).compositeOver(ink),
        primaryContainer = accent,
        onPrimary = Color.White,
        onPrimaryContainer = ink,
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
