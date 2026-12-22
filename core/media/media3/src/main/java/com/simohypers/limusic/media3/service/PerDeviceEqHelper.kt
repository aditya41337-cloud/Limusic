package com.simohypers.limusic.media3.service

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Remembers and restores the user's built-in equalizer curve (10 bands + preamp)
 * per audio output category (`bluetooth`, `wired`, `usb`, `speaker`).
 */
@UnstableApi
class PerDeviceEqHelper(
    context: Context,
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var enabled = false
    private var registered = false
    private var activeDeviceKey: String? = null

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (enabled) onOutputChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (enabled) onOutputChanged()
        }
    }

    fun start() {
        scope.launch {
            dataStoreManager.getString(KEY_AUTO_EQ)
                .map { it == DataStoreManager.TRUE }
                .distinctUntilChanged()
                .collect { on ->
                    enabled = on
                    if (on) {
                        register()
                        onOutputChanged()
                    } else {
                        unregister()
                    }
                }
        }
    }

    fun stop() {
        unregister()
        activeDeviceKey = null
    }

    private fun register() {
        if (!registered && audioManager != null) {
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

    private fun currentOutputKey(): String {
        val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        return when {
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    it.type == AudioDeviceInfo.TYPE_HEARING_AID
            } -> "bluetooth"
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
            } -> "wired"
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_DEVICE
            } -> "usb"
            else -> "speaker"
        }
    }

    private fun onOutputChanged() {
        val nextKey = currentOutputKey()
        val prevKey = activeDeviceKey
        if (nextKey == prevKey) return
        activeDeviceKey = nextKey

        scope.launch(Dispatchers.IO) {
            try {
                // Persist previous device's active curve before switching
                if (prevKey != null) {
                    val currentBands = dataStoreManager.equalizerBands.first()
                    val currentPreamp = dataStoreManager.equalizerPreamp.first()
                    dataStoreManager.putString(bandKey(prevKey), currentBands)
                    dataStoreManager.putString(preampKey(prevKey), currentPreamp.toString())
                }

                // Restore saved curve for the new device if one exists
                val savedBandsRaw = dataStoreManager.getString(bandKey(nextKey)).first()
                if (savedBandsRaw != null) {
                    val bands = savedBandsRaw.split(',').mapNotNull { it.trim().toFloatOrNull() }
                    dataStoreManager.setEqualizerBands(bands)
                    val savedPreamp = dataStoreManager.getString(preampKey(nextKey)).first()?.toFloatOrNull()
                    if (savedPreamp != null) {
                        dataStoreManager.setEqualizerPreamp(savedPreamp)
                    }
                    Logger.d(TAG, "Restored EQ profile for $nextKey (${bands.size} bands)")
                }
            } catch (e: Exception) {
                Logger.w(TAG, "Per-device EQ switch failed: ${e.message}")
            }
        }
    }

    private fun bandKey(device: String) = "smart_offline_eq_bands_$device"
    private fun preampKey(device: String) = "smart_offline_eq_preamp_$device"

    companion object {
        private const val TAG = "PerDeviceEqHelper"
        private const val KEY_AUTO_EQ = "smart_offline_auto_eq"
    }
}
