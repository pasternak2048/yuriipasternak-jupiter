package com.yp.jupiter.ui

import com.yp.jupiter.core.*
import com.yp.jupiter.ui.feature.statistics.ListeningPeriod
import com.yp.jupiter.ui.feature.statistics.listeningReport
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class ListeningReportTest {
    private val library = LibraryView(listOf(Track(
        id = TrackId(1), title = "A", artist = "B", album = "C", genre = "Jazz",
        folder = "Music", durationMs = 180000, addedAtMs = 1, artworkRevision = 0,
    )))
    private fun bucket(date: String, plays: Long = 1) =
        ListeningBucket(TrackId(1), ZonedDateTime.parse(date).toInstant().toEpochMilli(), 1, plays, 45000)

    @Test fun repeatedHourCombinesBothOffsetsAndComparesByLocalHour() {
        val report = listeningReport(library, listOf(
            bucket("2026-11-01T01:30-04:00"), bucket("2026-11-01T01:30-05:00"),
            bucket("2026-10-31T02:15-04:00"), bucket("2026-10-31T03:15-04:00"),
        ), ListeningPeriod.Today, ZonedDateTime.parse("2026-11-01T02:50-05:00[America/New_York]"))
        assertEquals(90000L, report.activity[1])
        assertEquals(90000L, report.hours[1])
        assertEquals(1, report.summary.unique)
        assertEquals(90000L, report.longestDay?.second)
        assertEquals(listOf("Jazz" to 90000L), report.genreTimes)
        assertEquals(45000L, report.previousMs)
        assertEquals(2L, report.summary.genres.single().plays)
        assertEquals(2L, report.summary.tracks.single().plays)
    }

    @Test fun streakCountsQualifiedDaysAcrossSpringClockChange() {
        val report = listeningReport(library, listOf(
            bucket("2026-03-07T23:45-05:00"), bucket("2026-03-08T03:10-04:00"),
            bucket("2026-03-09T00:30-04:00", 0),
        ), ListeningPeriod.Month, ZonedDateTime.parse("2026-03-09T13:00-04:00[America/New_York]"))
        assertEquals(2, report.best)
        assertEquals(2, report.current)
        assertEquals(3L, report.summary.starts)
        assertEquals(31, report.activity.size)
    }
}
