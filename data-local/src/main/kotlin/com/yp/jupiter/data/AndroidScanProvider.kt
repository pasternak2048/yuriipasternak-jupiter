package com.yp.jupiter.data

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.CancellationSignal
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val STORAGE_DOCUMENTS = "com.android.externalstorage.documents"
private const val DOWNLOAD_DOCUMENTS = "com.android.providers.downloads.documents"

internal class AndroidScanProvider(private val context: Context) : ScanProvider {
    private val resolver = context.contentResolver

    private fun canReadAudio(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun granted(tree: Uri): Boolean =
        resolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }

    override fun accessible(root: ScanRootRow): Boolean {
        val volumes = MediaStore.getExternalVolumeNames(context)
        val tree = root.treeUri?.let(Uri::parse) ?: return canReadAudio() && root.rootId in volumes
        if (!granted(tree)) return false
        return tree.authority != STORAGE_DOCUMENTS ||
            storageVolume(DocumentsContract.getTreeDocumentId(tree)) in volumes
    }

    override suspend fun retain(treeUri: String): ScanRootRow? {
        val tree = Uri.parse(treeUri)
        if (tree.scheme != ContentResolver.SCHEME_CONTENT || !DocumentsContract.isTreeUri(tree)) return null
        val existing = granted(tree)
        return try {
            resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            check(granted(tree))
            val documentId = DocumentsContract.getTreeDocumentId(tree)
            val uri = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
            val label = query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)) { cursor, _ ->
                check(cursor.moveToFirst() && cursor.getString(1) == Document.MIME_TYPE_DIR)
                cursor.getString(0)?.takeIf { it.isNotBlank() } ?: documentId
            }
            ScanRootRow("tree:${UUID.randomUUID()}", label, treeUri)
        } catch (failure: Exception) {
            if (!existing) release(treeUri)
            if (failure is CancellationException) throw failure
            null
        }
    }

    override fun release(treeUri: String) {
        try {
            resolver.releasePersistableUriPermission(Uri.parse(treeUri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Android can revoke the persisted grant before the user removes the root.
        }
    }

    override suspend fun inventory(known: List<ScanRootRow>): Inventory {
        val audioGranted = canReadAudio()
        val mounted = if (audioGranted) MediaStore.getExternalVolumeNames(context) else emptySet()
        val roots = mutableListOf<ScanRootRow>()
        val files = mutableListOf<AudioFile>()
        for (volume in mounted) {
            currentCoroutineContext().ensureActive()
            val root = if (Build.VERSION.SDK_INT >= 30) {
                ScanRootRow(
                    rootId = volume, label = volume,
                    providerVersion = MediaStore.getVersion(context, volume) ?: throw InventoryChanged(),
                    generation = MediaStore.getGeneration(context, volume),
                )
            } else ScanRootRow(volume, volume, providerVersion = MediaStore.getVersion(context))
            roots += root
            readVolume(root, files)
        }
        val mediaById = files.associateBy { it.uri.substringAfterLast('/') }
        for (root in known) {
            currentCoroutineContext().ensureActive()
            if (root.treeUri == null) {
                if (root.rootId !in mounted) roots += root.copy(available = false)
            } else {
                val folder = root.copy(available = accessible(root))
                roots += folder
                if (folder.available) readFolder(folder, files, mediaById)
            }
        }
        return Inventory(
            roots.sortedBy { it.rootId },
            files.sortedWith(compareBy(AudioFile::rootId, AudioFile::uri)),
            permissionRequired = !audioGranted && roots.none { it.available },
        )
    }

    internal suspend fun readVolume(root: ScanRootRow, files: MutableList<AudioFile>) {
        val collection = Media.getContentUri(root.rootId)
        val columns = mutableListOf(
            Media._ID, Media.DISPLAY_NAME, Media.RELATIVE_PATH, Media.MIME_TYPE,
            Media.SIZE, Media.DATE_MODIFIED, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.DURATION, Media.YEAR,
        )
        // Match the top-level Music directory and descendants only. Explicit trees are independent.
        val musicPath = "${Environment.DIRECTORY_MUSIC}/%"
        var selection = "${Media.IS_PENDING} = 0 AND ${Media.RELATIVE_PATH} LIKE ? AND (${Media.IS_MUSIC} = 1 OR " +
            "(COALESCE(${Media.IS_NOTIFICATION},0) = 0 AND COALESCE(${Media.IS_ALARM},0) = 0 " +
            "AND COALESCE(${Media.IS_RINGTONE},0) = 0))"
        if (Build.VERSION.SDK_INT >= 30) {
            columns += Media.GENERATION_ADDED
            columns += Media.GENERATION_MODIFIED
            selection += " AND ${Media.IS_TRASHED} = 0"
        }
        // One lightweight inventory supplies both the live set and the per-row generation delta.
        query(collection, columns.toTypedArray(), selection, arrayOf(musicPath)) { cursor, signal ->
            while (cursor.moveToNext()) {
                signal.throwIfCanceled()
                val generation = if (Build.VERSION.SDK_INT >= 30) {
                    maxOf(cursor.getLong(11), cursor.getLong(12))
                } else null
                if (generation != null && generation > checkNotNull(root.generation)) throw InventoryChanged()
                val id = cursor.getLong(0)
                val name = cursor.getString(1) ?: id.toString()
                val path = cursor.getString(2).orEmpty().trim('/')
                files += AudioFile(
                    rootId = root.rootId,
                    uri = ContentUris.withAppendedId(collection, id).toString(),
                    locator = storagePath(root.rootId, "$path/$name"),
                    name = name, folder = folderName(root.rootId, path),
                    mimeType = cursor.getString(3).orEmpty(),
                    sizeBytes = cursor.getLong(4), modifiedAtMs = cursor.getLong(5) * 1_000L,
                    generation = generation, title = cursor.getString(6).orEmpty(),
                    artist = cursor.getString(7).orEmpty(), album = cursor.getString(8).orEmpty(),
                    durationMs = cursor.getLong(9), year = cursor.getInt(10).takeIf { it in 1000..9999 } ?: 0,
                )
            }
        }
    }

    private suspend fun readFolder(
        root: ScanRootRow,
        files: MutableList<AudioFile>,
        mediaById: Map<String, AudioFile>,
    ) {
        val tree = Uri.parse(checkNotNull(root.treeUri))
        val start = DocumentsContract.getTreeDocumentId(tree)
        val pending = ArrayDeque<Pair<String, String>>()
        pending.add(start to root.label)
        val seen = hashSetOf(start)
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
        )
        while (pending.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (parent, path) = pending.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            query(children, columns) { cursor, signal ->
                while (cursor.moveToNext()) {
                    signal.throwIfCanceled()
                    val id = cursor.getString(0) ?: throw IOException("Missing document ID")
                    if (!seen.add(id)) continue
                    val name = cursor.getString(1) ?: id.substringAfterLast('/')
                    val type = cursor.getString(2).orEmpty()
                    if (type == Document.MIME_TYPE_DIR) {
                        pending.add(id to "$path/$name")
                        continue
                    }
                    if (!isAudioDocument(type, name)) continue
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    val media = if (tree.authority == DOWNLOAD_DOCUMENTS && Build.VERSION.SDK_INT >= 31) {
                        MediaStore.getMediaUri(context, uri)?.lastPathSegment?.let(mediaById::get)
                    } else null
                    val storage = tree.authority == STORAGE_DOCUMENTS && ':' in id
                    val relative = id.substringAfter(':')
                    val volume = storageVolume(id)
                    val locator = if (storage) storagePath(volume, relative)
                    else media?.locator ?: "${tree.authority}:$id"
                    val folder = if (storage) folderName(volume, relative.substringBeforeLast('/', ""))
                    else media?.folder ?: path
                    files += AudioFile(
                        rootId = root.rootId, uri = uri.toString(), locator = locator, name = name,
                        folder = folder, mimeType = type, sizeBytes = cursor.getLong(3),
                        modifiedAtMs = cursor.getLong(4),
                    )
                }
            }
        }
    }

    private suspend fun <T> query(
        uri: Uri,
        columns: Array<String>,
        where: String? = null,
        args: Array<String>? = null,
        read: (Cursor, CancellationSignal) -> T,
    ): T = withSignal { signal ->
        val cursor = resolver.query(uri, columns, where, args, null, signal)
            ?: throw IOException("Incomplete media inventory")
        cursor.use {
            if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                it.extras.containsKey(DocumentsContract.EXTRA_ERROR)
            ) throw IOException("Partial provider inventory")
            read(it, signal)
        }
    }
}

private fun storageVolume(documentId: String): String =
    documentId.substringBefore(':').lowercase().let { if (it == "primary") MediaStore.VOLUME_EXTERNAL_PRIMARY else it }

private fun storagePath(volume: String, relative: String) = "$volume:${relative.trimStart('/')}"

private fun folderName(volume: String, path: String): String =
    if (volume == MediaStore.VOLUME_EXTERNAL_PRIMARY) path else "$volume/$path"

internal fun isAudioDocument(type: String, name: String): Boolean =
    type.startsWith("audio/") || type == "application/ogg" ||
        name.substringAfterLast('.', "").lowercase() in audioExtensions

private val audioExtensions = setOf("mp3", "flac", "ogg", "opus", "m4a", "aac", "wav", "aif", "aiff", "alac")
