package com.yp.jupiter.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract as Docs
import android.provider.MediaStore
import android.util.AtomicFile
import com.yp.jupiter.core.*
import java.io.File

private const val LIMIT = 512 * 1024
private val stamp = Regex("""\[(\d{1,5}):([0-5]\d)(?:[.:](\d{1,3}))?]""")
private val offsetTag = Regex("""(?i)\[offset:\s*([+-]?\d{1,8})\s*]""")
private val metadata = Regex("""(?i)^\[(ar|ti|al|au|by|length|re|ve|offset):.*]$""")
private val wordTime = Regex("""<\d+:\d\d[.]\d{1,3}>""")

internal fun parseLyrics(raw: String): Lyrics {
    val empty = Lyrics(emptyList())
    if (raw.length > LIMIT || '\u0000' in raw) return empty
    val offset = offsetTag.find(raw)?.groupValues?.get(1)?.toLong() ?: 0L
    val timed = sortedMapOf<Long, MutableList<String>>()
    val plain = mutableListOf<LyricLine>()
    var count = 0
    var budget = LIMIT
    for (row in raw.removePrefix("\uFEFF").lineSequence()) {
        val line = row.trim()
        if (line.isBlank() || metadata.matches(line)) continue
        if (line.length > 4096 || ++count > 10000) return empty
        val text = line.replace(stamp, "").replace(wordTime, "").trim()
        if (!stamp.containsMatchIn(line)) {
            plain.add(LyricLine(null, line))
            continue
        }
        for (match in stamp.findAll(line)) {
            budget -= text.length + 1
            if (budget < 0 || ++count > 20000) return empty
            val (min, sec, fraction) = match.destructured
            val ms = min.toLong() * 60000 + sec.toLong() * 1000 + fraction.padEnd(3, '0').toLong()
            timed.getOrPut((ms - offset).coerceAtLeast(0)) { mutableListOf() }.add(text)
        }
    }
    if (timed.values.none { texts -> texts.any { it.isNotEmpty() } }) return Lyrics(plain)
    return Lyrics(timed.map { (time, texts) -> LyricLine(time, texts.distinct().joinToString("\n")) })
}

internal class LocalLyrics(private val context: Context) {
    private val resolver = context.contentResolver
    private fun file(id: TrackId) = AtomicFile(File(context.filesDir, "lyrics/" + id.value + ".lrc"))

    fun save(id: TrackId, source: String?): Boolean = runCatching {
        val target = file(id)
        if (source == null) {
            target.delete()
            return !target.baseFile.exists()
        }
        val text = read(Uri.parse(source)) ?: return false
        if (parseLyrics(text).lines.firstOrNull()?.timeMs == null) return false
        target.baseFile.parentFile?.mkdirs()
        val out = target.startWrite()
        try {
            out.write(text.toByteArray())
            target.finishWrite(out)
        } catch (e: Exception) {
            target.failWrite(out)
            throw e
        }
        true
    }.getOrDefault(false)

    private val delays by lazy { context.getSharedPreferences("lyrics_timing", Context.MODE_PRIVATE) }

    fun saveDelay(id: TrackId, delayMs: Int): Boolean {
        require(delayMs in -5000..5000)
        val key = id.value.toString()
        return delays.edit().apply {
            if (delayMs == 0) remove(key) else putInt(key, delayMs)
        }.commit()
    }

    fun load(id: TrackId, name: String, sources: List<String>): Lyrics =
        readSheet(id, name, sources).copy(delayMs = delays.getInt(id.value.toString(), 0))

    private fun readSheet(id: TrackId, name: String, sources: List<String>): Lyrics {
        runCatching { file(id).readFully().toString(Charsets.UTF_8) }.getOrNull()?.let {
            return parseLyrics(it).copy(imported = true)
        }
        val uris = sources.map(Uri::parse).filter { it.scheme == "content" }
        val sibling = name.substringBeforeLast('.') + ".lrc"
        var plain = Lyrics(emptyList())
        for (uri in uris) {
            val text = runCatching { sibling(uri, sibling)?.let(::read) }.getOrNull() ?: continue
            val result = parseLyrics(text)
            if (result.lines.firstOrNull()?.timeMs != null) return result
            if (result.lines.isNotEmpty()) plain = result
        }
        for (uri in uris) {
            val text = runCatching { embeddedLyrics(resolver, uri) }.getOrNull() ?: continue
            val result = parseLyrics(text)
            if (result.lines.isNotEmpty()) return result
        }
        return plain
    }

    private fun read(uri: Uri): String? {
        if (uri.scheme != "content") return null
        val bytes = resolver.openInputStream(uri)?.buffered()?.use { input ->
            val buf = ByteArray(LIMIT + 1)
            var n = 0
            while (n < buf.size) {
                val read = input.read(buf, n, buf.size - n)
                if (read <= 0) break
                n += read
            }
            if (n > LIMIT) return null
            buf.copyOf(n)
        } ?: return null
        val bom = bytes.take(2).map { it.toInt() and 255 }
        return if (bom == listOf(255,254) || bom == listOf(254,255)) bytes.toString(Charsets.UTF_16)
            else bytes.decodeToString(throwOnInvalidSequence = true)
    }

    private fun sibling(uri: Uri, name: String): Uri? {
        if (Docs.isTreeUri(uri)) {
            val parent = Docs.findDocumentPath(resolver, uri)?.path?.dropLast(1)?.lastOrNull() ?: return null
            val children = Docs.buildChildDocumentsUriUsingTree(uri, parent)
            resolver.query(children, arrayOf(Docs.Document.COLUMN_DOCUMENT_ID, Docs.Document.COLUMN_DISPLAY_NAME),
                null, null, null)?.use {
                while (it.moveToNext()) if (name.equals(it.getString(1), true))
                    return Docs.buildDocumentUriUsingTree(uri, it.getString(0))
            }
        } else if (uri.authority == MediaStore.AUTHORITY) {
            val path = resolver.query(uri, arrayOf("relative_path"), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: return null
            val files = MediaStore.Files.getContentUri(MediaStore.getVolumeName(uri))
            resolver.query(files, arrayOf("_id"), "relative_path=? AND _display_name=? COLLATE NOCASE",
                arrayOf(path, name), null)?.use {
                if (it.moveToFirst()) return android.content.ContentUris.withAppendedId(files, it.getLong(0))
            }
        }
        return null
    }
}
