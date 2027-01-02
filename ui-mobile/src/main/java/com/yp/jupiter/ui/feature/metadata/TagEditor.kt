package com.yp.jupiter.ui.feature.metadata

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yp.jupiter.core.*
import com.yp.jupiter.ui.MobileModel
import com.yp.jupiter.ui.R
import com.yp.jupiter.ui.designsystem.components.Caption
import com.yp.jupiter.ui.designsystem.components.DialogAction
import com.yp.jupiter.ui.designsystem.components.GroupDivider
import com.yp.jupiter.ui.designsystem.components.PopupBody
import com.yp.jupiter.ui.designsystem.components.ThemedDialog
import com.yp.jupiter.ui.designsystem.icons.JupiterIcons
import com.yp.jupiter.ui.designsystem.theme.JupiterSpacing
import com.yp.jupiter.ui.designsystem.theme.LocalWideLayout
import com.yp.jupiter.ui.shared.Artwork
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Picture(val bitmap: Bitmap, val jpeg: ByteArray)

private fun picture(resolver: ContentResolver, uri: Uri): Picture {
    require(uri.scheme == "content")
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val size = info.size
        val scale = maxOf(size.width, size.height) / 1200.0
        if (scale > 1) decoder.setTargetSize(maxOf(1, (size.width / scale).toInt()), maxOf(1, (size.height / scale).toInt()))
    }
    val output = ByteArrayOutputStream()
    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 93, output) && output.size() <= 5 * 1024 * 1024)
    return Picture(bitmap, output.toByteArray())
}

private enum class WriteStep { Idle, Save, AwaitPermission, Retry }

