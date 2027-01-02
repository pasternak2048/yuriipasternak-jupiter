package com.yp.jupiter.ui.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterMotion
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing

// Scale only the glyph, keeping the tap target and focus outline stationary.
@Composable
internal fun Modifier.controlFeedback(state: Boolean): Modifier {
    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return this
    val scale = remember { Animatable(1f) }
    var last by remember { mutableStateOf(state) }
    LaunchedEffect(state) {
        if (last != state) {
            last = state
            scale.animateTo(if (state) 1.13f else .91f, tween(JupiterMotion.press))
            scale.animateTo(1f, tween(JupiterMotion.release))
        }
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun ActionIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    active: Boolean? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (active == true) colors.primary else colors.onSurface
    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (enabled) tint else tint.copy(alpha = 0.45f),
        modifier = Modifier
            .size(JupiterSpacing.touch)
            .focusOutline()
            .clip(MaterialTheme.shapes.medium)
            .then(
                if (active != null) Modifier.selectable(active, enabled = enabled, role = Role.Button, onClick = onClick)
                else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            )
            .drawBehind {
                if (active == true && (icon === JupiterIcons.Shuffle || icon === JupiterIcons.Repeat)) {
                    drawCircle(tint, 2.dp.toPx(), Offset(center.x, size.height - 5.dp.toPx()))
                }
            }
            .padding((JupiterSpacing.touch - JupiterSpacing.icon) / 2)
            .then(if (active != null) Modifier.controlFeedback(active) else Modifier),
    )
}

@Composable
internal fun Modifier.focusOutline(): Modifier {
    var focused by remember { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.primary
    return onFocusChanged { focused = it.isFocused }.drawBehind {
        if (focused) {
            val outset = 3.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(-outset, -outset),
                size = Size(size.width + outset * 2, size.height + outset * 2),
                cornerRadius = CornerRadius(15.dp.toPx()),
                style = Stroke(2.dp.toPx()),
            )
        }
    }
}
