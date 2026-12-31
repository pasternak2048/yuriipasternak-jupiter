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

abstract class PlayerWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as JupiterApplication
        val pending = goAsync()
        app.widgets.get().receive(intent.action) { pending.finish() }
    }
}

private const val PREVIOUS = "jupiter.widget.previous"
private const val TOGGLE = "jupiter.widget.toggle"
private const val NEXT = "jupiter.widget.next"

@Singleton
class JupiterWidgets @Inject constructor(
    @ApplicationContext private val context: Context,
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
    private var cached: Pair<Track, Bitmap?>? = null

    internal fun receive(action: String?, finish: () -> Unit = {}) {
        scope.launch {
            try {
                withTimeoutOrNull(8000) {
                    val command = when (action) {
                        PREVIOUS -> PlaybackCommand.Previous
                        TOGGLE -> PlaybackCommand.Toggle
                        NEXT -> PlaybackCommand.Next
                        else -> null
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
                    it.playWhenReady != before.playWhenReady || it.failure != before.failure ||
                        (command != PlaybackCommand.Toggle && it.queue.current != before.queue.current && it.playWhenReady)
                }
            }
        } finally {
            playback.disconnect()
        }
    }

    private suspend fun refresh(): Unit = updates.withLock {
        val sizes = withContext(Dispatchers.IO) {
            listOf(CompactWidget::class.java, WideWidget::class.java).flatMap { type ->
                manager.getAppWidgetIds(ComponentName(context, type)).map { it to (type == WideWidget::class.java) }
            }
        }
        if (sizes.isEmpty()) {
            observer?.cancel()
            observer = null
            cached = null
            return@withLock
        }
        if (observer == null) {
            observer = scope.launch {
                playback.state.map { it.track to it.playWhenReady }.distinctUntilChanged().drop(1)
                    .collect { refresh() }
            }
        }
        val state = playback.state.value
        withContext(Dispatchers.IO) {
            val track = state.track ?: if (state.queue.revision == 0L) {
                store.get().restore().queue.currentTrack?.let { catalog.get().track(it) }
            } else null
            val art = if (track == null) null else cached?.takeIf { it.first == track }?.second ?: run {
                val bitmap = try {
                    catalog.get().artwork(track.id, 192)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { null }
                cached = track to bitmap
                bitmap
            }
            sizes.forEach { (id, wide) ->
                val options = manager.getAppWidgetOptions(id)
                val key = if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
                    AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
                val width = options.getInt(key)
                val views = views(track, art, state.playWhenReady, if (width > 0) width >= 280 else wide)
                manager.updateAppWidget(id, views)
            }
        }
    }

    internal fun views(track: Track?, art: Bitmap?, playing: Boolean, wide: Boolean): RemoteViews {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        fun control(action: String) = PendingIntent.getBroadcast(context, 0,
            Intent(context, CompactWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)
        fun layout(expanded: Boolean) = widgetViews(context.withJupiterLanguage(), expanded, track, art, playing,
            open, control(PREVIOUS), control(TOGGLE), control(NEXT))
        return if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(
            SizeF(1f, 1f) to layout(false), SizeF(280f, 1f) to layout(true),
        )) else layout(wide)
    }
}
