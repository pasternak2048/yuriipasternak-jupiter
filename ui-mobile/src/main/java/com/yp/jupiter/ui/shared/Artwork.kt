package com.yp.jupiter.ui.shared

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yp.jupiter.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Artwork(
    cache: ArtworkCache,
    track: Track,
    modifier: Modifier = Modifier,
    thumbnail: Boolean = false,
    description: String? = null,
    onCoverPalette: ((CoverPalette?) -> Unit)? = null,
    animateCover: Boolean = description != null,
) {
    // All small covers share the 48 dp size, including the slightly smaller mini-player.
    val small = with(LocalDensity.current) { 48.dp.roundToPx() }
    var measured by remember { mutableIntStateOf(0) }
    val edge = if (thumbnail) small else measured
    val key = remember(track, edge) { ArtworkCache.Key(track, edge) }
    val cached = remember(cache, key) { if (edge > 0) cache[key] else null }
    val image = if (cached != null && !animateCover) cached else {
        val loaded by produceState<ImageBitmap?>(cached, cache, key) {
            if (!animateCover) value = null
            if (edge > 0) value = cached ?: cache.load(key)
        }
        loaded
    }
    if (onCoverPalette != null) {
        val cover = image
        LaunchedEffect(cover, track.id, track.artworkRevision) {
            onCoverPalette(cover?.let { withContext(Dispatchers.Default) { coverPalette(it) } })
        }
    }
    Box(
        modifier.aspectRatio(1f)
            .then(if (thumbnail) Modifier else Modifier.onSizeChanged { measured = it.width.coerceAtMost(1024) })
            .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })
            .clip(if (thumbnail) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        if (animateCover) {
            Crossfade(image, animationSpec = tween(if (thumbnail) 180 else 300, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "Player artwork") { cover ->
                cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        } else {
            image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
    }
}
