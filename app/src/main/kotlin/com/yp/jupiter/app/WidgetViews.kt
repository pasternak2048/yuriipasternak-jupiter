package com.yp.jupiter.app

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import com.yp.jupiter.core.Track
import com.yp.jupiter.ui.R as UiR

internal fun widgetViews(
    context: Context,
    wide: Boolean,
    track: Track?,
    artwork: Bitmap?,
    playing: Boolean,
    open: PendingIntent,
    previous: PendingIntent,
    toggle: PendingIntent,
    next: PendingIntent,
): RemoteViews {
    val layout = if (wide) R.layout.widget_wide else R.layout.widget_compact
    return RemoteViews(context.packageName, layout).apply {
        setOnClickPendingIntent(R.id.widget_root, open)
        setTextViewText(R.id.widget_title, track?.title ?: context.getString(R.string.app_name))
        setTextViewText(R.id.widget_artist, track?.artist?.ifBlank { context.getString(UiR.string.unknown_artist) }
            ?: context.getString(R.string.widget_idle))
        if (track != null && artwork != null) setImageViewBitmap(R.id.widget_art, artwork)
        else setImageViewResource(R.id.widget_art, R.drawable.launcher_planet)
        setViewVisibility(R.id.widget_controls, if (track == null) View.GONE else View.VISIBLE)
        if (track == null) return@apply
        setImageViewResource(R.id.widget_toggle, if (playing) R.drawable.widget_pause else R.drawable.widget_play)
        setContentDescription(R.id.widget_toggle, context.getString(if (playing) UiR.string.pause else UiR.string.play))
        setOnClickPendingIntent(R.id.widget_toggle, toggle)
        if (wide) {
            setContentDescription(R.id.widget_previous, context.getString(UiR.string.previous))
            setContentDescription(R.id.widget_next, context.getString(UiR.string.next))
            setOnClickPendingIntent(R.id.widget_previous, previous)
            setOnClickPendingIntent(R.id.widget_next, next)
        }
    }
}
