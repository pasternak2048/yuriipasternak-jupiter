package com.yp.jupiter.ui.navigation

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.designsystem.components.JupiterSnackbarHost
import com.yp.jupiter.ui.designsystem.components.LocalFeedback
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun Feedback(model: MobileModel, modifier: Modifier) {
    val host = LocalFeedback.current
    val resources = LocalResources.current
    LaunchedEffect(model, resources, host) {
        model.feedback.messages.collectLatest {
            if (host.currentSnackbarData?.visuals?.actionLabel == null) host.showSnackbar(resources.getString(it))
        }
    }
    JupiterSnackbarHost(host, modifier)
}
