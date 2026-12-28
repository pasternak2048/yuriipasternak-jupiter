package com.yp.jupiter.playback

/** AudioTrack frame numbers and timestamps are both local to one deck. */
internal class PresentationSync(private val rate: Int) {
    private var device: String? = null
    private var nextPoll = 0L
    private var lastAnchor = 0L
    private var lastRead = 0L
    private var measuredMs = 0.0
    private var appliedMs = 0.0

    fun clear() {
        device = null
        nextPoll = 0L
        lastAnchor = 0L
        lastRead = 0L
        measuredMs = 0.0
        appliedMs = 0.0
    }

    fun shouldPoll(key: String?, now: Long): Boolean {
        if (key != device || (lastRead != 0L && now - lastRead > 500_000_000L)) clear()
        device = key
        if (key == null || now < nextPoll) return false
        nextPoll = now + 250_000_000L
        return true
    }

    fun anchor(head: Long, position: Long, time: Long, now: Long) {
        if (time <= 0 || position <= 0 || now - time !in -500_000_000L..500_000_000L) return
        // Subtract buffering already accounted for by the playback head.
        val lag = (head - position) * 1000.0 / rate + (time - now) / 1e6
        if (lag !in -100.0..500.0) return
        val delay = lag.coerceAtLeast(0.0)
        measuredMs = if (lastAnchor == 0L) delay else measuredMs + (delay - measuredMs) * .3
        lastAnchor = now
    }

    fun frame(head: Long, correction: Int, now: Long): Long {
        // Some A2DP stacks report >1.5 s despite much shorter audible latency.
        // Use the same fallback for every Bluetooth route.
        val auto = if (lastAnchor != 0L && now - lastAnchor < 1_000_000_000L) measuredMs else 125.0
        val target = auto + correction.coerceIn(-100, 500)
        val step = ((now - lastRead) / 4e6).coerceAtLeast(0.0)
        appliedMs = if (lastRead == 0L) target else appliedMs + (target - appliedMs).coerceIn(-step, step)
        lastRead = now
        return head - (appliedMs * rate / 1000).toLong()
    }
}
