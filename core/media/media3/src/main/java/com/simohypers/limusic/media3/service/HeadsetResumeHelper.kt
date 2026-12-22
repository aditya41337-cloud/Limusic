package com.simohypers.limusic.media3.service

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Automatically pauses playback when headphones/Bluetooth audio disconnects
 * and resumes when they reconnect (when `smart_offline_headset_resume` is enabled).
 */
@UnstableApi
class HeadsetResumeHelper(
    context: Context,
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var playerRef: Player? = null
    private var enabled = false
    private var registered = false
    private var wasConnected = false
    private var pausedByDisconnect = false

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (!enabled) return
            val connected = isExternalAudioConnected()
            if (connected && !wasConnected && pausedByDisconnect) {
                pausedByDisconnect = false
                playerRef?.play()
            }
            wasConnected = connected
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (!enabled) return
            val connected = isExternalAudioConnected()
            if (!connected && wasConnected && playerRef?.isPlaying == true) {
                pausedByDisconnect = true
                playerRef?.pause()
            }
            wasConnected = connected
        }
    }

    fun start(player: Player) {
        playerRef = player
        wasConnected = isExternalAudioConnected()
        scope.launch {
            dataStoreManager.getString(KEY_HEADSET_RESUME)
                .map { it == DataStoreManager.TRUE }
                .distinctUntilChanged()
                .collect { on ->
                    enabled = on
                    if (on) register() else unregister()
                }
        }
    }

    fun stop() {
        unregister()
        playerRef = null
        pausedByDisconnect = false
    }

    private fun register() {
        if (!registered && audioManager != null) {
            wasConnected = isExternalAudioConnected()
            audioManager.registerAudioDeviceCallback(callback, handler)
            registered = true
        }
    }

    private fun unregister() {
        if (registered && audioManager != null) {
            audioManager.unregisterAudioDeviceCallback(callback)
            registered = false
        }
    }

    private fun isExternalAudioConnected(): Boolean {
        val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        return outputs.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }

    companion object {
        private const val KEY_HEADSET_RESUME = "smart_offline_headset_resume"
    }
}
