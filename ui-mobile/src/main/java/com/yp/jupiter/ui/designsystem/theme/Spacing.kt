package com.yp.jupiter.ui.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

internal object JupiterSpacing {
    val screen = 20.dp
    val inset = 16.dp
    val icon = 24.dp
    val touch = 48.dp
    val section @Composable get() = if (LocalWideLayout.current) screen else 28.dp
    val card = 12.dp
    val cardVertical @Composable get() = if (LocalWideLayout.current) related else inset
    val related = 8.dp
    val subtitle = 3.dp

    // A 48 dp action row already adds 12 dp around its 24 dp title.
    val actionHeadingTop @Composable get() = section - 12.dp
}

internal val LocalWideLayout = staticCompositionLocalOf { false }
