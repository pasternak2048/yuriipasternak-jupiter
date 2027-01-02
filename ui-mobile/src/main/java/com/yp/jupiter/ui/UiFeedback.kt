package com.yp.jupiter.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal class UiFeedback {
    private val notices = MutableSharedFlow<Int>(
        extraBufferCapacity = 1, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    internal val messages = notices.asSharedFlow()
    internal fun notifyUser(@androidx.annotation.StringRes message: Int) {
        notices.tryEmit(message)
    }

    internal val writeFailed = MutableStateFlow(false)

    fun write(scope: CoroutineScope, action: suspend () -> Unit) = scope.launch {
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            writeFailed.value = true
        }
    }
}
