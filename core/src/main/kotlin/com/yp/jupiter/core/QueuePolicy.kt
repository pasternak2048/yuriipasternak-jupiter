package com.yp.jupiter.core

import java.util.UUID
import kotlin.random.Random

/** The only place where Jupiter chooses playback order. Null means stale or invalid input. */
class QueuePolicy(
    private val random: Random = Random.Default,
    private val newId: () -> EntryId = { EntryId(UUID.randomUUID().toString()) },
) {
    fun successor(queue: QueueState): EntryId? =
        if (queue.repeatOne) queue.current else next(queue)

    fun next(queue: QueueState, backwards: Boolean = false): EntryId? {
        val index = queue.order.indexOf(queue.current)
        if (index < 0) return null
        val step = if (backwards) -1 else 1
        return queue.order.getOrNull(index + step) ?: if (queue.repeat) {
            if (backwards) queue.order.last() else queue.order.first()
        } else null
    }

    fun edit(q: QueueState, command: PlaybackCommand): QueueState? {
        val revision = q.revision + 1
        return when (command) {
            is PlaybackCommand.Start -> {
                if (command.index !in command.tracks.indices) return null
                val entries = command.tracks.map { QueueEntry(newId(), it) }
                val ids = entries.map { it.id }
                val order = if (command.shuffled) ids.shuffled(random) else ids
                QueueState(entries, order, order[command.index], command.shuffled, q.repeat, revision, q.repeatOne)
            }
            is PlaybackCommand.Select ->
                if (command.entry in q.order) q.copy(current = command.entry) else null
            is PlaybackCommand.AppendAll -> {
                if (command.tracks.isEmpty()) return q
                val appended = command.tracks.map { QueueEntry(newId(), it) }
                q.copy(
                    entries = q.entries + appended,
                    order = q.order + appended.map { it.id },
                    current = q.current ?: appended.first().id,
                    revision = revision,
                )
            }
            is PlaybackCommand.Enqueue -> {
                val entry = QueueEntry(newId(), command.track)
                val base = q.entries.toMutableList()
                val order = q.order.toMutableList()
                base.add(if (command.next) base.indexOfFirst { it.id == q.current } + 1 else base.size, entry)
                order.add(if (command.next) order.indexOf(q.current) + 1 else order.size, entry.id)
                q.copy(entries = base, order = order, current = q.current ?: entry.id, revision = revision)
            }
            is PlaybackCommand.Remove -> {
                if (command.revision != q.revision || command.entry !in q.order) return null
                val order = q.order - command.entry
                val current = if (q.current != command.entry) q.current else {
                    order.getOrNull(q.order.indexOf(command.entry))
                        ?: if (q.repeat) order.firstOrNull() else order.lastOrNull()
                }
                q.copy(entries = q.entries.filterNot { it.id == command.entry }, order = order,
                    current = current, revision = revision)
            }
            is PlaybackCommand.RestoreRemoved -> {
                if (command.revision != q.revision || command.entry.id in q.order ||
                    command.index !in 0..q.order.size || command.baseIndex !in 0..q.entries.size ||
                    (!q.shuffle && command.baseIndex != command.index)) return null
                val base = q.entries.toMutableList().apply { add(command.baseIndex, command.entry) }
                val order = q.order.toMutableList().apply { add(command.index, command.entry.id) }
                // Playback may have moved on since removal. Do not rewind the current occurrence.
                q.copy(entries = base, order = order, current = q.current ?: command.entry.id, revision = revision)
            }
            is PlaybackCommand.Move -> {
                if (command.revision != q.revision || command.entry !in q.order ||
                    command.toIndex !in q.order.indices) return null
                val order = q.order.toMutableList()
                order.remove(command.entry)
                order.add(command.toIndex, command.entry)
                reorder(q, order)
            }
            PlaybackCommand.Clear -> QueueState(repeat = q.repeat, repeatOne = q.repeatOne, revision = revision)
            PlaybackCommand.ToggleRepeat -> q.copy(
                repeat = !q.repeatOne,
                repeatOne = q.repeat && !q.repeatOne,
                revision = revision,
            )
            PlaybackCommand.ShuffleQueue -> reorder(q, q.order.shuffled(random))
            PlaybackCommand.ToggleShuffle -> {
                val count = q.order.indexOf(q.current) + 1
                val order = if (q.shuffle) q.entries.map { it.id }
                    else q.order.take(count) + q.order.drop(count).shuffled(random)
                q.copy(order = order, shuffle = !q.shuffle, revision = revision)
            }
            else -> null
        }
    }

    private fun reorder(q: QueueState, order: List<EntryId>): QueueState {
        val entries = if (q.shuffle) q.entries else {
            val byId = q.entries.associateBy { it.id }
            order.map(byId::getValue)
        }
        return q.copy(entries = entries, order = order, revision = q.revision + 1)
    }
}
