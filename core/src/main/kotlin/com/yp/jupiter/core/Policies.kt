package com.yp.jupiter.core

const val CHECKPOINT_INTERVAL_MS = 5_000L

fun qualifies(listenedMs: Long, durationMs: Long): Boolean =
    listenedMs >= 30_000L || (durationMs > 0 && listenedMs >= durationMs / 2 + durationMs % 2)

enum class TransitionMode { SEQUENTIAL, GAPLESS, CROSSFADE }

data class TransitionPlan(val mode: TransitionMode, val overlapMs: Long = 0)

data class TransitionSettings(
    val gapless: Boolean = true,
    val crossfade: Boolean = true,
    val seconds: Int = 5,
) {
    init { require(seconds in 1..12) }

    fun plan(outgoingMs: Long, incomingMs: Long): TransitionPlan {
        val overlap = minOf(seconds * 1_000L, outgoingMs / 2, incomingMs / 2)
        return when {
            crossfade && overlap > 0 -> TransitionPlan(TransitionMode.CROSSFADE, overlap)
            gapless -> TransitionPlan(TransitionMode.GAPLESS)
            else -> TransitionPlan(TransitionMode.SEQUENTIAL)
        }
    }
}
