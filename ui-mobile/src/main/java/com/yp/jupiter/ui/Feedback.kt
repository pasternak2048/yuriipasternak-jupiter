package com.yp.jupiter.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

internal val LocalFeedback = staticCompositionLocalOf<SnackbarHostState> { error("Missing feedback host") }

@Composable
internal fun Feedback(model: MobileModel, modifier: Modifier) {
    val host = LocalFeedback.current
    val resources = LocalResources.current
    LaunchedEffect(model, resources, host) {
        model.messages.collectLatest {
            if (host.currentSnackbarData?.visuals?.actionLabel == null) host.showSnackbar(resources.getString(it))
        }
    }
    JupiterSnackbarHost(host, modifier)
}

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
