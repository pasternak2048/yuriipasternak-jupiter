package com.yp.jupiter.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.PowerManager
import com.yp.jupiter.core.TrackId
import com.yp.jupiter.core.Collections
import com.yp.jupiter.ui.widgetTint
import android.util.SizeF
import android.widget.RemoteViews
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.PlaybackStore
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.withJupiterLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CompactWidget : PlayerWidget()
class WideWidget : PlayerWidget()
class LargeWidget : PlayerWidget()

abstract class PlayerWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as JupiterApplication
        val pending = goAsync()
        app.widgets.get().receive(intent.action, intent.identifier?.toLongOrNull()) { pending.finish() }
    }
}

private const val FAVORITE = "jupiter.widget.favorite"
private const val PREVIOUS = "jupiter.widget.previous"
private const val TOGGLE = "jupiter.widget.toggle"
private const val NEXT = "jupiter.widget.next"

@Singleton
class JupiterWidgets @Inject constructor(
    @ApplicationContext private val context: Context,
    private val collections: dagger.Lazy<Collections>,
    private val player: dagger.Lazy<Playback>,
    private val catalog: dagger.Lazy<Catalog>,
    private val store: dagger.Lazy<PlaybackStore>,
) {
    private val playback get() = player.get()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate +
        CoroutineExceptionHandler { _, error -> android.util.Log.w("JupiterWidgets", "Widget update failed", error) })
    private val commands = Mutex()
    private val updates = Mutex()
    private val manager get() = AppWidgetManager.getInstance(context)
    private var observer: Job? = null
    private data class Cover(val track: Track, val image: Bitmap?, val tint: Int)
    private var cached: Cover? = null
    private data class WidgetGroup(val ids: IntArray, val size: WidgetSize, val render: (Long) -> RemoteViews)
    private data class RenderPlan(
        val track: Track?,
        val playing: Boolean,
        val configuration: Configuration,
        val groups: List<WidgetGroup>,
    )
    private var plan: RenderPlan? = null
    private var showProgress = false
    private var favoriteIds: Set<TrackId>? = null

    internal fun receive(action: String?, trackId: Long? = null, finish: () -> Unit = {}) {
        scope.launch {
            try {
                withTimeoutOrNull(8000) {
                    val command = when (action) {
                        PREVIOUS -> PlaybackCommand.Previous
                        TOGGLE -> PlaybackCommand.Toggle
                        NEXT -> PlaybackCommand.Next
                        else -> null
                    }
                    if (action == FAVORITE && trackId != null) commands.withLock {
                        collections.get().toggleFavorite(TrackId(trackId))
                    }
                    if (command != null) commands.withLock { control(command) }
                    refresh()
                }
            } finally {
                finish()
            }
        }
    }

    private suspend fun control(command: PlaybackCommand) {
        val before = playback.state.value
        playback.connect()
        try {
            playback.send(command)
            withTimeoutOrNull(4000) {
                playback.state.first {
                    // A restored queue can signal play intent before the audio output starts.
                    it.failure != before.failure || when {
                        command != PlaybackCommand.Toggle ->
                            it.playing && (it.queue.current != before.queue.current || !before.playing ||
                                it.positionMs < before.positionMs)
                        before.playWhenReady -> !it.playWhenReady
                        else -> it.playing
                    }
                }
            }
        } finally {
            playback.disconnect()
        }
    }

    private fun observe() {
        observer = scope.launch {
            launch {
                collections.get().favorites.distinctUntilChanged().collect { ids ->
                    favoriteIds = ids.toSet()
                    refresh()
                }
            }
            val power = context.getSystemService(PowerManager::class.java)
            playback.state.map { state ->
                val tick = when {
                    !showProgress -> 0L
                    !state.playing -> state.positionMs
                    power.isInteractive -> state.positionMs / 1000
                    else -> -1L
                }
                Triple(state.track, state.playWhenReady, tick)
            }.distinctUntilChanged().drop(1).collect { refresh(playbackOnly = true) }
        }
    }

    private suspend fun refresh(playbackOnly: Boolean = false): Unit = updates.withLock {
        val current = playback.state.value
        val previous = plan
        val currentTrack = current.track
        if (playbackOnly && previous != null && currentTrack != null &&
            previous.track == currentTrack && previous.playing == current.playWhenReady &&
            previous.configuration == context.resources.configuration) {
            if (currentTrack.durationMs <= 0) return@withLock
            withContext(Dispatchers.IO) {
                previous.groups.forEach { group ->
                    if (Build.VERSION.SDK_INT >= 31) {
                        manager.updateAppWidget(group.ids, group.render(current.positionMs))
                    } else if (group.size != WidgetSize.Compact) {
                        val layout = if (group.size == WidgetSize.Large) R.layout.widget_large else R.layout.widget_wide
                        val progress = RemoteViews(context.packageName, layout)
                        progress.setWidgetProgress(group.size, currentTrack.durationMs, current.positionMs)
                        manager.partiallyUpdateAppWidget(group.ids, progress)
                    }
                }
            }
            return@withLock
        }
        // Provider broadcasts (including resize and deletion) and favorites invalidate the plan.
        plan = null
        val configuration = Configuration(context.resources.configuration)
        val sizes = withContext(Dispatchers.IO) {
            listOf(CompactWidget::class.java, WideWidget::class.java, LargeWidget::class.java).flatMap { type ->
                manager.getAppWidgetIds(ComponentName(context, type)).map { id ->
                    val options = manager.getAppWidgetOptions(id)
                    val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    val width = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                        else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                    val height = options.getInt(if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                        else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                    val size = when {
                        width == 0 -> when (type) {
                            LargeWidget::class.java -> WidgetSize.Large
                            WideWidget::class.java -> WidgetSize.Wide
                            else -> WidgetSize.Compact
                        }
                        width < 280 -> WidgetSize.Compact
                        height >= 128 -> WidgetSize.Large
                        else -> WidgetSize.Wide
                    }
                    Triple(id, size, width)
                }
            }
        }
        val progress = sizes.any { it.second != WidgetSize.Compact }
        if (showProgress != progress) {
            showProgress = progress
            playback.setWidgetProgressNeeded(progress)
        }
        if (sizes.isEmpty()) {
            observer?.cancel()
            observer = null
            favoriteIds = null
            cached = null
            return@withLock
        }
        if (observer?.isActive != true) observe()
        val favorites = favoriteIds
        val state = playback.state.value
        withContext(Dispatchers.IO) {
            val saved = if (state.track == null && state.queue.revision == 0L) store.get().restore() else null
            val track = state.track ?: saved?.queue?.currentTrack?.let { catalog.get().track(it) }
            val art = track?.let { item ->
                cached?.takeIf { it.track == item } ?: run {
                    val bitmap = try {
                        catalog.get().artwork(item.id, 240)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                            ?.let { if (Build.VERSION.SDK_INT >= 31) it.asShared() else it }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) { null }
                    Cover(item, bitmap, widgetTint(bitmap))
                }
            }
            cached = art
            val liked = track != null && (favorites?.contains(track.id)
                ?: collections.get().favorites.first().contains(track.id))
            val position = saved?.positionMs ?: state.positionMs
            val responsive = Build.VERSION.SDK_INT >= 31
            val groups = sizes.groupBy { (_, size, width) ->
                if (responsive) null else size to (width >= 344)
            }.values.map { group ->
                val (_, size, width) = group.first()
                val render = renderer(track, art?.image, state.playWhenReady, size, liked, width,
                    art?.tint ?: widgetTint(null))
                val ids = group.map { it.first }.toIntArray()
                manager.updateAppWidget(ids, render(position))
                WidgetGroup(ids, size, render)
            }
            plan = RenderPlan(track, state.playWhenReady, configuration, groups)
        }
    }

    internal fun views(track: Track?, art: Bitmap?, playing: Boolean, size: WidgetSize, favorite: Boolean,
        positionMs: Long, width: Int, tint: Int = widgetTint(art)): RemoteViews =
        renderer(track, art, playing, size, favorite, width, tint)(positionMs)

    private fun renderer(track: Track?, art: Bitmap?, playing: Boolean, size: WidgetSize, favorite: Boolean,
        width: Int, tint: Int): (Long) -> RemoteViews {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        fun control(action: String) = PendingIntent.getBroadcast(context, 0,
            Intent(context, CompactWidget::class.java).setAction(action).apply {
                if (action == FAVORITE) identifier = track?.id?.value?.toString()
            }, PendingIntent.FLAG_IMMUTABLE)
        val localized = context.withJupiterLanguage()
        val previous = control(PREVIOUS)
        val toggle = control(TOGGLE)
        val next = control(NEXT)
        val like = control(FAVORITE)
        // A partial update cannot reliably target every responsive variant. Keep pristine
        // templates and copy before adding progress so actions never accumulate across ticks.
        fun layout(kind: WidgetSize, heart: Boolean = true): (Long) -> RemoteViews {
            val template = widgetViews(localized, kind, track, art, playing,
                open, previous, toggle, next, favorite, like, tint, heart)
            return { position ->
                RemoteViews(template).apply { setWidgetProgress(kind, track?.durationMs ?: 0L, position) }
            }
        }
        if (Build.VERSION.SDK_INT < 31) return layout(size, size == WidgetSize.Large || width >= 344)
        val variants = mapOf(
            SizeF(1f, 1f) to layout(WidgetSize.Compact),
            SizeF(280f, 1f) to layout(WidgetSize.Wide, false),
            SizeF(344f, 1f) to layout(WidgetSize.Wide),
            SizeF(280f, 128f) to layout(WidgetSize.Large),
        )
        return { position -> RemoteViews(variants.mapValues { it.value(position) }) }
    }
}
