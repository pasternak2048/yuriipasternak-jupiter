package com.yp.jupiter.ui.designsystem.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout

@Composable
internal fun Header(
    title: String,
    onBack: (() -> Unit)?,
    onSettings: (() -> Unit)?,
    onQueue: (() -> Unit)?,
    search: (@Composable () -> Unit)?,
    subtitle: (@Composable () -> Unit)? = null,
    tools: @Composable () -> Unit = {},
) {
    val wide = LocalWideLayout.current
    Row(
        Modifier.fillMaxWidth().padding(
            start = if (onBack == null) JupiterSpacing.screen else 4.dp, end = JupiterSpacing.related, bottom = if (wide) 4.dp else 10.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) ActionIcon(JupiterIcons.ChevronLeft, stringResource(R.string.back), onClick = onBack)
        if (search != null) {
            Box(Modifier.weight(1f)) { search() }
        } else {
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { heading() }.slowMarquee(), style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                subtitle?.invoke()
            }
        }
        tools()
        if (onQueue != null) ActionIcon(JupiterIcons.ListIcon, stringResource(R.string.queue), onClick = onQueue)
        if (onSettings != null) ActionIcon(JupiterIcons.Settings, stringResource(R.string.settings), onClick = onSettings)
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = JupiterSpacing.section, bottom = JupiterSpacing.card).slowMarquee().semantics { heading() },
    )
}
