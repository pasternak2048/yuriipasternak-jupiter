package com.yp.jupiter.playback

import android.content.Context
import com.yp.jupiter.core.Catalog
import kotlinx.coroutines.CoroutineScope

@Suppress("UNUSED_PARAMETER")
internal fun outputEngine(context: Context, local: PlaybackEngine, catalog: Catalog, scope: CoroutineScope, focus: AudioFocus): PlaybackEngine = local
