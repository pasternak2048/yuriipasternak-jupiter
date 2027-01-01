package com.yp.jupiter.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.yp.jupiter.core.BluetoothSync
import com.yp.jupiter.core.SoundSettings
import com.yp.jupiter.core.ReplayGainMode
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
    internal var coordinator: PlaybackCoordinator? = null

    override suspend fun replaceHistory(replace: suspend () -> Unit) {
        checkNotNull(coordinator).replaceHistory(replace)
    }

    private val prefs = context.getSharedPreferences("sound", Context.MODE_PRIVATE)
    private val effects = MutableStateFlow(SoundSettings(
        replayGain = ReplayGainMode.entries.find { it.name == prefs.getString("gain", null) } ?: ReplayGainMode.OFF,
        preventClipping = prefs.getBoolean("protect", true),
        equalizer = prefs.getBoolean("eq", false),
        bands = List(5) { prefs.getInt("band$it", 0).coerceIn(-12, 12) },
    ))
    override val sound = effects.asStateFlow()

    override fun setSound(settings: SoundSettings) {
        val value = settings.copy(bands = List(5) { (settings.bands.getOrNull(it) ?: 0).coerceIn(-12, 12) })
        if (effects.value == value) return
        effects.value = value
        prefs.edit().putString("gain", value.replayGain.name)
            .putBoolean("protect", value.preventClipping).putBoolean("eq", value.equalizer)
            .also { edit -> value.bands.forEachIndexed { i, db -> edit.putInt("band$i", db) } }
            .apply()
    }

    internal val route = MutableStateFlow<BluetoothSync?>(null)
    override val bluetoothSync = route.asStateFlow()
    private val corrections by lazy { context.getSharedPreferences("visualizer_offsets", Context.MODE_PRIVATE) }

    // Read and updated on Main. Only Apply or Reset writes preferences.
    private var preview: BluetoothSync? = null
    internal fun spectrumRoute(): BluetoothSync? = route.value?.let { active ->
        preview?.takeIf { it.deviceKey == active.deviceKey } ?: active
    }

    override fun previewBluetoothOffset(deviceKey: String, offsetMs: Int?) {
        if (offsetMs == null) {
            if (preview?.deviceKey == deviceKey) preview = null
        } else {
            preview = route.value?.takeIf { it.deviceKey == deviceKey }?.copy(offsetMs = offsetMs.coerceIn(-100, 500))
        }
    }

    internal fun readOffset(key: String) = corrections.getInt(key, 0).coerceIn(-100, 500)

    override fun setBluetoothOffset(deviceKey: String, offsetMs: Int) {
        val current = route.value?.takeIf { it.deviceKey == deviceKey } ?: return
        val offset = offsetMs.coerceIn(-100, 500)
        val editor = corrections.edit()
        if (offset == 0) editor.remove(deviceKey) else editor.putInt(deviceKey, offset)
        editor.apply()
        route.value = current.copy(offsetMs = offset)
    }

    private val latest = MutableStateFlow(PlaybackState())
    override val state = latest.asStateFlow()
    internal val frames = kotlinx.coroutines.flow.MutableSharedFlow<List<Float>>(
        extraBufferCapacity = 1, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    override val spectrum: kotlinx.coroutines.flow.Flow<List<Float>> = frames
    private var controller: ListenableFuture<MediaController>? = null
    private var bindings = 0
    internal val hasBindings get() = bindings > 0
    internal var needsWidgetProgress = false
        private set

    override fun setWidgetProgressNeeded(needed: Boolean) {
        if (needsWidgetProgress == needed) return
        needsWidgetProgress = needed
        if (needed && !hasBindings) coordinator?.refreshProgress()
    }
    val commands = Channel<PlaybackCommand>(Channel.UNLIMITED)

    fun publish(state: PlaybackState) { latest.value = state }

    override fun connect() {
        bindings++
        if (bindings == 1) coordinator?.refreshProgress()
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
