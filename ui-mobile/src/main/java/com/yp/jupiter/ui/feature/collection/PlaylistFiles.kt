package com.yp.jupiter.ui.feature.collection

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.*
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.ActionIcon
import com.yp.jupiter.ui.designsystem.components.CancelButton
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.DialogAction
import com.yp.jupiter.ui.designsystem.components.GroupDivider
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.components.slowMarquee
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

// Only Android's external storage provider defines primary: paths. Other document IDs are opaque.
private fun Uri.primaryDirectory(): String? {
    if (authority != "com.android.externalstorage.documents") return null
    val id = DocumentsContract.getDocumentId(this)
    return id.takeIf { it.startsWith("primary:") }?.substringAfter(':')?.substringBeforeLast('/', "")
}

internal class PlaylistFiles(
    private val scope: CoroutineScope,
    private val catalog: Catalog,
    private val notice: (Int) -> Unit,
) {
    val preview = MutableStateFlow<PlaylistPreview?>(null)
    val busy = MutableStateFlow(false)

    private fun run(block: suspend () -> Unit) {
        if (!busy.compareAndSet(false, true)) return
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice(R.string.playlist_file_error)
            } finally {
                busy.value = false
            }
        }
    }

    fun read(resolver: ContentResolver, uri: Uri) = run {
        preview.value = withContext(Dispatchers.IO) {
            require(uri.scheme == "content")
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }.orEmpty()
            require(name.substringAfterLast('.').lowercase() in setOf("m3u", "m3u8"))
            val data = ByteArrayOutputStream()
            requireNotNull(resolver.openInputStream(uri)).use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    require(data.size() + n <= M3u.MAX_BYTES)
                    data.write(buffer, 0, n)
                }
            }
            M3u.parse(data.toByteArray(), name, catalog.tracks.first(), uri.primaryDirectory())
        }
    }

    fun write(resolver: ContentResolver, uri: Uri, playlist: Playlist) = run {
        withContext(Dispatchers.IO) {
            require(uri.scheme == "content")
            val tracks = catalog.tracks.first().associateBy { it.id }
            val bytes = M3u.encode(playlist.name, playlist.tracks.map(tracks::getValue), uri.primaryDirectory())
            requireNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        }
        notice(R.string.playlist_exported)
    }
}

@Composable
internal fun ImportPlaylist(model: MobileModel, playlists: List<Playlist>) {
    val resolver = LocalContext.current.contentResolver
    val files = model.collection.playlistFiles
    val candidate by files.preview.collectAsStateWithLifecycle()
    val busy by files.busy.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) files.read(resolver, it)
    }
    ActionIcon(JupiterIcons.FileInput, stringResource(R.string.playlist_import), enabled = !busy) {
        picker.launch(arrayOf("*/*"))
    }
    candidate?.let { result ->
        val suggested = remember(result, playlists) {
            val names = playlists.map { it.name.lowercase() }.toHashSet()
            val base = result.name.trim()
            if (base.isBlank() || validName(base, playlists)) base else
                generateSequence(2) { it + 1 }.map { "$base ($it)" }.first { it.lowercase() !in names }
        }
        PlaylistNameDialog(model, playlists, initial = result.tracks, folderName = suggested,
            titleRes = R.string.playlist_import, options = {
                Column(verticalArrangement = Arrangement.spacedBy(JupiterSpacing.related)) {
                    Text(stringResource(R.string.playlist_matches, result.tracks.size, result.skipped),
                        style = MaterialTheme.typography.titleSmall)
                    Caption(stringResource(when {
                        result.tracks.isEmpty() -> R.string.playlist_no_matches
                        result.skipped > 0 -> R.string.playlist_skip_hint
                        else -> R.string.playlist_order_hint
                    }))
                }
            }) { files.preview.value = null }
    }
}

@Composable
internal fun ExportPlaylist(model: MobileModel, playlist: Playlist, dismiss: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && uri != null) {
            model.collection.playlistFiles.write(resolver, uri, playlist)
        }
        dismiss()
    }
    ThemedDialog(stringResource(R.string.playlist_export), dismiss, sheet = true,
        actions = { CancelButton(dismiss) }) {
        PopupBody {
            Text(playlist.name, Modifier.slowMarquee(), maxLines = 1, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(JupiterSpacing.card))
            GroupDivider()
            for (format in listOf("M3U8", "M3U")) {
                val description = if (format == "M3U8") R.string.playlist_utf8 else R.string.playlist_legacy
                DialogAction(format, icon = JupiterIcons.FileOutput, detail = stringResource(description)) {
                    val base = playlist.name.replace(Regex("""[\\/:*?"<>|]"""), "_").take(120)
                    picker.launch(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(android.content.Intent.CATEGORY_OPENABLE)
                        type = if (format == "M3U8") "application/vnd.apple.mpegurl" else "audio/x-mpegurl"
                        putExtra(android.content.Intent.EXTRA_TITLE, "$base." + format.lowercase())
                    })
                }
            }
        }
    }
}
