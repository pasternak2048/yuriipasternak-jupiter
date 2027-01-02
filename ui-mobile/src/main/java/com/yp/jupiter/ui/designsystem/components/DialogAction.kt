package com.yp.jupiter.ui.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing

@Composable
internal fun DialogAction(
    label: String,
    checked: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    scrollLabel: Boolean = false,
    detail: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = PopupActionHeight).focusOutline().semantics { selected = checked }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = JupiterSpacing.related),
        horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.inset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val colors = MaterialTheme.colorScheme
        val alpha = if (enabled) 1f else .6f
        if (icon != null) {
            val tint = if (destructive) colors.error else if (checked) colors.primary else colors.onSurfaceVariant
            Icon(icon, null, Modifier.size(JupiterSpacing.icon), tint = tint.copy(alpha = alpha))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(JupiterSpacing.subtitle)) {
            Text(
                label, if (scrollLabel) Modifier.slowMarquee() else Modifier,
                maxLines = if (scrollLabel) 1 else Int.MAX_VALUE,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
                color = (if (destructive) colors.error else colors.onSurface).copy(alpha = alpha),
            )
            if (detail != null) Caption(detail)
        }
        if (checked && icon == null) Icon(JupiterIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}
