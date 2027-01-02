package com.yp.jupiter.ui.designsystem.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal val LocalFeedback = staticCompositionLocalOf<SnackbarHostState> { error("Missing feedback host") }

@Composable
internal fun JupiterSnackbarHost(host: SnackbarHostState, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    SnackbarHost(host, modifier) { message ->
        Snackbar(
            snackbarData = message,
            shape = MaterialTheme.shapes.medium,
            containerColor = colors.onSurface,
            contentColor = colors.surface,
            actionColor = colors.surface,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}
