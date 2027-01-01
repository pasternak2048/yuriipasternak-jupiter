package com.yp.jupiter.data

import android.content.ContentResolver
import android.net.Uri
import android.system.Os
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlinx.coroutines.CancellationException

// Called on demand on the IO dispatcher. Skip artwork and media payloads by offset.
internal fun embeddedLyrics(resolver: ContentResolver, uri: Uri): String? {
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
    return try {
        resolver.openAssetFileDescriptor(uri, "r")?.use { reader(it).read() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null // Permission revoked, file removed or non-seekable provider.
    }
}

private fun reader(fd: android.content.res.AssetFileDescriptor) = LyricsReader(fd.length) { offset, bytes ->
    var done = 0
    while (done < bytes.size) {
        val count = Os.pread(fd.fileDescriptor, bytes, done, bytes.size - done, fd.startOffset + offset + done)
        if (count <= 0) break
        done += count
    }
    done == bytes.size
}

internal fun id3Year(fd: android.content.res.AssetFileDescriptor): Int? =
    runCatching { reader(fd).read(yearOnly = true)?.let(::tagYear) }.getOrNull()

private const val MAX_TEXT = 512 * 1024
private fun ByteArray.byte(i: Int) = this[i].toInt() and 255
private fun ByteArray.int(i: Int) = ByteBuffer.wrap(this, i, 4).int
private fun ByteArray.syncSafe(i: Int) = (i until i + 4).fold(0) { value, index ->
    (value shl 7) or (byte(index) and 127)
}
private fun ByteArray.name(i: Int = 0) = String(this, i, 4, Charsets.ISO_8859_1)
private fun String.clean() = trim('\u0000', '\uFEFF').takeIf { it.isNotBlank() }

internal class LyricsReader(
    private val length: Long,
    private val fetch: (Long, ByteArray) -> Boolean,
) {
    private var budget = 2 * 1024 * 1024
    private var reads = 4096

    private fun bytes(offset: Long, size: Int): ByteArray? {
        if (--reads < 0 || size !in 1..budget || offset < 0 || offset > length - size) return null
        budget -= size
        return ByteArray(size).takeIf { fetch(offset, it) }
    }

    fun read(yearOnly: Boolean = false): String? {
        val header = bytes(0, 10) ?: return null
        return when {
            header.name().startsWith("ID3") -> id3(header, yearOnly)
            yearOnly -> null
            header.name() == "fLaC" -> flac()
            header.name() == "OggS" -> ogg()
            header.name(4) == "ftyp" -> atoms(0, length, 0)
            else -> null
        }
    }

    private fun id3(header: ByteArray, yearOnly: Boolean): String? {
        val version = header.byte(3)
        if (version !in 3..4) return null
        val end = 10L + header.syncSafe(6)
        var pos = 10L
        if (header.byte(5) and 64 != 0) {
            val ext = bytes(pos, 4) ?: return null
            pos += if (version == 4) ext.syncSafe(0).toLong() else 4L + ext.int(0)
        }
        var plain: String? = null
        while (pos + 10 <= end) {
            val frame = bytes(pos, 10) ?: break
            val size = if (version == 4) frame.syncSafe(4) else frame.int(4)
            pos += 10
            if (size <= 0 || pos + size > end || frame[0].toInt() == 0) break
            val type = frame.name()
            if (yearOnly) {
                if ((type == "TDRC" || type == "TYER") && size in 5..128) {
                    val data = bytes(pos, size) ?: return null
                    val charset = when (data.byte(0)) {
                        1 -> Charsets.UTF_16
                        2 -> Charsets.UTF_16BE
                        else -> Charsets.UTF_8
                    }
                    return String(data, 1, size - 1, charset)
                }
                pos += size
                continue
            }
            if ((type == "SYLT" || type == "USLT") && size in 6..MAX_TEXT && frame.byte(9) == 0) {
                val text = bytes(pos, size)?.lyricsFrame(type == "SYLT")
                if (text != null) {
                    if (type == "SYLT" || text.contains(Regex("""\[\d+:\d{2}"""))) return text
                    if (plain == null) plain = text
                }
            }
            pos += size
        }
        return plain
    }

    private fun flac(): String? {
        var pos = 4L
        while (true) {
            val block = bytes(pos, 4) ?: return null
            val size = block.int(0) and 0xffffff
            pos += 4
            if (block.byte(0) and 127 == 4) return bytes(pos, size)?.comments(0)
            if (block.byte(0) and 128 != 0) return null
            pos += size
        }
    }

    // The comment packet follows the identification packet and can span Ogg pages.
    private fun ogg(): String? {
        var pos = 0L
        var skipFirst = true
        val packet = ByteArrayOutputStream()
        while (true) {
            val page = bytes(pos, 27) ?: return null
            if (page.name() != "OggS") return null
            val sizes = bytes(pos + 27, page.byte(26)) ?: return null
            pos += 27 + sizes.size
            val payload = bytes(pos, sizes.sumOf { it.toInt() and 255 }) ?: return null
            pos += payload.size
            var cursor = 0
            for (segment in sizes) {
                val size = segment.toInt() and 255
                if (!skipFirst) packet.write(payload, cursor, size)
                cursor += size
                if (size == 255) continue
                if (!skipFirst) {
                    val data = packet.toByteArray()
                    if (data.size < 8) return null
                    return when (String(data, 0, 8, Charsets.US_ASCII)) {
                        "OpusTags" -> data.comments(8)
                        else -> if (String(data, 0, 7, Charsets.US_ASCII) == "\u0003vorbis") data.comments(7) else null
                    }
                }
                skipFirst = false
            }
        }
    }

    private fun atoms(start: Long, end: Long, depth: Int): String? {
        var pos = start
        while (pos <= end - 8) {
            val header = bytes(pos, 8) ?: return null
            val size = header.int(0).toLong() and 0xffffffffL
            if (size !in 8..(end - pos)) return null
            val type = header.name(4)
            if (type == "data" && depth == 5 && size in 17L..(MAX_TEXT + 16L)) {
                return bytes(pos + 16, size.toInt() - 16)?.toString(Charsets.UTF_8)?.clean()
            }
            if (type == atomPath.getOrNull(depth)) {
                atoms(pos + if (type == "meta") 12 else 8, pos + size, depth + 1)?.let { return it }
            }
            pos += size
        }
        return null
    }
}

private val atomPath = listOf("moov", "udta", "meta", "ilst", "©lyr")

private fun ByteArray.comments(offset: Int): String? {
    val buffer = ByteBuffer.wrap(this, offset, size - offset).order(ByteOrder.LITTLE_ENDIAN)
    if (buffer.remaining() < 8) return null
    val vendor = buffer.int
    if (vendor !in 0..buffer.remaining() - 4) return null
    buffer.position(buffer.position() + vendor)
    var plain: String? = null
    repeat(buffer.int.coerceIn(0, 4096)) {
        if (buffer.remaining() < 4) return plain
        val count = buffer.int
        if (count !in 0..buffer.remaining()) return plain
        val start = buffer.position()
        buffer.position(start + count)
        if (count > MAX_TEXT) return@repeat
        val comment = String(this, start, count, Charsets.UTF_8)
        val key = comment.substringBefore('=').uppercase(Locale.ROOT)
        if (key == "LYRICS" || key == "SYNCEDLYRICS" || key == "UNSYNCEDLYRICS") {
            val text = comment.substringAfter('=', "").clean() ?: return@repeat
            if (key != "UNSYNCEDLYRICS") return text
            plain = text
        }
    }
    return plain
}

private fun ByteArray.lyricsFrame(timed: Boolean): String? {
    val charset = when (byte(0)) {
        0 -> Charsets.ISO_8859_1
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> return null
    }
    val width = if (byte(0) in 1..2) 2 else 1
    var cursor = if (timed) 6 else 4
    fun terminated(): String? {
        val start = cursor
        while (cursor + width <= size) {
            cursor += width
            if (byte(cursor - 1) == 0 && byte(cursor - width) == 0) {
                return String(this, start, cursor - start - width, charset)
            }
        }
        return null
    }
    terminated() ?: return null // Content description
    if (!timed) return String(this, cursor, size - cursor, charset).clean()
    if (byte(4) != 2 || byte(5) !in 0..1) return null // Only millisecond timestamps.
    val lines = StringBuilder()
    var entries = 0
    while (cursor < size && ++entries <= 8192) {
        val line = terminated() ?: return null
        if (cursor + 4 > size) return null
        val ms = int(cursor)
        cursor += 4
        if (ms < 0) return null
        if (line.isNotBlank()) {
            lines.append(String.format(Locale.ROOT, "[%02d:%02d.%03d]", ms / 60000, ms / 1000 % 60, ms % 1000))
                .appendLine(line.trim().replace('\n', ' ').replace('\r', ' '))
        }
    }
    return lines.toString().trimEnd().clean()
}
