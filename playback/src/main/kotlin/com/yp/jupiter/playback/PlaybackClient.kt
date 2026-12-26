package com.yp.jupiter.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.yp.jupiter.core.Playback
import com.yp.jupiter.core.PlaybackCommand
import com.yp.jupiter.core.PlaybackFailure
import com.yp.jupiter.core.PlaybackState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PlaybackModule {
    @Binds abstract fun playback(client: PlaybackClient): Playback
}

/** The controller binds the service. Private queue commands never cross a Binder boundary. */
@Singleton
internal class PlaybackClient @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : Playback {
    private val latest = MutableStateFlow(PlaybackState())
    override val state = latest.asStateFlow()
    internal val frames = kotlinx.coroutines.flow.MutableSharedFlow<List<Float>>(
        extraBufferCapacity = 1, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    override val spectrum: kotlinx.coroutines.flow.Flow<List<Float>> = frames
    private var controller: ListenableFuture<MediaController>? = null
    private var bindings = 0
    val commands = Channel<PlaybackCommand>(Channel.UNLIMITED)

    fun publish(state: PlaybackState) { latest.value = state }

    override fun connect() {
        bindings++
        bind()
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun bind() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, JupiterService::class.java))
        val connection = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    val active = this@PlaybackClient.controller ?: return
                    if (active.isDone && runCatching { active.get() }.getOrNull() === controller) {
                        this@PlaybackClient.controller = null
                        latest.value = latest.value.copy(playing = false, buffering = false)
                    }
                }
            }).buildAsync()
        controller = connection
        connection.addListener({
            if (controller === connection && runCatching { connection.get() }.isFailure) {
                controller = null
                latest.value = latest.value.copy(failure = PlaybackFailure.ENGINE)
            }
        }, context.mainExecutor)
    }

    override fun disconnect() {
        if (bindings > 0) bindings--
        if (bindings == 0) {
            val old = controller
            controller = null
            old?.let { MediaController.releaseFuture(it) }
        }
    }

    override fun send(command: PlaybackCommand) {
        bind()
        commands.trySend(command)
    }
}
