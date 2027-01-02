package com.yp.jupiter.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

data class ChallengeCard(
    val id: String,
    val params: Map<String, String>,
    val progress: Long,
    val target: Long,
    val completed: Boolean,
    val date: String,
)

data class ChallengeBoard(
    val daily: List<ChallengeCard>,
    val weekly: List<ChallengeCard>,
    val lifetime: List<ChallengeCard>,
    val history: List<ChallengeCard>,
    val dailyStreak: Int,
    val weeklyStreak: Int,
    val bestDaily: Int,
    val bestWeekly: Int,
)

data class ChallengeGoal(
    val id: String,
    val target: Long,
    val params: Map<String, String> = emptyMap(),
    val tracks: List<Long> = emptyList(),
)

data class ChallengePeriod(
    val date: String,
    val start: Long,
    val end: Long,
    val zone: String,
    val goals: List<ChallengeGoal>,
)

data class ChallengeJournal(
    val daily: ChallengePeriod? = null,
    val weekly: ChallengePeriod? = null,
    val awards: List<ChallengeCard> = emptyList(),
)

interface ChallengeStorage {
    val enabled: Boolean
    fun setEnabled(enabled: Boolean)
    suspend fun read(): ChallengeJournal
    suspend fun save(journal: ChallengeJournal)
    fun favoritesAdded(): Map<Long, Long>
    fun playlistsCreated(): Int
}

internal const val DAY = 86_400_000L
internal const val HOUR = 3_600_000L
internal fun Long.local(zone: ZoneId) = java.time.Instant.ofEpochMilli(this).atZone(zone)
internal fun LocalDate.start(zone: ZoneId) = atStartOfDay(zone).toInstant().toEpochMilli()
internal fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
internal fun Track.albumKey() = if (album.isBlank()) "" else "$albumArtist\u0000$album"
internal fun Track.decade() = if (year > 0) "${year / 10 * 10}s" else ""
internal fun Track.formatName(): String = when (val type = mimeType.lowercase().substringAfter('/').removePrefix("x-")) {
    "mpeg" -> "MP3"
    "mp4" -> "M4A"
    "", "*", "unknown", "octet-stream" -> ""
    else -> type.uppercase()
}
internal fun Track.lossless() = formatName() in setOf("FLAC", "ALAC", "PCM", "APE", "WAVPACK")
internal fun Track.letter(titleOnly: Boolean) =
    (if (titleOnly) title else artist).trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase().orEmpty()

class ChallengeEngine(
    tracks: List<Track>,
    val plays: List<ChallengePlay>,
    favorites: List<TrackId>,
    playlists: List<Playlist>,
    val added: Map<Long, Long> = emptyMap(),
    val created: Int = 0,
) {
    internal val library = tracks.filter { it.available }.associateBy { it.id.value }
    internal val favorites = favorites.map { it.value }.intersect(library.keys)
    internal val lists = playlists.associate { list ->
        list.id to (list.name to list.tracks.map { it.value }.intersect(library.keys))
    }.filterValues { it.second.isNotEmpty() }

    fun evaluate(
        journal: ChallengeJournal,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Pair<ChallengeBoard, ChallengeJournal> {
        val today = now.local(zone).toLocalDate()
        val awards = journal.awards.associateByTo(linkedMapOf()) { it.id to it.date }
        fun evaluatePeriod(period: ChallengePeriod): List<ChallengeCard> {
            val evidence = PeriodEvidence(this, period)
            return period.goals.map { goal ->
                val key = goal.id to period.date
                awards[key] ?: run {
                    val progress = evidence.progress(goal).coerceIn(0, goal.target)
                    ChallengeCard(goal.id, goal.params, progress, goal.target, progress == goal.target, period.date)
                        .also { if (it.completed) awards[key] = it }
                }
            }
        }
        fun rotate(old: ChallengePeriod?, weekly: Boolean): ChallengePeriod {
            // An empty library may have been scanned since the first visit.
            if (old != null && now < old.end && (old.goals.isNotEmpty() || library.isEmpty())) return old
            if (old != null) evaluatePeriod(old)
            val date = if (weekly) today.monday() else today
            val end = date.plusDays(if (weekly) 7 else 1).start(zone)
            val start = if (old == null || old.goals.isEmpty()) now else maxOf(date.start(zone), old.end)
            val random = Random(date.toEpochDay() * 31 + if (weekly) 1 else 0)
            val goals = ChallengeDraw(this, start, now, zone, random).draw(weekly, old?.goals.orEmpty())
            return ChallengePeriod(date.toString(), start, end, zone.id, goals)
        }
        val day = rotate(journal.daily, false)
        val week = rotate(journal.weekly, true)
        val daily = evaluatePeriod(day)
        val weekly = evaluatePeriod(week)
        val earned = awards.values.filter { it.id.startsWith("A") }.associateBy { it.id }
        val lifetime = lifetime(today, zone, awards.size - earned.size).map { card ->
            earned[card.id] ?: card.also { if (it.completed) awards[it.id to it.date] = it }
        }
        fun streak(prefix: String, period: ChallengePeriod, step: Long): Pair<Int, Int> {
            val dates = awards.values.filter { it.id.startsWith(prefix) }.map { LocalDate.parse(it.date) }.toSortedSet()
            val lengths = streaks(dates, step)
            return (if (dates.lastOrNull()?.isBefore(LocalDate.parse(period.date).minusDays(step)) == true) 0
                else lengths.first) to lengths.second
        }
        val (dailyRun, bestDay) = streak("D", day, 1)
        val (weeklyRun, bestWeek) = streak("W", week, 7)
        val result = ChallengeJournal(day, week, awards.values.toList())
        val board = ChallengeBoard(daily, weekly, lifetime, result.awards.sortedByDescending { it.date },
            dailyRun, weeklyRun, bestDay, bestWeek)
        return board to result
    }
}

internal fun streaks(dates: Set<LocalDate>, step: Long = 1): Pair<Int, Int> {
    var previous: LocalDate? = null
    var run = 0
    var best = 0
    for (date in dates) {
        run = if (date == previous?.plusDays(step)) run + 1 else 1
        best = maxOf(best, run)
        previous = date
    }
    return run to best
}
