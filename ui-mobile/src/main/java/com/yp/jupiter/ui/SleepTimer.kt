package com.yp.jupiter.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.PlaybackCommand
import kotlinx.coroutines.delay

@Composable
private fun sleepDeadline(model: MobileModel): Long? {
    val state = model.playback.state.collectAsStateWithLifecycle()
    return remember(state) { derivedStateOf { state.value.sleepDeadlineMs } }.value
}

@Composable
private fun timerLabel(deadline: Long?): String {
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
    return stringResource(R.string.timer_left, remaining)
}

@Composable
internal fun SleepAction(model: MobileModel, open: () -> Unit) {
    DialogAction(timerLabel(sleepDeadline(model)), icon = JupiterIcons.Clock, onClick = open)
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
    ThemedDialog(timerLabel(deadline), dismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (deadline != null) {
                DialogAction(stringResource(R.string.timer_stop), icon = JupiterIcons.X) { setTimer(null) }
                HorizontalDivider()
            }
            for (value in listOf(15, 30, 45, 60)) {
                DialogAction(stringResource(R.string.timer_minutes, value)) { setTimer(value) }
            }
            DialogAction(stringResource(R.string.timer_end)) { setTimer(0) }
            OutlinedTextField(custom, { if (it.length <= 4 && it.all(Char::isDigit)) custom = it },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.timer_custom)) },
                isError = custom.isNotEmpty() && minutes == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
                Button(enabled = minutes != null, onClick = { minutes?.let(::setTimer) }) {
                    Text(stringResource(R.string.timer_start))
                }
            }
        }
    }
}
