package com.yp.jupiter.playback

import com.google.android.gms.cast.framework.CastContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object CastOutput {
    private val enabled = MutableStateFlow<CastContext?>(null)
    val context = enabled.asStateFlow()
    fun enable(cast: CastContext) { enabled.value = cast }
}
