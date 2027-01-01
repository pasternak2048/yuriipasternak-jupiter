package com.yp.jupiter.core

data class LyricLine(val timeMs: Long?, val text: String)
data class Lyrics(val lines: List<LyricLine>, val imported: Boolean = false, val delayMs: Int = 0) {
    val timed get() = lines.firstOrNull()?.timeMs != null

    fun seekPosition(index: Int): Long? = lines[index].timeMs?.let { (it + delayMs).coerceAtLeast(0) }

    fun current(positionMs: Long): Int {
        if (!timed) return -1
        val i = lines.binarySearchBy(positionMs - delayMs) { it.timeMs }
        return if (i >= 0) i else -i - 2
    }
}
