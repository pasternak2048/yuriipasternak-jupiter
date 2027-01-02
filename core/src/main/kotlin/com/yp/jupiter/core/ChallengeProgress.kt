package com.yp.jupiter.core

import java.time.LocalDate
import java.time.ZoneId

private val ChallengePlay.key get() = event.track.value
private val ChallengePlay.complete get() = finished && event.durationMs > 0 &&
    event.listenedMs >= event.durationMs * 9 / 10

private fun List<Track>.completedAlbums(ids: Set<Long>) =
    albums().values.filter { rows -> rows.all { it.id.value in ids } }

internal class PeriodEvidence(private val source: ChallengeEngine, private val period: ChallengePeriod) {
    private val zone = ZoneId.of(period.zone)
    private val plays = source.plays.filter { it.event.startedAtMs in period.start until period.end }
    private val qualified = plays.filter { it.event.qualified }
    private val completed = plays.filter { it.complete }.mapTo(hashSetOf()) { it.key }
    private val library = source.library
    private val finishedAlbums by lazy { library.values.toList().completedAlbums(completed) }
    private fun ChallengePlay.time() = event.startedAtMs.local(zone)

    fun progress(goal: ChallengeGoal): Long {
        val eligible = goal.tracks.toHashSet()
        val matching = if (eligible.isEmpty()) qualified else qualified.filter { it.key in eligible }
        val ids = matching.mapTo(linkedSetOf()) { it.key }
        val tracks = ids.mapNotNull(library::get)
        fun distinct(attribute: (Track) -> String) = tracks.map(attribute).filter(String::isNotBlank).distinct().size
        fun pair(name: String, limit: Int, attribute: (Track) -> String) =
            listOf("A", "B").sumOf { suffix -> tracks.count { attribute(it) == goal.params[name + suffix] }.coerceAtMost(limit) }
        fun window(hours: IntRange) = matching.count { it.time().hour in hours }
        fun dates(hours: IntRange) = matching.filter { it.time().hour in hours }.distinctBy { it.time().toLocalDate() }.size
        fun time(fromMs: Long = period.start, untilMs: Long = period.end, filter: (ChallengePlay) -> Boolean = { true }) = source.plays.sumOf { play ->
            val from = play.event.startedAtMs
            if (from >= untilMs || from + play.event.listenedMs <= fromMs || !filter(play) ||
                eligible.isNotEmpty() && play.key !in eligible) 0L
            else (minOf(from + play.event.listenedMs, untilMs) - maxOf(from, fromMs)).coerceAtLeast(0)
        }
        val result: Number = when (goal.id) {
            "D03", "D14", "D16", "W02", "W06", "W12", "W18", "W20" -> distinct(Track::artist)
            "D04", "D34", "W03", "W13", "W23" -> distinct { it.albumKey() }
            "D10", "D37", "W04", "W31" -> distinct(Track::genre)
            "D13" -> tracks.filter { it.artist.isNotBlank() }.groupingBy { it.artist }.eachCount().values.maxOrNull() ?: 0
            "D15", "W14" -> pair("artist", if (goal.id == "D15") 1 else 5, Track::artist)
            "D19" -> {
                val recent = ArrayDeque<String>()
                var best = 0
                for (play in matching) {
                    val artist = library[play.key]?.artist.orEmpty()
                    while (artist in recent) recent.removeFirst()
                    if (artist.isBlank()) recent.clear() else recent.addLast(artist)
                    best = maxOf(best, recent.size)
                    if (best == 3) break
                }
                best
            }
            "D24", "W34" -> distinct { it.decade() }
            "D29", "W39" -> tracks.map { it.year }.filter { it > 0 }.span()
            "D39" -> pair("genre", 1, Track::genre)
            "D41" -> window(6..8)
            "D42" -> window(12..13)
            "D43" -> window(18..20)
            "D44" -> window(21..23)
            "D47", "D48", "W16", "W33", "W41" -> time()
            "D49", "D50", "W49" -> {
                var best = 0L
                var run = 0L
                var previous: ChallengePlay? = null
                val continuous = goal.id == "D49"
                for (play in plays) {
                    val last = previous
                    if (continuous) {
                        if (last == null || !last.complete || play.event.startedAtMs >
                            last.event.startedAtMs + last.event.listenedMs + 2000) run = 0
                        if (play.interrupted) run = 0 else run += play.event.listenedMs
                    } else run = if (play.complete) run + 1 else 0
                    best = maxOf(run, best)
                    previous = play
                }
                best
            }
            "D60" -> matching.filter { it.shuffled }.distinctBy { it.key }.size
            "W15" -> differentArtistsByDay(matching)
            "W19" -> distinct { it.letter(false) }
            "W21", "W26" -> finishedAlbums.size
            "W22" -> {
                var index = 0
                for (play in plays) if (play.complete && play.key == goal.tracks.getOrNull(index)) index++
                index
            }
            "W27" -> goal.tracks.mapNotNull(library::get).completedAlbums(completed).size
            "W28" -> eligible.count { it in completed }
            "W29" -> {
                val seen = hashSetOf<Long>()
                var best = 0
                for (play in plays) {
                    if (play.complete && play.key in eligible) seen += play.key
                    else if (play.finished || play !== plays.last()) seen.clear()
                    best = maxOf(best, seen.size)
                }
                best
            }
            "W30" -> listOf("genreA", "genreB").count { key ->
                finishedAlbums.any { rows -> rows.all { it.genre == goal.params[key] } }
            }
            "W37" -> tracks.map { it.year }.filter { it > 0 }.distinct().size
            "W38" -> minOf(10, tracks.count { it.year in 1..1999 }) + minOf(10, tracks.count { it.year >= 2000 })
            "W40" -> matching.groupBy { it.time().toLocalDate() }.values.maxOfOrNull { day ->
                val rows = day.mapNotNull { library[it.key] }
                listOf(rows.map { it.artist }, rows.map { it.genre }, rows.map { it.decade() })
                    .sumOf { minOf(3, it.filter(String::isNotBlank).distinct().size) }
            } ?: 0
            "W42" -> dates(0..23)
            "W43" -> (0L..6L).count { offset ->
                val day = LocalDate.parse(period.date).plusDays(offset)
                time(maxOf(period.start, day.start(zone)), day.plusDays(1).start(zone)) >= HOUR / 2
            }
            "W44" -> dates(0..8)
            "W45" -> dates(18..23)
            "W46" -> time(maxOf(period.start, LocalDate.parse(period.date).plusDays(5).start(zone)))
            "W50" -> completed.size
            "W51" -> source.lists.values.count { (_, members) -> members.any { it in ids } }
            "W53" -> distinct(Track::folder)
            "W56" -> ids.count { source.added[it] in period.start until period.end }
            "W57" -> time { library[it.key]?.lossless() == true }
            "W58" -> distinct { it.formatName() }
            "W60" -> tracks.filter { it.artist.isNotBlank() }.groupingBy { it.artist }.eachCount().values.count { it >= 10 }
            // For simple goals the draw already bound the eligible identities.
            else -> ids.size
        }
        return result.toLong()
    }

