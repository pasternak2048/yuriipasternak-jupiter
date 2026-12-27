package com.yp.jupiter.core

import com.yp.jupiter.core.PlaybackCommand.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class QueuePolicyTest {
    private var id = 0
    private val policy = QueuePolicy(Random(45)) { EntryId((id++).toString()) }
    private fun QueueState.apply(command: PlaybackCommand) = requireNotNull(policy.edit(this, command))

    @Test fun repeatCyclesAndOnlyChangesAutomaticSuccessors() {
        val tracks = listOf(TrackId(1), TrackId(1), TrackId(2))
        val all = QueueState().apply(Start(tracks, index = 1)).apply(ToggleRepeat)
        assertTrue(all.repeat)
        assertFalse(all.repeatOne)
        assertEquals(all.order.last(), policy.successor(all))
        val one = all.apply(ToggleRepeat)
        assertTrue(one.repeat)
        assertTrue(one.repeatOne)
        assertEquals(one.current, policy.successor(one))
        assertEquals(one.order.first(), policy.next(one, backwards = true))
        assertEquals(one.order.last(), policy.next(one))
        assertTrue(one.apply(Clear).apply(Start(tracks)).repeatOne)
        val off = one.apply(ToggleRepeat)
        assertFalse(off.repeat)
        assertFalse(off.repeatOne)
        assertEquals(off.order.last(), policy.successor(off))
    }

    @Test fun bulkAppendKeepsOccurrencesAndBothQueueOrders() {
        val tracks = listOf(TrackId(8), TrackId(3), TrackId(8))
        val empty = QueueState()
        assertSame(empty, empty.apply(AppendAll(emptyList())))
        val first = empty.apply(AppendAll(tracks))
        assertEquals(first.order.first(), first.current)
        val initial = empty.apply(Start(tracks, shuffled = true))
        val result = initial.apply(AppendAll(tracks))
        assertEquals(initial.revision + 1, result.revision)
        assertEquals(initial.current, result.current)
        assertTrue(result.shuffle)
        assertEquals(tracks + tracks, result.entries.map { it.track })
        assertEquals(initial.order + result.entries.takeLast(3).map { it.id }, result.order)
        assertEquals(6, result.order.distinct().size)
    }

    @Test fun duplicateOccurrencesAndStaleMove() {
        val initial = QueueState().apply(Start(listOf(TrackId(9), TrackId(9))))
        val next = initial.apply(Enqueue(TrackId(9), next = true))
        assertEquals(3, next.order.distinct().size)
        assertNull(policy.edit(next, Move(next.order.last(), 0, initial.revision)))
        assertNull(policy.edit(next, Remove(next.current!!, initial.revision)))
        val removed = next.apply(Remove(next.current!!, next.revision))
        assertEquals(next.order[1], removed.current)
        val moved = removed.apply(Move(removed.current!!, 1, removed.revision))
        assertEquals(removed.current, moved.current)
        assertNull(policy.next(moved))
        assertEquals(moved.order.first(), policy.next(moved.apply(ToggleRepeat)))
        assertNull(moved.apply(Clear).current)
    }

    @Test fun undoRestoresDuplicateInBothOrdersWithoutRewindingSelection() {
        val entries = List(3) { QueueEntry(EntryId("item-$it"), TrackId(1)) }
        val initial = QueueState(entries, entries.reversed().map { it.id }, shuffle = true)
        val removed = initial.apply(Remove(entries.last().id, initial.revision))
        val switched = removed.apply(Select(entries.first().id))
        val undo = RestoreRemoved(entries.last(), 0, removed.revision, baseIndex = 2)
        val restored = switched.apply(undo)
        assertEquals(initial.order, restored.order)
        assertEquals(initial.entries, restored.entries)
        assertEquals(switched.current, restored.current)
        assertEquals(entries.map { it.id }, restored.apply(ToggleShuffle).order)
        assertNull(policy.edit(removed.apply(Clear), undo))
        assertNull(policy.edit(restored, undo.copy(revision = restored.revision)))
        assertNull(policy.edit(removed, undo.copy(index = -1)))
        assertNull(policy.edit(removed, undo.copy(baseIndex = 3)))
    }

    @Test fun shuffledPlaylistPicksFirstOnceAndRetainsCanonicalOrder() {
        val ids = List(8001) { TrackId(it.toLong()) }
        val shuffled = QueueState().apply(Start(ids, shuffled = true))
        assertEquals(shuffled.order.first(), shuffled.current)
        assertNotEquals(shuffled.entries.first().id, shuffled.current)
        val canonical = shuffled.apply(ToggleShuffle)
        assertEquals(ids, canonical.entries.map { it.track })
        assertEquals(shuffled.current, canonical.current)
        assertEquals(canonical.entries.map { it.id }, canonical.order)
    }

    @Test fun generatedEditsKeepPermutationAndCurrentValid() {
        val random = Random(29)
        var q = QueueState()
        repeat(1000) {
            q = q.apply(if (q.order.isEmpty()) Enqueue(TrackId(1), false) else when (random.nextInt(7)) {
                0 -> ToggleShuffle
                1 -> ShuffleQueue
                2 -> Remove(q.order.random(random), q.revision)
                3 -> Move(q.order.random(random), random.nextInt(q.order.size), q.revision)
                4 -> Select(q.order.random(random))
                else -> Enqueue(TrackId(random.nextLong(8)), random.nextBoolean())
            })
            assertEquals(q.entries.map { it.id }.toSet(), q.order.toSet())
            assertEquals(q.order.size, q.order.distinct().size)
            assertTrue(q.current == null || q.current in q.order)
        }
    }
}
