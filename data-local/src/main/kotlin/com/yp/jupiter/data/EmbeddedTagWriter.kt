package com.yp.jupiter.data

import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.ParcelFileDescriptor
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import com.yp.jupiter.core.TagEdit
import com.yp.jupiter.core.Track
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest

// TagLib owns and closes the descriptor. Only the private staging file is passed to JNI.
private fun File.handle() = ParcelFileDescriptor.open(this, ParcelFileDescriptor.MODE_READ_WRITE).detachFd()

internal fun File.applyTags(old: Track, edit: TagEdit) {
    val track = edit.track
    val properties = requireNotNull(TagLib.getMetadata(handle(), false)).propertyMap
    val changes = mutableMapOf<String, String>()
    fun field(key: String, before: String, after: String) {
        if (before == after) return
        require('\u0000' !in after && after.length <= 8192)
        val value = after.trim()
        changes[key] = value
        if (value.isEmpty()) properties.remove(key) else properties[key] = arrayOf(value)
    }
    fun number(key: String, before: Int, after: Int) {
        if (before == after) return
        val suffix = properties[key]?.firstOrNull()?.substringAfter('/', "")?.takeIf { it.isNotEmpty() }
        field(key, before.toString(), if (after == 0) "" else after.toString() + (suffix?.let { "/$it" } ?: ""))
    }
    field("TITLE", if (old.titleMissing) "" else old.title, if (track.titleMissing) "" else track.title)
    field("ARTIST", old.artist, track.artist)
    field("ALBUM", old.album, track.album)
    field("ALBUMARTIST", old.albumArtist, track.albumArtist)
    field("GENRE", old.genre, track.genre)
    field("DATE", old.year.toString(), if (track.year > 0) track.year.toString() else "")
    number("TRACKNUMBER", old.trackNumber, track.trackNumber)
    number("DISCNUMBER", old.discNumber, track.discNumber)
    if (changes.isNotEmpty()) check(TagLib.savePropertyMap(handle(), properties))
    edit.artwork?.let { bytes ->
        require(bytes.size <= 5 * 1024 * 1024)
        val pictures = if (bytes.isEmpty()) emptyArray() else {
            val others = TagLib.getPictures(handle()).filterNot { it.pictureType == "Front Cover" }
            arrayOf(Picture(bytes, "", "Front Cover", "image/jpeg"), *others.toTypedArray())
        }
        check(TagLib.savePictures(handle(), pictures))
        if (bytes.isEmpty() && extension in setOf("m4a", "mp4")) removeEmptyCoverAtom()
        check(TagLib.getFrontCover(handle())?.data.contentEquals(bytes.takeIf { it.isNotEmpty() }))
    }
    val written = requireNotNull(TagLib.getMetadata(handle(), false)).propertyMap
    changes.forEach { (key, value) ->
        check(written[key]?.firstOrNull().orEmpty() == value) { "Tag verification failed for $key" }
    }
}

// TagLib leaves a header-only covr on removal. Android rejects the entire MP4.
// Reclaim its eight bytes as padding outside ilst, keeping all media offsets intact.
private fun File.removeEmptyCoverAtom() = java.io.RandomAccessFile(this, "rw").use { file ->
    var start = 0L
    var end = file.length()
    var list = 0L
    for (type in listOf("moov", "udta", "meta", "ilst", "covr")) {
        while (true) {
            if (end - start < 8) return@use
            file.seek(start)
            val size = file.readInt().toLong() and 0xffffffffL
            val name = file.readInt()
            if (size !in 8..(end - start)) return@use
            if (name == ByteBuffer.wrap(type.toByteArray()).int) {
                if (type == "covr") {
                    if (size != 8L) return@use
                    val buffer = ByteArray(65536)
                    var dest = start
                    while (dest + 8 < end) {
                        val n = minOf(buffer.size.toLong(), end - dest - 8).toInt()
                        file.seek(dest + 8)
                        file.readFully(buffer, 0, n)
                        file.seek(dest)
                        file.write(buffer, 0, n)
                        dest += n
                    }
                    file.seek(end - 8)
                    file.writeInt(8)
                    file.writeBytes("free")
                    file.seek(list)
                    file.writeInt((end - list - 8).toInt())
                    return@use
                }
                if (type == "ilst") list = start
                end = start + size
                start += if (type == "meta") 12 else 8
                break
            }
            start += size
        }
    }
}

// Hash the compressed audio packets, excluding the container and tags. Never transcode.
internal fun File.audioDigest(): ByteArray {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(absolutePath)
        val index = (0 until extractor.trackCount).single {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        }
        extractor.selectTrack(index)
        val digest = MessageDigest.getInstance("SHA-256")
        val packet = ByteBuffer.allocateDirect(1024 * 1024)
        check(extractor.sampleSize > 0)
        while (extractor.sampleSize >= 0) {
            packet.clear()
            val n = extractor.readSampleData(packet, 0)
            check(n >= 0)
            packet.position(0)
            packet.limit(n)
            digest.update(packet)
            if (!extractor.advance()) break
        }
        return digest.digest()
    } finally {
        extractor.release()
    }
}
