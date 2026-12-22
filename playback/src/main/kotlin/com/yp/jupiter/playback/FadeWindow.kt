package com.yp.jupiter.playback

import com.yp.jupiter.core.TransitionMode
import com.yp.jupiter.core.TransitionSettings

/** Both positions are media time. A paused player must never advance the ramp. */
internal class FadeWindow private constructor(val endMs: Long, val overlapMs: Long) {
    val startMs = endMs - overlapMs

    fun incomingGain(outgoingMs: Long, incomingMs: Long, previous: Float = 0f): Float {
        // Give the first submitted frame a positive gain. Keep a waiting deck paused at zero.
        if (outgoingMs >= endMs || incomingMs >= overlapMs) return 1f
        val elapsed = incomingMs.coerceIn(1, overlapMs).toFloat()
        val remaining = (endMs - outgoingMs.coerceAtLeast(0)).coerceIn(0, overlapMs).toFloat()
        // Player position corrections must not turn the ramp backwards.
        return maxOf(previous, elapsed / (elapsed + remaining))
    }

    companion object {
        fun resolve(settings: TransitionSettings, outgoingMs: Long, incomingMs: Long): FadeWindow? {
            val plan = settings.plan(outgoingMs, incomingMs)
            return if (plan.mode == TransitionMode.CROSSFADE) FadeWindow(outgoingMs, plan.overlapMs) else null
        }
    }
}
