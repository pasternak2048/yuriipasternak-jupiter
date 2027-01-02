package com.yp.jupiter.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

internal val SeekThumbSize = 16.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JupiterSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    label: String,
    description: String,
    steps: Int = 0,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    Slider(
        value = value, valueRange = range, enabled = enabled, steps = steps,
        onValueChange = onChange, onValueChangeFinished = onFinish,
        modifier = Modifier.fillMaxWidth().focusOutline().semantics {
            contentDescription = label
            stateDescription = description
        },
        thumb = { Box(Modifier.size(SeekThumbSize).background(colors.primary, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(5.dp).background(colors.onSurfaceVariant.copy(alpha = 0.5f), CircleShape)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.primary, CircleShape))
            }
        },
    )
}
