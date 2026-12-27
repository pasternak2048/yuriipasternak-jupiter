package com.yp.jupiter.app

import android.graphics.BitmapFactory
import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun MainActivity.CastDialog(cast: CastContext, state: Int, dismiss: () -> Unit) {
    val router = remember { MediaRouter.getInstance(this) }
    val selector = remember(cast) {
        cast.mergedSelector ?: MediaRouteSelector.Builder()
            .addControlCategory(CastMediaControlIntent.categoryForCast(
                BuildConfig.CAST_RECEIVER_ID.ifBlank { CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID }
            )).build()
    }
    fun devices() = router.routes.filter {
        it.isEnabled && !it.isDefault && !it.isBluetooth && it.matchesSelector(selector)
    }.sortedBy { it.name }
    var routes by remember { mutableStateOf(devices()) }
    var selected by remember { mutableStateOf(router.selectedRoute) }
    var volume by remember { mutableIntStateOf(selected.volume) }
    var pending by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(true) }
    val connected = state == CastState.CONNECTED
    val connecting = state == CastState.CONNECTING
    LaunchedEffect(Unit) { delay(7000); searching = false }
    LaunchedEffect(state, pending) {
        if (connected) pending = null
        else if (pending != null) {
            delay(if (connecting) 20000 else 1200)
            pending = null
            failed = true
        }
    }
    DisposableEffect(router, selector, connected) {
        val callback = object : MediaRouter.Callback() {
            fun refresh() {
                routes = devices()
                selected = router.selectedRoute
                volume = selected.volume
            }
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteVolumeChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        }
        router.addCallback(selector, callback, if (connected) 0 else MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        callback.refresh()
        onDispose { router.removeCallback(callback) }
    }
    val colors = MaterialTheme.colorScheme
    val adjustable = connected && !selected.isDefault && selected.volumeMax > 0 &&
        selected.volumeHandling == MediaRouter.RouteInfo.PLAYBACK_VOLUME_VARIABLE
    Dialog(onDismissRequest = dismiss) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(focus) { focus.requestFocus() }
        Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer,
            modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { event ->
                val key = event.nativeKeyEvent
                val step = when (key.keyCode) {
                    KeyEvent.KEYCODE_VOLUME_DOWN -> -1
                    KeyEvent.KEYCODE_VOLUME_UP -> 1
                    else -> 0
                }
                if (!adjustable || step == 0) false else {
                    if (key.action == KeyEvent.ACTION_DOWN) selected.requestUpdateVolume(step)
                    true
                }
            }.focusRequester(focus).focusable()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeviceIcon(connected)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(if (connected) cast.sessionManager.currentCastSession?.castDevice?.friendlyName
                            ?: selected.name else stringResource(R.string.cast_connect),
                            Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(if (connected) R.string.cast_connected else R.string.cast_title),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (connected) colors.primary else colors.onSurfaceVariant)
                    }
                    val close = stringResource(android.R.string.cancel)
                    IconButton(onClick = dismiss, modifier = Modifier.semantics { contentDescription = close }) {
                        val ink = colors.onSurfaceVariant
                        Canvas(Modifier.size(14.dp)) {
                            drawLine(ink, Offset.Zero, Offset(size.width, size.height), 2.dp.toPx())
                            drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx())
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colors.outlineVariant)
                AnimatedContent(connected, label = "Cast connection") { active ->
                    Column {
                        if (active) {
                            CastTrack()
                            if (adjustable) {
                                val label = stringResource(R.string.cast_volume)
                                var drag by remember(selected) { mutableStateOf<Float?>(null) }
                                val value = drag ?: volume.toFloat()
                                Row(Modifier.padding(top = 16.dp)) {
                                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                                    Text("${(value * 100 / selected.volumeMax).roundToInt()}%",
                                        style = MaterialTheme.typography.labelLarge)
                                }
                                Slider(value, { drag = it; selected.requestSetVolume(it.roundToInt()) },
                                    Modifier.semantics { contentDescription = label },
                                    valueRange = 0f..selected.volumeMax.toFloat(), onValueChangeFinished = { drag = null })
                            }
                            FilledTonalButton(onClick = {
                                cast.sessionManager.endCurrentSession(true)
                                dismiss()
                            }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                Text(stringResource(R.string.cast_stop))
                            }
                        } else {
                            if (failed) Text(stringResource(R.string.cast_failed), color = colors.error)
                            if (routes.isEmpty() || connecting || pending != null) {
                                val busy = connecting || pending != null
                                if (busy || searching) LinearProgressIndicator(Modifier.fillMaxWidth())
                                Text(stringResource(when {
                                    busy -> R.string.cast_connecting
                                    searching -> R.string.cast_searching
                                    else -> R.string.cast_empty
                                }), Modifier.padding(vertical = 12.dp), color = colors.onSurfaceVariant)
                            }
                            routes.forEach { route ->
                                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                                    .clickable(enabled = !connecting && pending == null, role = Role.Button) {
                                        failed = false
                                        pending = route.id
                                        route.select()
                                    }.padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    DeviceIcon(pending == route.id)
                                    Text(route.name, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceIcon(active: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tint = if (active) colors.primary else colors.onSurfaceVariant
    Canvas(Modifier.size(40.dp).background(tint.copy(alpha = .12f), CircleShape).padding(9.dp)) {
        val w = size.width
        drawRoundRect(tint, Offset(.04f*w, .12f*w), Size(.92f*w, .62f*w),
            CornerRadius(2.dp.toPx()), style = Stroke(1.6.dp.toPx()))
        drawLine(tint, Offset(.28f*w, .9f*w), Offset(.72f*w, .9f*w), 1.6.dp.toPx())
    }
}

@Composable
private fun MainActivity.CastTrack() {
    val playbackState = playback.state.collectAsState()
    val song by remember { derivedStateOf { playbackState.value.track } }
    val track = song ?: return
    val image by produceState<ImageBitmap?>(null, track.id, track.artworkRevision) {
        value = null
        value = withContext(Dispatchers.IO) {
            try {
                catalog.artwork(track.id, 192)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        image?.let {
            Image(it, null, Modifier.size(56.dp).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