    // Assign one unique artist per day even when the first choice is needed by a later day.
    private fun differentArtistsByDay(plays: List<ChallengePlay>): Int {
        val options = plays.groupBy { it.time().toLocalDate() }.mapValues { (_, group) ->
            group.mapNotNull { library[it.key]?.artist }.filter(String::isNotBlank).toSet()
        }
        val chosen = mutableMapOf<String, LocalDate>()
        fun assign(day: LocalDate, visited: MutableSet<String>): Boolean {
            for (artist in options.getValue(day)) {
                if (!visited.add(artist)) continue
                val other = chosen[artist]
                if (other == null || assign(other, visited)) {
                    chosen[artist] = day
                    return true
                }
            }
            return false
        }
        return options.keys.count { assign(it, hashSetOf()) }
    }
}

internal fun ChallengeEngine.lifetime(today: LocalDate, zone: ZoneId, missions: Int): List<ChallengeCard> {
    val cards = mutableListOf<ChallengeCard>()
    fun milestones(amount: Number, vararg thresholds: Int, multiplier: Long = 1L) {
        for (n in thresholds) {
            val id = "A" + (cards.size + 1).toString().padStart(2, '0')
            val target = n * multiplier
            val progress = minOf(target, amount.toLong())
            cards += ChallengeCard(id, emptyMap(), progress, target, progress == target, today.toString())
        }
    }
    val qualified = plays.filter { it.event.qualified }
    val counts = qualified.groupingBy { it.key }.eachCount()
    val tracks = counts.keys.mapNotNull(library::get)
    val artists = tracks.groupBy { it.artist }.filterKeys { it.isNotBlank() }
    val librarySize = library.size.coerceAtLeast(1)
    milestones(qualified.size, 100, 500, 1000, 5000, 10000, 25000, 50000, 100000)
    milestones(plays.sumOf { it.event.listenedMs }, 1, 5, 10, 25, 50, 100, 250, 500, 1000, 2500, 5000, 10000, multiplier = HOUR)
    milestones(counts.size, 10, 100, 500, 1000, 2500, 5000, 10000)
    milestones(tracks.size * 100L / librarySize, 25, 50, 75, 100)
    milestones(tracks.count { counts.getValue(it.id.value) >= 2 }, librarySize)
    milestones(artists.size, 25, 100, 500, 1000)
    milestones(artists.values.maxOfOrNull { rows -> rows.sumOf { counts.getValue(it.id.value) } } ?: 0, 100)
    val time = mutableMapOf<String, Long>()
    for (play in plays) {
        val artist = library[play.key]?.artist?.takeIf { it.isNotBlank() } ?: continue
        time[artist] = time.getOrDefault(artist, 0L) + play.event.listenedMs
    }
    milestones(time.values.maxOrNull() ?: 0L, 100, multiplier = HOUR)
    val catalog = library.values.toList()
    val discographies = catalog.groupBy { it.artist }.filter { it.key.isNotBlank() && it.value.size >= 20 }
    milestones(discographies.values.maxOfOrNull { rows -> rows.count { it.id.value in counts } * 100 / rows.size } ?: 0, 100)
    val finished = plays.filter { it.complete }.mapTo(hashSetOf()) { it.key }
    milestones(catalog.completedAlbums(finished).size, 10, 50, 100)
    milestones(tracks.map { it.genre }.filter(String::isNotBlank).distinct().size, 10, 25)
    milestones(tracks.map { it.year }.filter { it > 0 }.distinct().size, 50)
    milestones(tracks.map { it.decade() }.filter(String::isNotBlank).distinct().size, 7)
    val times = qualified.map { it.event.startedAtMs.local(zone) }
    milestones(streaks(times.mapTo(sortedSetOf()) { it.toLocalDate() }).second, 7, 28, 90, 365)
    milestones(times.filter { it.hour < 9 }.distinctBy { it.toLocalDate() }.size, 30)
    milestones(times.filter { it.hour >= 21 }.distinctBy { it.toLocalDate() }.size, 30)
    milestones(times.distinctBy { it.hour }.size, 24)
    milestones(times.distinctBy { it.monthValue % 12 / 3 }.size, 4)
    milestones(counts.values.maxOrNull() ?: 0, 100, 500)
    milestones(maxOf(created, lists.size), 10)
    milestones((favorites + added.keys).size, 100)
    milestones(missions, 10, 500)
    return cards
}
