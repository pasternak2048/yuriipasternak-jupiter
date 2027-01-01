package com.yp.jupiter.data

import android.content.ContentResolver
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import com.yp.jupiter.core.AudioQuality
import android.net.Uri
import android.os.CancellationSignal
import android.system.Os
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

internal suspend fun <T> withSignal(block: (CancellationSignal) -> T): T =
    suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        if (continuation.isActive) continuation.resumeWith(runCatching { block(signal) })
    }

/** Called only on IO dispatchers. Never give a string URL or file path to the media framework. */
internal class AndroidAudioFiles(private val resolver: ContentResolver) : AudioFiles {
    override suspend fun evidence(uri: String): String? = read(uri) { descriptor ->
        sampledIdentity(descriptor)
    }

    override suspend fun metadata(file: AudioFile): TrackRow? = retrieve(file.uri) { tags, fd ->
        fun tag(key: Int): String = tags.extractMetadata(key).cleanTag()
        val track = tag(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
        val disc = tag(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
        val title = tag(MediaMetadataRetriever.METADATA_KEY_TITLE)
        TrackRow(
            titleMissing = title.isBlank(),
            title = title
                .ifEmpty { file.title.cleanTag() }.ifEmpty { file.name.substringBeforeLast('.') },
            artist = tag(MediaMetadataRetriever.METADATA_KEY_ARTIST).ifEmpty { file.artist.cleanTag() },
            album = tag(MediaMetadataRetriever.METADATA_KEY_ALBUM).ifEmpty { file.album.cleanTag() },
            albumArtist = tag(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
            genre = tag(MediaMetadataRetriever.METADATA_KEY_GENRE),
            year = tagYear(tag(MediaMetadataRetriever.METADATA_KEY_YEAR))
                ?: tagYear(tag(MediaMetadataRetriever.METADATA_KEY_DATE))
                ?: (if (file.name.endsWith(".mp3", true)) id3Year(fd) else null)
                ?: file.year,
            folder = file.folder,
            durationMs = (tag(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull()
                ?.takeIf { it > 0 } ?: file.durationMs).coerceAtLeast(0),
            trackNumber = track.substringBefore('/').toIntOrNull()?.coerceAtLeast(0) ?: 0,
            discNumber = disc.substringBefore('/').toIntOrNull()?.coerceAtLeast(0) ?: 0,
            mimeType = tag(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).ifEmpty { file.mimeType },
            addedAtMs = 0, // First discovery time belongs to the successful publication.
        )
    }

    override suspend fun quality(uri: String): AudioQuality? {
        val stream = read(uri) { fd ->
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                (0 until extractor.trackCount).firstNotNullOfOrNull { index ->
                    val format = extractor.getTrackFormat(index)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: return@firstNotNullOfOrNull null
                    if (!mime.startsWith("audio/")) return@firstNotNullOfOrNull null
                    fun positive(key: String) = format.getInteger(key, 0).takeIf { it > 0 }
                    AudioQuality(codecName(mime), positive(MediaFormat.KEY_BIT_RATE),
                        positive(MediaFormat.KEY_SAMPLE_RATE), null, positive(MediaFormat.KEY_CHANNEL_COUNT))
                }
            } finally {
                extractor.release()
            }
        } ?: return null
        return retrieve(uri) { tags, _ ->
            fun number(key: Int) = tags.extractMetadata(key)?.toIntOrNull()?.takeIf { it > 0 }
            stream.copy(
                bitrate = stream.bitrate ?: number(MediaMetadataRetriever.METADATA_KEY_BITRATE),
                bitDepth = if (Build.VERSION.SDK_INT >= 31)
                    sourceDepth(stream.format, number(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE))
                else null,
            )
        } ?: stream
    }

    override suspend fun cover(uri: String, edge: Int): ByteArray? = retrieve(uri) { tags, _ ->
        val embedded = tags.embeddedPicture ?: return@retrieve null
        resizeCover(embedded, edge)
    }

    private suspend fun <T> retrieve(uri: String, block: (MediaMetadataRetriever, AssetFileDescriptor) -> T?): T? =
        read(uri) { descriptor ->
            val tags = MediaMetadataRetriever()
            try {
                tags.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                block(tags, descriptor)
            } finally {
                tags.release()
            }
        }

    private suspend fun <T> read(value: String, block: (AssetFileDescriptor) -> T?): T? {
        val uri = Uri.parse(value)
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return null
        return try {
            withSignal { signal ->
                resolver.openAssetFileDescriptor(uri, "r", signal)?.use { descriptor ->
                    if (descriptor.length <= 0) null else block(descriptor)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A malformed, inaccessible or replaced item is retried on the next manual scan.
            null
        }
    }
}

internal fun codecName(mime: String) = when (mime) {
    "audio/mpeg" -> "MP3"
    "audio/mp4a-latm" -> "AAC"
    "audio/raw" -> "PCM"
    "audio/x-flac" -> "FLAC"
    else -> mime.substringAfter('/').uppercase()
}

// A lossy codec's decoded PCM precision does not describe the source recording.
internal fun sourceDepth(codec: String, bits: Int?) = bits?.takeIf {
    it in 1..64 && (codec == "PCM" || codec == "FLAC" || codec == "ALAC")
}

private fun String?.cleanTag(): String =
    this?.trim()?.take(1_024)?.takeUnless { it.equals("<unknown>", ignoreCase = true) }.orEmpty()

/** Bounded content evidence for playback and scan reconciliation, independent of provider row IDs. */
internal fun sampledIdentity(descriptor: AssetFileDescriptor): String? {
    val fd = descriptor.fileDescriptor
    val length = descriptor.length
    if (length <= 0) return null
    val buffer = ByteArray(8 * 1_024)
    fun read(offset: Long, size: Int): Boolean {
        var count = 0
        while (count < size) {
            val bytes = Os.pread(fd, buffer, count, size - count, descriptor.startOffset + offset + count)
            if (bytes <= 0) return false
            count += bytes
        }
        return true
    }

    // ID3 changes at the front of an MP3 need not turn a tag edit into a replacement track.
    val start = if (length > 10 && read(0, 10) && String(buffer, 0, 3, Charsets.US_ASCII) == "ID3") {
        val bytes = (6..9).fold(0L) { n, index -> n * 128 + (buffer[index].toInt() and 127) }
        (10L + bytes).takeIf { it < length } ?: 0L
    } else 0L
    val size = length - start
    val window = minOf(buffer.size.toLong(), size).toInt()
    val digest = MessageDigest.getInstance("SHA-256")
    digest.update(size.toString().toByteArray())
    val span = size - window
    for (offset in longArrayOf(0, span / 4, span / 2, span - span / 4, span).distinct()) {
        if (!read(start + offset, window)) return null
        digest.update(buffer, 0, window)
    }
    return Base64.encodeToString(digest.digest(), Base64.NO_WRAP)
}

internal fun resizeCover(encoded: ByteArray, edge: Int): ByteArray? {
    if (edge !in 1..1_024 || encoded.size > 16 * 1_024 * 1_024) return null
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(encoded, 0, encoded.size, options)
    if (options.outWidth !in 1..32_768 || options.outHeight !in 1..32_768) return null
    val longest = maxOf(options.outWidth, options.outHeight)
    options.inJustDecodeBounds = false
    options.inSampleSize = Integer.highestOneBit((longest / edge).coerceAtLeast(1))
    val bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.size, options) ?: return null
    try {
        val ratio = minOf(1.0, edge.toDouble() / maxOf(bitmap.width, bitmap.height))
        val scaled = Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1), true,
        )
        try {
            val output = ByteArrayOutputStream()
            val format = if (scaled.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            return if (scaled.compress(format, 90, output)) output.toByteArray() else null
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    } finally {
        bitmap.recycle()
    }
}
