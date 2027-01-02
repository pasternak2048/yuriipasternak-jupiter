package com.yp.jupiter.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.isLight

@Composable
internal fun InlineFilter(
    query: String, hint: String, clear: String, modifier: Modifier = Modifier,
    onQuery: (String) -> Unit, onSubmit: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (colors.isLight) Color(0xFFE9EDF2) else colors.surfaceContainer, CircleShape)
            .padding(start = JupiterSpacing.inset, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(JupiterIcons.Search, null, tint = colors.onSurfaceVariant)
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit(); focus.clearFocus() }),
            modifier = modifier.weight(1f).padding(12.dp).semantics { contentDescription = hint },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) Text(hint, color = colors.onSurfaceVariant)
                    field()
                }
            },
        )
        if (query.isNotEmpty()) ActionIcon(JupiterIcons.X, clear) { onQuery("") }
    }
}
