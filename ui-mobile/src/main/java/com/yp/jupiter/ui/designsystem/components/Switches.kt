package com.yp.jupiter.ui.designsystem.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.designsystem.theme.JupiterMotion
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.accentOutline
import com.yp.jupiter.ui.designsystem.theme.isLight

@Composable
internal fun SettingSwitch(title: String, hint: String?, checked: Boolean, icon: ImageVector? = null, enabled: Boolean = true, change: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val track = if (!enabled) colors.onSurface.copy(alpha = .22f) else if (checked) colors.primaryContainer else if (colors.isLight) Color(0xFF828C99) else Color(0xFF65686E)
    val offset by animateDpAsState(if (checked) 18.dp else 0.dp, tween(JupiterMotion.selection), label = "switch")
    Row(
        Modifier.fillMaxWidth().heightIn(min = JupiterSpacing.touch).focusOutline()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change)
            .padding(vertical = JupiterSpacing.related),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card),
    ) {
        if (icon != null) Icon(icon, null, tint = colors.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.subtitle)) {
            Label(title)
            if (hint != null) Caption(hint)
        }
        Box(Modifier.size(44.dp, 26.dp).background(track, CircleShape).accentOutline(colors, checked).padding(3.dp)) {
            Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.size(20.dp).background(if (checked) colors.onPrimaryContainer else Color.White, CircleShape))
        }
    }
}
