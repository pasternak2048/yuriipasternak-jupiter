package com.yp.jupiter.ui.feature.player

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.DialogAction
import com.yp.jupiter.ui.designsystem.components.GroupDivider
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.focusOutline
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import kotlinx.coroutines.delay

@Composable
private fun sleepDeadline(model: MobileModel): Long? {
    val state = model.playback.state.collectAsStateWithLifecycle()
    return remember(state) { derivedStateOf { state.value.sleepDeadlineMs } }.value
}

@Composable
private fun timerLabel(deadline: Long?, compact: Boolean = false): String {
    val end = deadline ?: return stringResource(R.string.sleep_timer)
    val remaining = if (end == 0L) stringResource(R.string.timer_end) else {
        fun remainingSeconds() = ((end - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0)
        val seconds by produceState(remainingSeconds(), end) {
            while (value > 0) {
                delay(1000)
                value = remainingSeconds()
            }
        }
        "%d:%02d".format(seconds / 60, seconds % 60)
    }
    return if (compact) remaining else stringResource(R.string.timer_left, remaining)
}

@Composable
internal fun PlayerTimer(model: MobileModel) {
    val deadline = sleepDeadline(model) ?: return
    var editing by rememberSaveable { mutableStateOf(false) }
    val time = timerLabel(deadline, compact = true)
    val label = stringResource(R.string.timer_left, time)
    Row(Modifier.focusOutline().clickable(role = Role.Button) { editing = true }
        .clearAndSetSemantics { contentDescription = label }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(JupiterIcons.Clock, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
        Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
    if (editing) SleepTimerDialog(model) { editing = false }
}

@Composable
internal fun SleepAction(model: MobileModel, open: () -> Unit) {
    val deadline = sleepDeadline(model)
    DialogAction(timerLabel(deadline), checked = deadline != null, icon = JupiterIcons.Clock, onClick = open)
}

@Composable
internal fun SleepTimerDialog(model: MobileModel, dismiss: () -> Unit) {
    fun setTimer(minutes: Int?) {
        model.playback.send(PlaybackCommand.SetSleepTimer(minutes))
        dismiss()
    }
    var custom by rememberSaveable { mutableStateOf("") }
    val minutes = custom.toIntOrNull()?.takeIf { it in 1..1440 }
    val deadline = sleepDeadline(model)
    ThemedDialog(timerLabel(deadline), dismiss, editor = LocalWideLayout.current, actions = {
        CancelButton(dismiss)
        Button(enabled = minutes != null, onClick = { minutes?.let(::setTimer) }) {
            Text(stringResource(R.string.timer_start))
        }
    }) {
        PopupBody {
            if (deadline != null) {
                DialogAction(stringResource(R.string.timer_stop), destructive = true) { setTimer(null) }
                GroupDivider()
            }
            for (value in listOf(15, 30, 45, 60)) {
                DialogAction(stringResource(R.string.timer_minutes, value)) { setTimer(value) }
            }
            DialogAction(stringResource(R.string.timer_end)) { setTimer(0) }
            OutlinedTextField(custom, { if (it.length <= 4 && it.all(Char::isDigit)) custom = it },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                label = { Text(stringResource(R.string.timer_custom)) },
                isError = custom.isNotEmpty() && minutes == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { minutes?.let(::setTimer) }))
        }
    }
}
