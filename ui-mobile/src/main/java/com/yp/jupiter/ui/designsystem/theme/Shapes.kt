package com.yp.jupiter.ui.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

internal val JupiterShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), // Thumbnails
    small = RoundedCornerShape(6.dp), // Cards, mini-player, artwork and empty icons
    medium = RoundedCornerShape(12.dp), // Actions
)
