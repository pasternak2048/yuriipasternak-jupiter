package com.yp.jupiter.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.core.content.ContextCompat

internal class AudioFocus(
    private val context: Context,
    private val onChange: (Int) -> Unit,
) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private var active: Lease? = null

    // A request can still have callbacks in the main queue after abandonment.
    private inner class Lease {
        var deviceId: Int? = null
        var interrupted = false
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { change ->
                if (active === this) {
                    if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) interrupted = true
                    if (change == AudioManager.AUDIOFOCUS_GAIN) interrupted = false
                    onChange(change)
                }
            }.build()
        val noisy = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) lostOutput()
            }
        }
        val devices = object : AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                if (removed.any { it.id == deviceId }) lostOutput()
            }
        }
        private fun lostOutput() {
            if (active === this) onChange(AudioManager.AUDIOFOCUS_LOSS)
        }
    }

    fun routed(device: AudioDeviceInfo) {
        val lease = active ?: return
        // Keep the headset identity during calls even if Android switches to the earpiece.
        if (lease.interrupted) return
        val last = lease.deviceId
        if (last != null && last != device.id && device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER &&
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).none { it.id == last }) {
            onChange(AudioManager.AUDIOFOCUS_LOSS)
        } else lease.deviceId = device.id
    }

    fun acquire(): Boolean {
        active?.let { return !it.interrupted }
        val lease = Lease()
        if (manager.requestAudioFocus(lease.request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        active = lease
        ContextCompat.registerReceiver(context, lease.noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED)
        manager.registerAudioDeviceCallback(lease.devices, null)
        return true
    }

    fun abandon() {
        val lease = active ?: return
        active = null
        context.unregisterReceiver(lease.noisy)
        manager.unregisterAudioDeviceCallback(lease.devices)
        manager.abandonAudioFocusRequest(lease.request)
    }
}
