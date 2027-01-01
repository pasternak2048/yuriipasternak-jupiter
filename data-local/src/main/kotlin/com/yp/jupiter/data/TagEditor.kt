package com.yp.jupiter.data

import android.app.RecoverableSecurityException
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.room.withTransaction
import com.yp.jupiter.core.*
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

internal class TagEditor(context: Context, private val db: JupiterDatabase, private val audio: AudioFiles) {
    private val resolver = context.contentResolver
    private val root = File(context.noBackupFilesDir, "tag-originals")
    private val dao = db.catalog()
    private fun original(id: TrackId) = File(root, id.value.toString())
    private fun pending(id: TrackId) = File(root, "pending-" + id.value)
    suspend fun hasOriginal(id: TrackId) = withContext(Dispatchers.IO) { original(id).isFile }
    suspend fun edit(edit: TagEdit) = update(edit.track.id, edit)
    suspend fun restore(id: TrackId) = update(id, null)

    private suspend fun update(id: TrackId, edit: TagEdit?) = withContext(Dispatchers.IO) {
        db.catalogWriter.withLock {
            try {
                val row = dao.track(id.value) ?: return@withLock TagResult.Changed
                if (edit != null && row.row.artworkRevision != edit.track.artworkRevision)
                    return@withLock TagResult.Changed
                val sources = dao.candidates(id.value)
                val journal = pending(id)
                val interrupted = journal.isFile
                if (interrupted && edit != null) return@withLock TagResult.RecoveryNeeded
                val source = if (interrupted) {
                    val recorded = journal.readText()
                    sources.firstOrNull { it.uri == recorded }
                } else sources.firstOrNull { it.identityEvidence.isNotEmpty() &&
                    audio.evidence(it.uri) == it.identityEvidence }
                if (source == null) return@withLock TagResult.Changed
                val uri = Uri.parse(source.uri)
                require(uri.scheme == "content")
                try {
                    requireNotNull(resolver.openFileDescriptor(uri, "rw")).close()
                } catch (denied: SecurityException) {
                    if (Build.VERSION.SDK_INT >= 30 && uri.authority == MediaStore.AUTHORITY)
                        return@withLock TagResult.NeedPermission(source.uri)
                    throw denied
                }
                write(row, source, sources, edit)
            } catch (e: RecoverableSecurityException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                TagResult.Failed
            }
        }
    }

    private suspend fun write(row: CatalogRow, source: SourceRow, sources: List<SourceRow>, edit: TagEdit?): TagResult {
        val old = row.track()
        val uri = Uri.parse(source.uri)
        root.mkdirs()
        val backup = original(old.id)
        val journal = pending(old.id)
        val previous = File(root, "previous-" + old.id.value)
        val ext = old.fileName.substringAfterLast('.', "").lowercase()
        require(ext in setOf("mp3", "m4a", "mp4", "flac", "ogg", "opus", "oga", "wav", "aiff", "aac", "wma", "ape", "wv"))
        val staged = File(root, "stage-${old.id.value}.$ext")
        if (journal.isFile) {
            val prior = if (previous.exists()) previous else backup
            // After interruption only overwrite bytes attributable to this exact write.
            if (!matchesInterruptedWrite(uri, prior, staged)) return TagResult.Changed
            return withContext(NonCancellable) {
                try {
                    replace(uri, backup, backup.inputStream().digest())
                    publish(old, source, sources, backup.length())
                    journal.delete()
                    previous.delete()
                    staged.delete()
                    backup.delete()
                    TagResult.Saved
                } catch (_: Exception) {
                    TagResult.RecoveryNeeded
                }
            }
        }
        val before = previous
        try {
            requireNotNull(resolver.openInputStream(uri)).use { input ->
                before.outputStream().use { output ->
                    check(input.copyTo(output) > 0)
                    output.fd.sync()
                }
            }
            val priorDigest = before.inputStream().digest()
            if (edit == null) {
                check(backup.isFile)
                backup.copyTo(staged, overwrite = true)
            } else {
                before.copyTo(staged, overwrite = true)
                staged.applyTags(old, edit)
            }

            check(before.audioDigest().contentEquals(staged.audioDigest()))
            val targetDigest = staged.inputStream().digest()
            currentCoroutineContext().ensureActive()
            if (!requireNotNull(resolver.openInputStream(uri)).digest().contentEquals(priorDigest) ||
                audio.evidence(source.uri) != source.identityEvidence) return TagResult.Changed
            return withContext(NonCancellable) {
                val first = !backup.exists()
                if (first) check(before.renameTo(backup))
                journal.outputStream().use { it.write(source.uri.toByteArray()); it.fd.sync() }
                try {
                    replace(uri, staged, targetDigest)
                    publish(old, source, sources, staged.length())
                    journal.delete()
                    if (edit == null) backup.delete()
                    TagResult.Saved
                } catch (_: Exception) {
                    try {
                        replace(uri, if (first) backup else before, priorDigest)
                        journal.delete()
                        if (first) backup.delete()
                        TagResult.Failed
                    } catch (_: Exception) {
                        TagResult.RecoveryNeeded
                    }
                }
            }
        } finally {
            if (!journal.exists()) {
                staged.delete()
                before.delete()
            }
        }
    }

    private suspend fun publish(old: Track, source: SourceRow, sources: List<SourceRow>, size: Long) {
        val evidence = requireNotNull(audio.evidence(source.uri))
        val file = AudioFile(source.rootId, source.uri, source.locator, old.fileName, old.folder,
            old.mimeType, size, 0)
        val tags = requireNotNull(audio.metadata(file))
        val updated = tags.copy(trackId = old.id.value, addedAtMs = old.addedAtMs,
            folder = old.folder, fileName = old.fileName, artworkRevision = old.artworkRevision + 1)
        db.withTransaction {
            dao.putTracks(listOf(updated))
            dao.putSources(sources.filter { it.locator == source.locator }.map {
                it.copy(identityEvidence = evidence, sizeBytes = size, generation = null)
            })
        }
    }

    private fun matchesInterruptedWrite(uri: Uri, prior: File, staged: File): Boolean {
        val size = requireNotNull(resolver.openFileDescriptor(uri, "r")).use { it.statSize }
        if (size !in minOf(prior.length(), staged.length())..maxOf(prior.length(), staged.length())) return false
        requireNotNull(resolver.openInputStream(uri)).buffered().use { actual ->
            prior.inputStream().buffered().use { a ->
                staged.inputStream().buffered().use { b ->
                    var n = 0L
                    while (true) {
                        val byte = actual.read()
                        if (byte < 0) return n == size && n > 0
                        val old = a.read()
                        val new = b.read()
                        if (byte != old && byte != new) return false
                        n++
                    }
                }
            }
        }
    }

    private fun replace(uri: Uri, file: File, expected: ByteArray) {
        val descriptor = requireNotNull(resolver.openFileDescriptor(uri, "rw"))
        ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { out ->
            out.channel.position(0)
            file.inputStream().use { it.copyTo(out) }
            out.channel.truncate(file.length())
            out.fd.sync()
        }
        check(requireNotNull(resolver.openInputStream(uri)).digest().contentEquals(expected))
    }

    private fun InputStream.digest(): ByteArray = use {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65536)
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            hash.update(buffer, 0, n)
        }
        hash.digest()
    }
}
