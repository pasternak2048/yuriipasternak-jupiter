package com.yp.jupiter.ui.feature.statistics

import com.yp.jupiter.core.ListeningBucket
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.TrackStats
import com.yp.jupiter.ui.LibraryView
import com.yp.jupiter.ui.R
import java.time.*
import java.time.temporal.TemporalAdjusters.previousOrSame

internal enum class ListeningPeriod(val title: Int) {
    Today(R.string.stat_today), Week(R.string.stat_week), Month(R.string.stat_month),
    Year(R.string.stat_year), All(R.string.stat_all_time),
}

internal data class ListeningReport(
    val summary: ListeningSummary,
    val activity: List<Long>,
    val previousMs: Long?,
    val current: Int,
    val best: Int,
    val start: LocalDate,
    val period: ListeningPeriod,
    val monthly: Boolean,
    val hours: List<Long>,
    val longestDay: Pair<LocalDate, Long>?,
    val genreTimes: List<Pair<String, Long>>,
)

internal fun listeningReport(
    library: LibraryView, history: List<ListeningBucket>, period: ListeningPeriod, now: ZonedDateTime,
): ListeningReport {
    val today = now.toLocalDate()
    val first = when (period) {
        ListeningPeriod.Today -> today
        ListeningPeriod.Week -> today.with(previousOrSame(DayOfWeek.MONDAY))
        ListeningPeriod.Month -> today.withDayOfMonth(1)
        ListeningPeriod.Year -> today.withDayOfYear(1)
        ListeningPeriod.All -> history.minOfOrNull { it.startedAtMs }?.let {
            Instant.ofEpochMilli(it).atZone(now.zone).toLocalDate()
        }?.coerceAtMost(today) ?: today
    }
    val monthly = period == ListeningPeriod.All && first.year == today.year
    val start = if (monthly) first.withDayOfYear(1) else first
    val previous = when (period) {
        ListeningPeriod.Today -> start.minusDays(1)
        ListeningPeriod.Week -> start.minusWeeks(1)
        ListeningPeriod.Month -> start.minusMonths(1)
        ListeningPeriod.Year -> start.minusYears(1)
        ListeningPeriod.All -> start
    }
    val previousLast = when (period) {
        ListeningPeriod.Month -> today.minusMonths(1)
        ListeningPeriod.Year -> today.minusYears(1)
        else -> previous.plusDays(today.toEpochDay() - start.toEpochDay())
    }
    val activity = LongArray(when (period) {
        ListeningPeriod.Today -> 24
        ListeningPeriod.Week -> 7
        ListeningPeriod.Month -> today.lengthOfMonth()
        ListeningPeriod.Year -> 12
        ListeningPeriod.All -> if (monthly) 12 else today.year - start.year + 1
    })
    val hours = LongArray(24)
    val daily = sortedMapOf<LocalDate, Long>()
    val days = sortedSetOf<LocalDate>()
    val rows = mutableMapOf<TrackId, TrackStats>()
    val earliest = previous.atStartOfDay(now.zone).toInstant().toEpochMilli()
    val latest = now.toInstant().toEpochMilli()
    var prior = 0L
    for (item in history) {
        if (item.startedAtMs !in earliest..latest) continue
        val time = Instant.ofEpochMilli(item.startedAtMs).atZone(now.zone)
        val day = time.toLocalDate()
        if (day < start) {
            if (day < previousLast || day == previousLast && time.hour <= now.hour) prior += item.listenedMs
            continue
        }
        if (item.qualifiedPlays > 0) days += day
        val index = when (period) {
            ListeningPeriod.Today -> time.hour
            ListeningPeriod.Week -> day.dayOfWeek.value - 1
            ListeningPeriod.Month -> day.dayOfMonth - 1
            ListeningPeriod.Year -> day.monthValue - 1
            ListeningPeriod.All -> if (monthly) day.monthValue - 1 else day.year - start.year
        }
        activity[index] += item.listenedMs
        hours[time.hour] += item.listenedMs
        daily[day] = daily.getOrDefault(day, 0L) + item.listenedMs
        val old = rows[item.track]
        rows[item.track] = TrackStats(
            item.track, maxOf(item.startedAtMs, old?.lastStartMs ?: item.startedAtMs),
            item.starts + (old?.starts ?: 0L), item.qualifiedPlays + (old?.qualifiedPlays ?: 0L),
            item.listenedMs + (old?.listenedMs ?: 0L),
        )
    }
    var current = 0
    var best = 0
    var last: LocalDate? = null
    for (day in days) {
        current = if (last?.plusDays(1) == day) current + 1 else 1
        best = maxOf(current, best)
        last = day
    }
    if (last != today && last != today.minusDays(1)) current = 0
    val summary = listeningSummary(library, rows.values.toList())
    return ListeningReport(
        summary, activity.toList(),
        prior.takeUnless { period == ListeningPeriod.All }, current, best, start, period, monthly,
        hours.toList(), daily.maxByOrNull { it.value }?.toPair(),
        summary.genres.map { it.track.genre to summary.genreTime.getValue(it.track.genre) },
    )
}
