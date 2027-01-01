package com.yp.jupiter.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommands
import com.google.common.util.concurrent.Futures
import com.yp.jupiter.core.BluetoothSync
import com.yp.jupiter.core.Catalog
import com.yp.jupiter.core.PlaybackStore
import com.yp.jupiter.core.Preferences
import com.yp.jupiter.core.SourceResolver
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@UnstableApi
@AndroidEntryPoint
internal class JupiterService : MediaSessionService() {
    @Inject lateinit var client: PlaybackClient
    @Inject lateinit var catalog: Catalog
    @Inject lateinit var resolver: SourceResolver
    @Inject lateinit var store: PlaybackStore
    @Inject lateinit var preferences: Preferences
    @Inject lateinit var renderer: ExoEngine

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var coordinator: PlaybackCoordinator
    private lateinit var session: MediaSession
    private lateinit var player: SessionPlayer
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON && client.needsWidgetProgress) coordinator.refreshProgress()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val focus = AudioFocus(this) { coordinator.focusChanged(it) }
        renderer.onRoute = focus::routed
        player = SessionPlayer({ client.commands.trySend(it) }) { coordinator.setPlaying(it) }
        val builder = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onConnectAsync(
                    session: MediaSession, controller: MediaSession.ControllerInfo,
                ) = Futures.immediateFuture(
                    if (!allowed(controller)) MediaSession.ConnectionResult.reject()
                    else MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                        .setAvailableSessionCommands(SessionCommands.EMPTY)
                        .build()
                )
            })
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            builder.setSessionActivity(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE))
        }
        session = builder.build()
        val engine = outputEngine(this, renderer, catalog, scope, focus)
        val power = getSystemService(PowerManager::class.java)
        coordinator = PlaybackCoordinator(
            scope, engine, catalog, resolver, store, preferences, { engine.remote || focus.acquire() }, focus::abandon,
            SystemClock::elapsedRealtime, foreground = { client.hasBindings },
            backgroundProgress = { client.needsWidgetProgress && power.isInteractive },
        ) { state, progressOnly ->
            client.publish(state)
            player.publish(state, progressOnly)
        }
        coordinator.start(client.commands)
        registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON))
        client.coordinator = coordinator
        scope.launch {
            preferences.settings.map { it.visualizationEnabled }.distinctUntilChanged().collect {
                renderer.visualizationEnabled = it
            }
        }
        scope.launch {
            client.state.map { it.track }.distinctUntilChanged().collectLatest { track ->
                if (track == null) return@collectLatest
                val cover = try {
                    catalog.artwork(track.id, 512)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null // A missing or unreadable cover must not interrupt audio.
                }
                player.publishArtwork(track, cover)
            }
        }
        scope.launch {
            // Settings needs the actual output even when the player canvas is off screen.
            combine(client.route.subscriptionCount, client.frames.subscriptionCount, client.state) { ui, frames, state ->
                (ui + frames > 0) && state.playing && !state.remote
            }.distinctUntilChanged().collectLatest { active ->
                client.route.value = null
                if (active) while (true) {
                    val input = renderer.spectrumInputs().maxByOrNull { it.second }?.first
                    val device = withContext(Dispatchers.IO) { input?.bluetoothDevice() }
                    if (device?.first != client.route.value?.deviceKey) {
                        client.route.value = device?.let { (key, name) ->
                            val offset = withContext(Dispatchers.IO) { client.readOffset(key) }
                            BluetoothSync(key, name, offset)
                        }
                    }
                    delay(500)
                }
            }
        }
        scope.launch {
            client.frames.subscriptionCount.collectLatest { count ->
                if (count > 0) {
                    while (true) {
                        val inputs = renderer.spectrumInputs()
                        val route = client.spectrumRoute()
                        val frame = withContext(Dispatchers.Default) { mixBands(inputs, route) }
                        client.frames.tryEmit(frame)
                        delay(32)
                    }
                }
            }
        }
    }

    private fun allowed(controller: MediaSession.ControllerInfo) =
        controller.uid == Process.myUid() || controller.isTrusted

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        session.takeIf { allowed(controllerInfo) }

    override fun onDestroy() {
        unregisterReceiver(screenOn)
        if (client.coordinator === coordinator) client.coordinator = null
        coordinator.close()
        scope.cancel()
        client.route.value = null
        session.release()
        player.release()
        super.onDestroy()
    }
}
