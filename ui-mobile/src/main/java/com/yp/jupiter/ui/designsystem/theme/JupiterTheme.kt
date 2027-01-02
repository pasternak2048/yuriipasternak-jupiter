package com.yp.jupiter.ui.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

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
