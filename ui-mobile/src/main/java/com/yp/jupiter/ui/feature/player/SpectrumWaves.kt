package com.yp.jupiter.ui.feature.player

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackState
import com.yp.jupiter.ui.designsystem.theme.isLight
import com.yp.jupiter.ui.shared.CoverPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun PlayerVisualization(
    playback: Playback, state: PlaybackState, height: Dp, cover: CoverPalette?,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val waves = remember(state.queue.current) { ParticleField() }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(playback, waves, state.playing, visible, lifecycle) {
        if (visible) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val levels = MutableStateFlow(emptyList<Float>())
                if (state.playing) launch { playback.spectrum.collect { levels.value = it } }
                var previous = 0L
                while (state.playing || waves.moving) {
                    // Once the envelope settles, wait for sound instead of requesting display frames.
                    if (!waves.moving && levels.value.none { it > 0f }) {
                        levels.first { frame -> frame.any { it > 0f } }
                        previous = 0L
                    }
                    val now = if (state.playing) withInfiniteAnimationFrameNanos { it }
                        else withFrameNanos { it }
                    if (previous != 0L && now - previous < 15_000_000L) continue
                    val dt = if (previous == 0L) .016f else ((now - previous) / 1e9f).coerceIn(0f, .05f)
                    previous = now
                    waves.accept(levels.value, dt, state.playing)
                }
            }
        }
    }

    val light = MaterialTheme.colorScheme.isLight
    val palette = remember(light, cover) { cover?.colors(light) ?: if (light) day else night }
    val modifier = Modifier.fillMaxWidth().height(height)
        .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
    ParticleFlow(waves, palette, modifier)
}

private val night = List(8) { androidx.compose.ui.graphics.lerp(Color(0xFFFFAB24), Color(0xFFFFE275), it / 7f) }
private val day = List(8) { androidx.compose.ui.graphics.lerp(Color(0xFFAC4905), Color(0xFF955D00), it / 7f) }
