package com.yp.jupiter.core

import java.net.URI
import java.text.Normalizer
import java.util.Locale

data class PlaylistPreview(val name: String, val tracks: List<TrackId>, val skipped: Int)

object M3u {
    const val MAX_BYTES = 8 * 1024 * 1024
    private val scheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private val drive = Regex("^[a-zA-Z]:/")
    private val removable = Regex("^[a-fA-F0-9]{4}-[a-fA-F0-9]{4}/")
    private fun key(path: String) = Normalizer.normalize(path, Normalizer.Form.NFC).lowercase(Locale.ROOT)
    private fun path(track: Track) = (track.folder.trim('/') + "/" + track.fileName).trimStart('/')

    private fun localPath(entry: String): String? {
        val raw = entry.replace('\\', '/')
        if (raw.startsWith("//")) return null
        if (drive.containsMatchIn(raw)) return raw.drop(3)
        if (!scheme.containsMatchIn(raw)) return raw
        if (!raw.startsWith("file:", true)) return null
        val uri = runCatching { URI(raw.replace(" ", "%20")) }.getOrNull() ?: return null
        return uri.path?.takeIf { uri.authority == null || uri.authority.equals("localhost", true) }
    }

    private fun normalize(path: String): String {
        val parts = ArrayDeque<String>()
        for (part in path.split('/')) when (part) {
            "", "." -> Unit
            ".." -> parts.removeLastOrNull()
            else -> parts.add(part)
        }
        return key(parts.joinToString("/"))
    }

    fun parse(bytes: ByteArray, fileName: String, library: List<Track>, directory: String? = null): PlaylistPreview {
        require(bytes.size <= MAX_BYTES)
        val text = try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (e: java.nio.charset.CharacterCodingException) {
            if (!fileName.endsWith(".m3u", ignoreCase = true)) throw e
            // Legacy M3U has no charset marker. Prefer the encoding matching more local paths.
            return listOf("windows-1252", "windows-1251").map {
                match(bytes.toString(charset(it)), fileName, library, directory)
            }.maxBy { it.tracks.size }
        }
        return match(text.removePrefix("\uFEFF"), fileName, library, directory)
    }

    private fun match(text: String, fileName: String, library: List<Track>, directory: String?): PlaylistPreview {
        require('\u0000' !in text)
        val available = library.filter { it.available && it.fileName.isNotBlank() }
        val byPath = available.groupBy { normalize(path(it)) }
        val byFile = available.groupBy { key(it.fileName) }
        val ids = linkedSetOf<TrackId>()
        var count = 0
        var name = fileName.substringBeforeLast('.')
        for (line in text.lineSequence()) {
            require(line.length <= 8192)
            val entry = line.trim()
            if (entry.startsWith("#PLAYLIST:", true)) name = entry.substringAfter(':').trim().ifBlank { name }
            if (entry.isEmpty() || entry.startsWith('#')) continue
            require(++count <= 100_000)
            val raw = localPath(entry) ?: continue
            val relative = raw.removePrefix("/storage/emulated/0/").removePrefix("/sdcard/").removePrefix("/storage/")
            val resolved = if (directory != null && !raw.startsWith('/')) normalize("$directory/$raw") else null
            val plain = normalize(relative)
            val matches = resolved?.let(byPath::get) ?: byPath[plain] ?: byFile[plain.substringAfterLast('/')] ?: continue
            val track = matches.singleOrNull() ?: matches.singleOrNull {
                val candidate = key(path(it))
                plain.endsWith("/$candidate") || candidate.endsWith("/$plain")
            }
            if (track != null) ids.add(track.id)
        }
        return PlaylistPreview(name.take(200), ids.toList(), count - ids.size)
    }

    fun encode(name: String, tracks: List<Track>, directory: String? = null): ByteArray {
        fun clean(s: String) = s.replace('\n', ' ').replace('\r', ' ')
        val text = buildString {
            appendLine("#EXTM3U")
            appendLine("#PLAYLIST:" + clean(name))
            for (track in tracks) {
                val local = path(track)
                require(track.fileName.isNotBlank() && clean(local) == local && '\u0000' !in local)
                appendLine("#EXTINF:" + track.durationMs / 1000 + "," + clean(track.artist + " - " + track.title))
                val target = when {
                    removable.containsMatchIn(local) -> "/storage/$local"
                    directory == null -> "/storage/emulated/0/$local"
                    else -> {
                        val parent = directory.split('/').filter { it.isNotEmpty() }
                        val parts = local.split('/')
                        val common = parent.indices.takeWhile { it < parts.lastIndex && parent[it] == parts[it] }.size
                        "../".repeat(parent.size - common) + parts.drop(common).joinToString("/")
                    }
                }
                appendLine(if (target.startsWith('#') || scheme.containsMatchIn(target)) "./$target" else target)
                require(length <= MAX_BYTES)
            }
        }
        return text.toByteArray().also { require(it.size <= MAX_BYTES) }
    }
}