@Composable
internal fun TagEditor(model: MobileModel, track: Track, dismiss: () -> Unit) {
    val original = remember(track.id) { track }
    val resolver = LocalContext.current.contentResolver
    var title by rememberSaveable { mutableStateOf(if (original.titleMissing) "" else original.title) }
    var artist by rememberSaveable { mutableStateOf(original.artist) }
    var album by rememberSaveable { mutableStateOf(original.album) }
    var albumArtist by rememberSaveable { mutableStateOf(original.albumArtist) }
    var genre by rememberSaveable { mutableStateOf(original.genre) }
    fun Int.number() = if (this > 0) toString() else ""
    var year by rememberSaveable { mutableStateOf(original.year.number()) }
    var number by rememberSaveable { mutableStateOf(original.trackNumber.number()) }
    var disc by rememberSaveable { mutableStateOf(original.discNumber.number()) }
    var imageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var remove by rememberSaveable { mutableStateOf(false) }
    var restoring by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableIntStateOf(0) }
    var step by remember { mutableStateOf(WriteStep.Idle) }
    var hasOriginal by remember { mutableStateOf(false) }
    LaunchedEffect(original.id) {
        hasOriginal = withContext(Dispatchers.IO) { model.catalog.hasOriginal(original.id) }
    }
    val playback = model.playback.state.collectAsStateWithLifecycle()
    val playing by remember(playback, original.id) {
        derivedStateOf { playback.value.let { it.track?.id == original.id && (it.playing || it.playWhenReady) } }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { imageUri = uri; remove = false; error = 0 }
    }
    val picture by key(imageUri) {
        produceState<Picture?>(null) {
            val uri = imageUri ?: return@produceState
            try {
                value = withContext(Dispatchers.IO) { picture(resolver, uri) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                imageUri = null
                step = WriteStep.Idle
                error = R.string.tags_invalid_image
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) step = WriteStep.Retry
        else { step = WriteStep.Idle; error = R.string.tags_permission }
    }
    val edited = original.copy(title = title.trim(), titleMissing = title.isBlank(), artist = artist.trim(),
        album = album.trim(), albumArtist = albumArtist.trim(), genre = genre.trim(),
        year = year.toIntOrNull() ?: 0, trackNumber = number.toIntOrNull() ?: 0, discNumber = disc.toIntOrNull() ?: 0)
    val invalidYear = year.isNotEmpty() && edited.year !in 1000..9999
    val invalidNumber = number.isNotEmpty() && edited.trackNumber <= 0
    val invalidDisc = disc.isNotEmpty() && edited.discNumber <= 0
    val invalid = invalidYear || invalidNumber || invalidDisc
    val busy = step != WriteStep.Idle
    val loading = imageUri != null && picture == null
    val changed = remove || picture != null || edited != original.copy(title = if (original.titleMissing) "" else original.title)
    val canWrite = !playing && (restoring || (original.available && !loading && !invalid && changed))

    LaunchedEffect(step, loading) {
        if ((step != WriteStep.Save && step != WriteStep.Retry) || loading) return@LaunchedEffect
        fun request(sender: IntentSender) {
            if (step == WriteStep.Retry) {
                step = WriteStep.Idle
                error = R.string.tags_permission
                return
            }
            step = WriteStep.AwaitPermission
            permission.launch(IntentSenderRequest.Builder(sender).build())
        }
        if (!canWrite) { step = WriteStep.Idle; return@LaunchedEffect }
        try {
            val result = try {
                withContext(Dispatchers.IO) {
                    if (restoring) model.catalog.restoreOriginal(original.id)
                    else model.catalog.editTags(TagEdit(edited, if (remove) byteArrayOf() else picture?.jpeg))
                }
            } catch (e: RecoverableSecurityException) {
                request(e.userAction.actionIntent.intentSender)
                return@LaunchedEffect
            }
            when (result) {
                TagResult.Saved -> {
                    model.feedback.notifyUser(R.string.tags_saved)
                    dismiss()
                }
                is TagResult.NeedPermission -> {
                    if (Build.VERSION.SDK_INT >= 30) {
                        request(MediaStore.createWriteRequest(resolver, listOf(result.uri.toUri())).intentSender)
                    } else error = R.string.tags_permission
                }
                TagResult.Changed -> error = R.string.tags_changed
                TagResult.Failed -> error = R.string.save_error
                TagResult.RecoveryNeeded -> { hasOriginal = true; error = R.string.tags_recover }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.save_error
        } finally {
            if (step != WriteStep.AwaitPermission) step = WriteStep.Idle
        }
    }

    fun cancel() {
        if (busy) return
        if (restoring) restoring = false else dismiss()
    }
    ThemedDialog(stringResource(if (restoring) R.string.tags_restore else R.string.tags_edit), ::cancel, editor = !restoring, actions = {
        TextButton(onClick = ::cancel, enabled = !busy) { Text(stringResource(R.string.cancel)) }
        Button(onClick = { error = 0; step = WriteStep.Save }, enabled = canWrite && !busy) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(stringResource(if (restoring) R.string.tags_restore else R.string.tags_save))
        }
    }) {
        if (playing) Caption(stringResource(R.string.tags_pause))
        else if (error != 0) Text(stringResource(error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        PopupBody {
            if (restoring) {
                Text(stringResource(R.string.tags_confirm))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(JupiterSpacing.related)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
                        val cover = Modifier.size(84.dp).clip(MaterialTheme.shapes.small)
                        val description = stringResource(R.string.tags_cover)
                        val picked = picture
                        when {
                            loading -> Box(cover, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                            remove -> Box(cover, contentAlignment = Alignment.Center) { Icon(JupiterIcons.Music, stringResource(R.string.tags_removed)) }
                            picked != null -> Image(picked.bitmap.asImageBitmap(), description, cover, contentScale = ContentScale.Crop)
                            else -> Artwork(model.artwork, original, cover, description = description)
                        }
                        Column(Modifier.weight(1f)) {
                            DialogAction(stringResource(R.string.tags_change), enabled = !busy && !loading,
                                icon = JupiterIcons.Folder) { picker.launch(arrayOf("image/*")) }
                            DialogAction(stringResource(R.string.tags_remove), enabled = !busy && !loading && !remove,
                                icon = JupiterIcons.Trash) {
                                imageUri = null
                                remove = true
                            }
                        }
                    }
                    Caption(stringResource(R.string.tags_intro))
                    GroupDivider()
                    @Composable
                    fun field(label: Int, value: String, numeric: Boolean = false, bad: Boolean = false,
                              modifier: Modifier = Modifier, update: (String) -> Unit) {
                        OutlinedTextField(value, { input ->
                            if (!numeric || input.all { it in '0'..'9' }) update(input)
                        }, modifier.fillMaxWidth().testTag("tags_" + label), enabled = !busy,
                            label = { Text(stringResource(label), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                            singleLine = true, isError = bad,
                            keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
                                imeAction = if (label == R.string.disc_number) androidx.compose.ui.text.input.ImeAction.Done
                                else androidx.compose.ui.text.input.ImeAction.Next),
                            shape = MaterialTheme.shapes.medium)
                    }
                    @Composable
                    fun pair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
                        if (LocalWideLayout.current) {
                            Row(horizontalArrangement = Arrangement.spacedBy(JupiterSpacing.card)) {
                                first(Modifier.weight(1f))
                                second(Modifier.weight(1f))
                            }
                        } else {
                            first(Modifier)
                            second(Modifier)
                        }
                    }
                    pair({ m -> field(R.string.maintenance_title, title, modifier = m) { title = it } },
                        { m -> field(R.string.artist, artist, modifier = m) { artist = it } })
                    pair({ m -> field(R.string.album, album, modifier = m) { album = it } },
                        { m -> field(R.string.album_artist, albumArtist, modifier = m) { albumArtist = it } })
                    Spacer(Modifier.height(4.dp))
                    GroupDivider()
                    pair({ m -> field(R.string.genre, genre, modifier = m) { genre = it } },
                        { m -> field(R.string.maintenance_year, year, true, invalidYear, m) { year = it } })
                    pair({ m -> field(R.string.track_number, number, true, invalidNumber, m) { number = it } },
                        { m -> field(R.string.disc_number, disc, true, invalidDisc, m) { disc = it } })
                    if (invalid) Caption(stringResource(R.string.tags_invalid_number))
                    if (hasOriginal) TextButton(onClick = { restoring = true }, enabled = !busy && !playing) {
                        Text(stringResource(R.string.tags_restore))
                    }
                }
            }
        }
    }
}
