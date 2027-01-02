package com.yp.jupiter.ui.feature.scan

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.EntryId
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.PlaybackFailure
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private data class Problem(val reason: PlaybackFailure, val entry: EntryId?, val canSkip: Boolean)

@Composable
internal fun RecoveryDialog(model: MobileModel) {
    val player = model.playback
    val problem by remember(player) {
        player.state.map { state ->
            state.failure?.let { reason ->
                val queue = state.queue
                val skip = queue.order.size > 1 && (queue.repeat || queue.current != queue.order.last())
                Problem(reason, queue.current, skip)
            }
        }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val writeFailed by model.feedback.writeFailed.collectAsStateWithLifecycle()
    val issue = if (writeFailed) Problem(PlaybackFailure.STORAGE, null, false) else problem
    var dismissed by rememberSaveable(issue) { mutableStateOf(false) }
    if (issue == null || dismissed) return
    fun dismiss() {
        if (writeFailed) model.feedback.writeFailed.value = false else dismissed = true
    }
    val title = if (issue.reason == PlaybackFailure.STORAGE) R.string.save_error else R.string.playback_error
    val hint = when (issue.reason) {
        PlaybackFailure.UNAVAILABLE -> R.string.unavailable
        PlaybackFailure.UNSUPPORTED -> R.string.unsupported
        else -> R.string.try_again
    }
    val canRetry = issue.entry != null && issue.reason != PlaybackFailure.CONFLICT && issue.reason != PlaybackFailure.STORAGE
    ThemedDialog(stringResource(title), ::dismiss, actions = {
        TextButton(onClick = ::dismiss) { Text(stringResource(R.string.close)) }
        if (canRetry) {
            if (issue.canSkip) TextButton(onClick = {
                dismiss()
                player.send(PlaybackCommand.Next)
            }) { Text(stringResource(R.string.skip)) }
            Button(onClick = {
                dismiss()
                issue.entry?.let { player.send(PlaybackCommand.Select(it)) }
            }) { Text(stringResource(R.string.retry)) }
        }
    }) {
        PopupBody {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(JupiterIcons.CircleAlert, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.error)
                Text(stringResource(hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
