package com.yp.jupiter.data

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import com.yp.jupiter.core.BackupExtras
import com.yp.jupiter.core.ReplayGainMode
import com.yp.jupiter.core.SoundSettings
import com.yp.jupiter.core.TransitionSettings
import com.yp.jupiter.core.UserSettings
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

private const val MAX_BYTES = 48 * 1024 * 1024
private const val MAX_ROWS = 200_000

// A versioned fixed-order document with compact positional rows. Stream history rather
// than constructing a second in-memory JSON tree for long-lived libraries.
internal fun writeBackup(output: OutputStream, data: BackupData) {
    val ids = data.referencedIds().withIndex().associate { it.value to it.index.toLong() }
    val tracks = data.tracks.filter { it.trackId in ids }
    require(tracks.size == ids.size && data.lists.size <= 10_000)
    require(tracks.size <= MAX_ROWS && data.events.size <= MAX_ROWS)
    val bounded = object : OutputStream() {
        var left = MAX_BYTES
        override fun write(b: Int) {
            require(left-- > 0)
            output.write(b)
        }
        override fun write(b: ByteArray, off: Int, len: Int) {
            require(len <= left)
            left -= len
            output.write(b, off, len)
        }
        override fun flush() = output.flush()
    }
    val json = JsonWriter(OutputStreamWriter(bounded, StandardCharsets.UTF_8).buffered())
    with(json) {
        beginObject()
        name("jupiter").value(2L)
        val settings = data.settings
        val mix = settings.transitions
        val extras = data.extras
        val sound = extras.sound
        name("settings").beginArray()
        value(settings.lightTheme).value(settings.accent.toLong()).value(settings.visualizationEnabled)
        value(mix.gapless).value(mix.crossfade).value(mix.seconds.toLong())
        value(sound.replayGain.name).value(sound.preventClipping).value(sound.equalizer)
        sound.bands.forEach { value(it.toLong()) }
        value(extras.language).value(extras.followSystem)
        endArray()
        name("folders").beginArray()
        extras.folders.forEach { value(it) }
        endArray()
        name("orders").beginArray()
        extras.orders.forEach { (key, order) -> beginArray().value(key).value(order).endArray() }
        endArray()
        name("tracks").beginArray()
        tracks.forEach { row ->
            beginArray().value(ids.getValue(row.trackId)).value(row.folder).value(row.fileName)
                .value(row.title).value(row.artist).value(row.album).value(row.durationMs).value(row.sample).endArray()
        }
        endArray()
        name("favorites").beginArray()
        data.favorites.forEach { beginArray().value(ids.getValue(it.trackId)).value(it.addedAtMs).endArray() }
        endArray()
        name("playlists").beginArray()
        data.lists.forEach { list ->
            beginArray().value(list.row.name).value(list.row.createdAtMs).beginArray()
            list.tracks.forEach { value(ids.getValue(it)) }
            endArray().endArray()
        }
        endArray()
        name("events").beginArray()
        data.events.forEach { row ->
            beginArray().value(row.playId).value(row.entryId).value(ids.getValue(row.trackId))
                .value(row.startedAtMs).value(row.listenedMs).value(row.durationMs)
                .value(row.qualified).value(row.positionMs)
                .value(row.finished).value(row.shuffled).value(row.interrupted).endArray()
        }
        endArray()
        endObject()
        flush()
    }
}

private fun JsonReader.field(name: String) = require(nextName() == name)

private fun JsonReader.text(max: Int = 4096): String {
    require(peek() == JsonToken.STRING)
    return nextString().also { require(it.length <= max && '\u0000' !in it) }
}

private fun JsonReader.number(min: Long = 0, max: Long = Long.MAX_VALUE): Long {
    require(peek() == JsonToken.NUMBER)
    return nextString().toLong().also { require(it in min..max) }
}

private inline fun <T> JsonReader.list(limit: Int = MAX_ROWS, read: () -> T): List<T> {
    beginArray()
    val items = mutableListOf<T>()
    while (hasNext()) {
        require(items.size < limit)
        items.add(read())
    }
    endArray()
    return items
}

private inline fun <T> JsonReader.row(read: () -> T): T {
    beginArray()
    val item = read()
    endArray()
    return item
}

internal fun readBackup(input: InputStream): BackupData {
    val bounded = object : FilterInputStream(input) {
        var left = MAX_BYTES
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = super.read(b, off, minOf(len, left + 1))
            if (count > 0) left -= count
            require(left >= 0)
            return count
        }
    }
    val reader = JsonReader(java.io.InputStreamReader(bounded, StandardCharsets.UTF_8.newDecoder()))
    return with(reader) {
        beginObject()
        field("jupiter")
        val version = number(min = 1, max = 2)
        field("settings")
        beginArray()
        val light = nextBoolean()
        val accent = number(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
        val visual = nextBoolean()
        val mix = TransitionSettings(nextBoolean(), nextBoolean(), number(1, 12).toInt())
        val sound = SoundSettings(ReplayGainMode.valueOf(text(16)), nextBoolean(), nextBoolean(),
            List(5) { number(-12, 12).toInt() })
        val language = text(2).also { require(it in setOf("", "uk", "en")) }
        val follow = nextBoolean()
        endArray()
        field("folders")
        val folders = list { text().also { require(it.isNotBlank()) } }.toSet()
        field("orders")
        val orders = list(32) { row { text(64) to text(64) } }.toMap()
        field("tracks")
        val tracks = list {
            row { TrackReference(number(), text(), text(), text(), text(), text(), number(), text(256)) }
        }
        val refs = tracks.mapTo(mutableSetOf()) { it.trackId }
        require(refs.size == tracks.size)
        field("favorites")
        val favorites = list { row { FavoriteRow(number(), number()) } }
        require(favorites.mapTo(mutableSetOf()) { it.trackId }.size == favorites.size)
        field("playlists")
        val names = mutableSetOf<String>()
        val lists = list(10_000) {
            row {
                val name = text().trim()
                val key = requireNotNull(playlistNameKey(name))
                require(names.add(key))
                val playlist = PlaylistRow(name = name, nameKey = key, createdAtMs = number())
                val members = list { number() }
                require(members.toSet().size == members.size)
                SavedPlaylist(playlist, members)
            }
        }
        field("events")
        val plays = mutableSetOf<String>()
        val events = list {
            row {
                val id = text(128)
                require(id.isNotBlank() && plays.add(id))
                PlayRow(id, text(128).also { require(it.isNotBlank()) }, number(), number(),
                    number(max = Long.MAX_VALUE / MAX_ROWS), number(), nextBoolean(), number(),
                    finished = version >= 2 && nextBoolean(),
                    shuffled = version >= 2 && nextBoolean(),
                    interrupted = version == 1L || nextBoolean())
            }
        }
        endObject()
        require(peek() == JsonToken.END_DOCUMENT)
        BackupData(tracks, favorites, lists, events, UserSettings(light, accent, mix, visual),
            BackupExtras(sound, language, follow, folders, orders)).also { require(it.referencedIds() == refs) }
    }
}
