package com.yp.jupiter.ui.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterMotion
import com.yp.jupiter.ui.designsystem.theme.accentOutline
import com.yp.jupiter.ui.designsystem.theme.isLight

@Composable
internal fun Pill(label: String, selected: Boolean, showCheck: Boolean = false, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val panel = if (colors.isLight) colors.surfaceVariant else colors.surfaceContainer
    val fill = animateColorAsState(if (selected) colors.primaryContainer else panel, tween(JupiterMotion.pill), label = "Pill fill")
    val ink = animateColorAsState(if (selected) colors.onPrimaryContainer else colors.onSurface, tween(JupiterMotion.pill), label = "Pill label")
    Box(
        Modifier.heightIn(min = 48.dp).focusOutline().clip(CircleShape)
            .selectable(selected, role = Role.Tab, onClick = onSelect),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.background(fill.value, CircleShape).accentOutline(colors, selected)
                .padding(horizontal = if (showCheck) 10.dp else 13.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showCheck && selected) Icon(JupiterIcons.Check, null, Modifier.size(16.dp), tint = ink.value)
            Text(
                label, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                color = ink.value,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}
