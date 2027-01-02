package com.yp.jupiter.core

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ChallengeTest {
    @Test fun emptyLibraryCanPopulateWithoutWaitingForRotation() {
        val empty = ChallengeEngine(emptyList(), emptyList(), emptyList(), emptyList())
        val snapshot = empty.evaluate(ChallengeJournal(), start, zone)
        assertTrue(snapshot.first.daily.isEmpty())
        assertTrue(snapshot.first.history.isEmpty())
        val first = engine(history).evaluate(snapshot.second, start + 1000, zone)
        assertEquals(3, first.first.daily.size)
        assertEquals(3, first.first.weekly.size)
        assertEquals(first, engine(history).evaluate(first.second, start + 2000, zone))
    }

    private val zone = ZoneOffset.UTC
    private val start = LocalDate.of(2026, 6, 1).start(zone)
    private fun track(n: Int) = Track(
        TrackId(n.toLong()), "Song $n", ('A' + n / 30 % 26).toString() + n / 30,
        "Album ${n / 10}", "Genre ${n / 150}", "Music/${n / 30}",
        when (n % 3) { 0 -> 90000L; 1 -> 400000L; else -> 180000L }, start - DAY, 0,
        trackNumber = n % 10 + 1, year = 1950 + n % 70, mimeType = listOf("audio/flac","audio/mpeg","audio/ogg")[n % 3],
    )
    private fun play(n: Int, at: Long, full: Boolean = true) = ChallengePlay(
        ListeningEvent(PlayId("$n-$at"), TrackId(n.toLong()), at, 90000, 90000), full, true,
    )
    private val tracks = List(1800, ::track)
    private val history = List(900) { play(it, start - DAY * 200 + it) } + play(0, start - DAY * 4)
    private val lists = List(6) { i -> Playlist(PlaylistId(i.toLong()), "List $i", tracks.drop(i * 10).take(10).map { it.id }) }
    private fun engine(events: List<ChallengePlay>) =
        ChallengeEngine(tracks, events, tracks.take(100).map { it.id }, lists)
    private fun draw(engine: ChallengeEngine) = ChallengeDraw(engine, start, start, zone, Random(8))

    @Test fun allTemplatesHaveEligibleInstancesAndMeasurableProgress() {
        val source = engine(history)
        val generator = draw(source)
        val played = engine(history + tracks.indices.map { play(it, start + it) })
        for (prefix in listOf("D","W")) {
            val goals = (1..60).map {
                val id = prefix + it.toString().padStart(2, '0')
                requireNotNull(generator.goal(id)) { id }
            }
            val period = ChallengePeriod("2026-06-01", start, start + 7 * DAY, zone.id, goals)
            val before = PeriodEvidence(source, period)
            val after = PeriodEvidence(played, period)
            for (goal in goals) {
                assertTrue(goal.id, goal.target > 0)
                assertEquals(goal.id, 0L, before.progress(goal))
                if (goal.id !in setOf("D41","D42","D43","D44","W45","W46","W56"))
                    assertTrue(goal.id, after.progress(goal) > 0)
            }
        }
        val cards = played.lifetime(LocalDate.now(), zone, 500)
        assertEquals((1..60).map { "A" + it.toString().padStart(2,'0') }, cards.map { it.id })
        assertTrue(cards.all { it.target > 0 && it.progress in 0..it.target })
    }

    @Test fun newMetadataEntersNextDrawButUnavailableTracksAndMissingTagsDoNot() {
        val unknown = track(1).copy(artist = "", year = 0, genre = "")
        val first = track(2).copy(artist = "Нова зоря", year = 2026)
        val second = first.copy(id = TrackId(7))
        fun from(vararg rows: Track) = draw(ChallengeEngine(rows.toList(), emptyList(), emptyList(), emptyList()))
        val small = from(unknown, first, second.copy(available = false))
        assertNull(small.goal("D12"))
        assertNull(small.goal("D21"))
        assertNull(small.goal("W35"))
        assertNull(small.goal("D05"))
        assertEquals("2026", small.goal("D22")!!.params["year"])
        assertEquals(first.artist, from(first, second).goal("D12")!!.params["artist"])
        assertTrue(from().draw(false, emptyList()).isEmpty())
    }

    @Test fun frozenAssignmentSurvivesRescansAndAwardsDoNotDuplicateOrDisappear() {
        val goal = ChallengeGoal("D12", 2, mapOf("artist" to "A0"), listOf(0, 1))
        val day = ChallengePeriod("2026-06-01", start, start + DAY, zone.id, listOf(goal))
        val journal = ChallengeJournal(day)
        val a = engine(listOf(play(0, start), play(0, start + 1))).evaluate(journal, start + 2, zone)
        assertEquals(1L, a.first.daily.single().progress)
        val b = engine(listOf(play(0, start), play(1, start + 1))).evaluate(a.second, start + 2, zone)
        assertTrue(b.first.daily.single().completed)
        val c = engine(emptyList()).evaluate(b.second, start + DAY, zone)
        assertEquals(1, c.first.dailyStreak)
        assertEquals(1, c.first.history.count { it.id == "D12" })
        assertNotEquals(day.date, c.second.daily!!.date)
        assertEquals(3, c.first.daily.size)
        assertEquals(3, c.first.weekly.size)
    }

    @Test fun naturalEndsAndActualCoverageRequired() {
        val plays = listOf(play(0,start,false), play(1,start+1), play(2,start+2).let {
            it.copy(event = it.event.copy(listenedMs = 30000))
        })
        val evidence = PeriodEvidence(engine(plays), ChallengePeriod("2026-06-01", start, start+DAY, zone.id, emptyList()))
        assertEquals(1L, evidence.progress(ChallengeGoal("D50",5)))
        assertEquals(1L, evidence.progress(ChallengeGoal("W50",50)))
        assertEquals(3L, evidence.progress(ChallengeGoal("D60",5)))
    }

    @Test fun timeWindowsAndDynamicFavorites() {
        val events = listOf(7, 13, 19, 22, 23).mapIndexed { i, hour -> play(i, start + HOUR * hour) } +
            play(6, start + DAY * 5)
        val source = ChallengeEngine(tracks, events, emptyList(), lists, (0L..4L).associateWith { start + DAY })
        val period = ChallengePeriod("2026-06-01",start,start+7*DAY,zone.id,emptyList())
        val evidence = PeriodEvidence(source, period)
        for (id in listOf("D41","D42","D43","D44","W44","W45","W46","W56"))
            assertTrue(id, evidence.progress(ChallengeGoal(id,1)) > 0)
    }
}
