package com.yp.jupiter.app

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.R as UiR

internal enum class WidgetSize { Compact, Wide, Large }

private fun widgetTime(seconds: Long): String {
    val minutes = seconds / 60
    val clock = "${minutes % 60}:${(seconds % 60).toString().padStart(2, '0')}"
    return if (minutes < 60) clock else "${minutes / 60}:${clock.padStart(5, '0')}"
}

internal fun widgetViews(
    context: Context,
    size: WidgetSize,
    track: Track?,
    artwork: Bitmap?,
    playing: Boolean,
    open: PendingIntent,
    previous: PendingIntent,
    toggle: PendingIntent,
    next: PendingIntent,
    favorite: Boolean,
    toggleFavorite: PendingIntent,
    tint: Int,
    showFavorite: Boolean = true,
): RemoteViews {
    val layout = when (size) {
        WidgetSize.Compact -> R.layout.widget_compact
        WidgetSize.Wide -> R.layout.widget_wide
        WidgetSize.Large -> R.layout.widget_large
    }
    return RemoteViews(context.packageName, layout).apply {
        setInt(R.id.widget_backdrop, "setColorFilter", tint)
        setOnClickPendingIntent(R.id.widget_root, open)
        setTextViewText(R.id.widget_title, track?.title ?: context.getString(R.string.app_name))
        setTextViewText(R.id.widget_artist, track?.artist?.ifBlank { context.getString(UiR.string.unknown_artist) }
            ?: context.getString(R.string.widget_idle))
        if (track != null && artwork != null) setImageViewBitmap(R.id.widget_art, artwork)
        else setImageViewResource(R.id.widget_art, R.drawable.launcher_planet)
        setViewVisibility(R.id.widget_controls, if (track == null) View.GONE else View.VISIBLE)
        if (size != WidgetSize.Compact) {
            val duration = track?.durationMs ?: 0L
            val progress = if (duration > 0) View.VISIBLE else View.GONE
            setViewVisibility(R.id.widget_progress, progress)
            if (size == WidgetSize.Large) setViewVisibility(R.id.widget_timeline, progress)
            val like = track != null && (size == WidgetSize.Large || showFavorite)
            setViewVisibility(R.id.widget_favorite, if (like) View.VISIBLE else View.GONE)
            if (like) {
                setImageViewResource(R.id.widget_favorite,
                    if (favorite) R.drawable.widget_favorite_filled else R.drawable.widget_favorite)
                setContentDescription(R.id.widget_favorite,
                    context.getString(if (favorite) R.string.widget_unlike else R.string.widget_like))
                setOnClickPendingIntent(R.id.widget_favorite, toggleFavorite)
            }
        }
        if (track == null) return@apply
        setImageViewResource(R.id.widget_toggle, if (playing) R.drawable.widget_pause else R.drawable.widget_play)
        setContentDescription(R.id.widget_toggle, context.getString(if (playing) UiR.string.pause else UiR.string.play))
        setOnClickPendingIntent(R.id.widget_toggle, toggle)
        if (size != WidgetSize.Compact) {
            setContentDescription(R.id.widget_previous, context.getString(UiR.string.previous))
            setContentDescription(R.id.widget_next, context.getString(UiR.string.next))
            setOnClickPendingIntent(R.id.widget_previous, previous)
            setOnClickPendingIntent(R.id.widget_next, next)
        }
    }
}

internal fun RemoteViews.setWidgetProgress(size: WidgetSize, duration: Long, positionMs: Long) {
    if (size == WidgetSize.Compact || duration <= 0L) return
    val position = positionMs.coerceIn(0L, duration)
    setProgressBar(R.id.widget_progress, 1000, (position * 1000.0 / duration).toInt(), false)
    if (size == WidgetSize.Large) {
        setTextViewText(R.id.widget_elapsed, widgetTime(position / 1000))
        setTextViewText(R.id.widget_remaining, "−" + widgetTime(duration / 1000 - position / 1000))
    }
}
