package com.yp.jupiter.core

import java.time.ZoneId
import kotlin.random.Random

/** Build metadata groups once per draw, never per playback tick. */
internal class ChallengeDraw(
    private val source: ChallengeEngine,
    private val start: Long,
    private val now: Long,
    private val zone: ZoneId,
    private val random: Random,
) {
    private val all = source.library.values.toList()
    private val artists by lazy { all.groupBy { it.artist }.filterKeys { it.isNotBlank() } }
    private val genres by lazy { all.groupBy { it.genre }.filterKeys { it.isNotBlank() } }
    private val albums by lazy { all.albums() }
    private val years by lazy { all.filter { it.year > 0 }.groupBy { it.year.toString() } }
    private val previous by lazy { source.plays.map { it.event }.filter { it.qualified && it.startedAtMs < start } }
    private val counts by lazy { previous.groupingBy { it.track.value }.eachCount() }
    private val last by lazy { previous.associate { it.track.value to it.startedAtMs } }
    private val fresh by lazy { all.filter { it.id.value !in counts } }
    private val date = now.local(zone).toLocalDate()
    private val lists = source.lists.values.toList()

    fun draw(weekly: Boolean, recent: List<ChallengeGoal>): List<ChallengeGoal> {
        if (all.isEmpty()) return emptyList()
        val pool = (1..60).map { (if (weekly) "W" else "D") + it.toString().padStart(2, '0') }
        val avoid = recent.map { it.id }.toSet()
        val slots = if (weekly) listOf(41..50, 1..20, 21..60) else listOf(31..60, 1..10, 11..40)
        val selected = mutableListOf<ChallengeGoal>()
        for (range in slots) {
            val candidates = pool.shuffled(random).sortedBy { (if (it in avoid) 2 else 0) +
                (if (it.drop(1).toInt() in range) 0 else 1) }
            val next = candidates.asSequence().filter { id -> selected.none { it.id == id } }
                .mapNotNull(::goal).firstOrNull { item ->
                    selected.none { prior -> item.tracks.isNotEmpty() && prior.tracks == item.tracks && item.target == prior.target }
                }
            if (next != null) selected += next
        }
        return selected
    }

    internal fun goal(id: String): ChallengeGoal? {
        if (all.isEmpty()) return null
        val week = id.startsWith("W")
        val end = (if (week) date.monday().plusDays(7) else date.plusDays(1)).start(zone)
        val remaining = end - now
        fun simple(n: Int, available: Int = all.size) =
            if (n in 1..available && remaining >= n * 1000L) ChallengeGoal(id, n.toLong()) else null
        fun time(ms: Long, possible: Boolean = true) =
            if (possible && remaining >= ms) ChallengeGoal(id, ms) else null
        fun pool(tracks: List<Track>, n: Int = 1, params: Map<String, String> = emptyMap()) =
            simple(n, tracks.size)?.copy(params = params, tracks = tracks.map { it.id.value })
        fun named(groups: Map<String, List<Track>>, name: String, n: Int = 1): ChallengeGoal? {
            val key = groups.filter { it.key.isNotBlank() && it.value.size >= n }.keys.toList().randomOrNull(random) ?: return null
            return pool(groups.getValue(key), n, mapOf(name to key))
        }
        fun pair(groups: Map<String, List<Track>>, name: String, n: Int): ChallengeGoal? {
            val keys = groups.filterValues { it.size >= n }.keys.shuffled(random)
            if (keys.size < 2) return null
            return simple(2 * n)?.copy(params = mapOf(name + "A" to keys[0], name + "B" to keys[1]))
        }
        fun top(groups: Map<String, List<Track>>, n: Int): List<Track> {
            val ranked = groups.values.map { rows -> rows to rows.sumOf { counts[it.id.value] ?: 0 } }
            return if (ranked.count { it.second > 0 } < n) emptyList()
                else ranked.sortedByDescending { it.second }.drop(n).flatMap { it.first }
        }
        fun stale(t: Track, days: Int) = last[t.id.value]?.let { it <= start - days * DAY } == true
        fun unheard(groups: Map<String, List<Track>>) = groups.filterValues { rows -> rows.all { it.id.value !in counts } }
        fun unseen(groups: Map<String, List<Track>>, n: Int) =
            unheard(groups).values.let { if (it.size >= n) pool(it.flatten(), n) else null }
        fun readyAlbum(rows: List<Track>) = rows.all { it.trackNumber > 0 } &&
            rows.distinctBy { it.discNumber to it.trackNumber }.size == rows.size
        fun album(rows: List<Track>, goal: Int) = pool(rows, goal, mapOf("album" to rows.first().album))
        fun interval(from: Int, until: Int) = if (now.local(zone).hour < until &&
            end > date.atTime(from, 0).atZone(zone).toInstant().toEpochMilli()) simple(1) else null
        val left = 8 - date.dayOfWeek.value
        return when (id) {
            "D01" -> pool(fresh)
            "D02" -> pool(fresh, 3)
            "D03", "W02" -> unseen(artists, if (week) 10 else 1)
            "D04", "W03" -> unseen(albums, if (week) 5 else 1)
            "D05", "W05" -> pool(all.filter { stale(it, 90) }, if (week) 10 else 1)
            "D06" -> listOf(30, 60, 120, 180, 365).shuffled(random).firstNotNullOfOrNull { days ->
                pool(all.filter { stale(it, days) }, params = mapOf("days" to days.toString()))
            }
            "D07" -> all.filter { it.id.value in counts }.groupBy { counts.getValue(it.id.value) }
                .minByOrNull { it.key }?.let { pool(it.value) }
            "D08", "W07" -> pool(all.filter { it.addedAtMs in (now - DAY * 7)..now }, if (week) 10 else 1)
            "D09" -> all.filter { it.addedAtMs > 0 }.groupBy { it.addedAtMs }.minByOrNull { it.key }?.let { pool(it.value) }
            "D10", "W04" -> unseen(genres, if (week) 3 else 1)
            "D11" -> named(artists, "artist")
            "D12", "W11" -> named(artists, "artist", if (week) 10 else 2)
            "D13" -> simple(3, artists.values.maxOfOrNull { it.size } ?: 0)
            "D14", "W12" -> simple(if (week) 30 else 5, artists.size)
            "D15", "W14" -> pair(artists, "artist", if (week) 5 else 1)
            "D16", "W06" -> artists.values.filter { rows ->
                rows.any { it.id.value in last } && rows.all { it.id.value !in last || stale(it, if (week) 60 else 30) }
            }.let { val n = if (week) 5 else 1; if (it.size >= n) pool(it.flatten(), n) else null }
            "D17" -> pool(top(artists, 10))
            "D18", "D55" -> named(all.groupBy { it.letter(id == "D55") }, "letter")
            "D19" -> simple(3, artists.size)
            "D20" -> named(fresh.groupBy { it.artist }, "artist")
            "D21" -> pool(all.filter { it.year in 1990..1999 })
            "D22", "D30", "W35" -> named(years, "year", if (week) 10 else if (id == "D30") 3 else 1)
            "D23", "W36" -> named(all.groupBy { it.decade() }, "decade", if (week) 20 else 1)
            "D24", "W34" -> simple(if (week) 5 else 3, years.keys.map { it.toInt() / 10 }.distinct().size)
            "D25" -> years.minByOrNull { it.key.toInt() }?.let { pool(it.value) }
            "D26" -> years.maxByOrNull { it.key.toInt() }?.let { pool(it.value) }
            "D27" -> pool(all.filter { it.year in 1..1999 })
            "D28" -> pool(all.filter { it.year >= 2000 })
            "D29", "W39" -> if (years.keys.map(String::toInt).span() >= (if (week) 40 else 20))
                ChallengeGoal(id, if (week) 40 else 20) else null
            "D31", "D35" -> {
                val n = if (id == "D35") 2 else 1
                albums.values.filter { it.size >= n }.randomOrNull(random)?.let { album(it, n) }
            }
            "D32", "D33", "D40" -> albums.values.filter(::readyAlbum).randomOrNull(random)?.let { rows ->
                val track = when (id) { "D32" -> rows.first(); "D33" -> rows.last(); else -> rows.random(random) }
                pool(listOf(track), params = mapOf("album" to track.album, "position" to track.trackNumber.toString()))
            }
            "D34", "W23" -> simple(if (week) 20 else 3, albums.size)
            "D36", "W32" -> named(genres, "genre", if (week) 25 else 1)
            "D37", "W31" -> simple(if (week) 7 else 3, genres.size)
            "D38" -> pool(top(genres, 3))
            "D39" -> pair(genres, "genre", 1)
            "D41" -> interval(6, 9)
            "D42" -> interval(12, 14)
            "D43" -> interval(18, 21)
            "D44" -> interval(21, 24)
            "D45", "W48" -> pool(all.filter { it.durationMs in 1L until (if (week) 180000L else 120000L) }, if (week) 15 else 1)
            "D46", "W47" -> pool(all.filter { it.durationMs > 360000 }, if (week) 10 else 1)
            "D47" -> time(HOUR / 4)
            "D48" -> time(HOUR / 2)
            "D49" -> time(HOUR / 3)
            "D50", "W49" -> {
                val n = if (week) 25 else 5
                simple(n, n).takeIf { all.any { it.durationMs in 1..remaining / n } }
            }
            "D51", "W54" -> named(all.groupBy { it.folder }, "folder", if (week) 20 else 1)
            "D52", "W52" -> lists.filter { week || it.second.size >= 3 }.randomOrNull(random)?.let { (name, ids) ->
                simple(if (week) ids.size else 3)?.copy(params = mapOf("playlist" to name), tracks = ids.toList())
            }
            "D53", "W55" -> pool(all.filter { it.id.value in source.favorites }, if (week) 25 else 3)
            "D54" -> pool(all.filterNot { it.id.value in source.favorites }, 5)
            "D56" -> pool(all.filter { it.lossless() })
            "D57" -> named(all.groupBy { it.formatName() }, "format")
            "D58" -> all.filter { it.artist.isNotBlank() && !it.titleMissing }.randomOrNull(random)?.let {
                pool(listOf(it), params = mapOf("track" to it.title, "artist" to it.artist))
            }
            "D59" -> pool(all.filter { it.id.value in source.favorites && stale(it, 30) })
            "D60" -> simple(5)
            "W01" -> pool(fresh, 20)
            "W08" -> simple(100)
            "W09" -> pool(all.filter { counts[it.id.value] == 1 }, 15)
            "W10" -> pool(top(all.groupBy { it.id.toString() }, 50), 30)
            "W13", "W27" -> {
                val n = if (id == "W13") 3 else 2
                named(artists.filterValues { it.albums().size >= n }, "artist")?.copy(target = n.toLong())
            }
            "W15" -> simple(7, minOf(left, artists.size))
            "W16" -> named(artists, "artist")?.copy(target = 2 * HOUR)?.takeIf { remaining >= it.target }
            "W17" -> named(artists, "artist")?.let { it.copy(target = it.tracks.size.toLong()) }
            "W18" -> top(artists, 20).let { if (it.distinctBy(Track::artist).size >= 10) pool(it, 10) else null }
            "W19" -> simple(10, artists.keys.mapNotNull { it.firstOrNull()?.takeIf(Char::isLetter)?.uppercase() }.distinct().size)
            "W20" -> named(genres.filterValues { rows -> rows.map { it.artist }.filter(String::isNotBlank).distinct().size >= 5 }, "genre")?.copy(target = 5)
            "W21", "W26" -> simple(if (id == "W21") 3 else 5, albums.size)
            "W22", "W28", "W29" -> when (id) {
                "W22" -> albums.values.filter(::readyAlbum)
                "W28" -> unheard(albums).values
                else -> albums.values
            }.filter { rows -> rows.sumOf { it.durationMs } <= remaining }.randomOrNull(random)?.let { album(it, it.size) }
            "W24", "W25" -> pool(albums.values.filter(::readyAlbum).map { if (id == "W24") it.first() else it.last() }, 5)
            "W30" -> pair(albums.values.mapNotNull { rows -> rows.map { it.genre }.distinct().singleOrNull() }
                .filter { it.isNotBlank() }.distinct().associateWith { genres.getValue(it) }, "genre", 1)
            "W33" -> top(genres, 1).let { rows -> time(2 * HOUR, rows.isNotEmpty())?.copy(tracks = rows.map { it.id.value }) }
            "W37" -> simple(15, years.size)
            "W38" -> simple(20).takeIf { all.count { it.year in 1..1999 } >= 10 && all.count { it.year >= 2000 } >= 10 }
            "W40" -> simple(9, 9).takeIf { artists.size >= 3 && genres.size >= 3 && years.keys.map { it.toInt() / 10 }.distinct().size >= 3 }
            "W41" -> time(10 * HOUR)
            "W42" -> simple(7, left)
            "W43", "W45" -> simple(5, left)
            "W44" -> simple(3, left - if (now.local(zone).hour >= 9) 1 else 0)
            "W46" -> time(3 * HOUR)
            "W50" -> simple(50)
            "W51" -> simple(5, lists.size)
            "W53" -> simple(10, all.map { it.folder }.filter(String::isNotBlank).distinct().size)
            "W56" -> pool(fresh.filterNot { it.id.value in source.favorites }, 5)
            "W57" -> time(2 * HOUR, all.any { it.lossless() })
            "W58" -> simple(3, all.map { it.formatName() }.filter(String::isNotBlank).distinct().size)
            "W59" -> {
                val previousWeek = date.monday().minusWeeks(1).start(zone)
                val count = previous.filter { it.startedAtMs in previousWeek until date.monday().start(zone) }.distinctBy { it.track }.size
                if (count > 0) simple(count + 1) else null
            }
            "W60" -> simple(5, artists.values.count { it.size >= 10 })
            else -> error("Unknown challenge $id")
        }
    }
}

internal fun List<Track>.albums() = filter { it.album.isNotBlank() }.groupBy { it.albumKey() }
    .mapValues { (_, rows) -> rows.sortedWith(compareBy(Track::discNumber, Track::trackNumber, { it.id.value })) }

internal fun List<Int>.span() = if (size < 2) 0 else max() - min()
