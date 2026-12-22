package com.simohypers.limusic.media3.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Skips to the next track on a deliberate phone shake while playback is active
 * and `smart_offline_shake_to_skip` is enabled.
 */
@UnstableApi
class ShakeToSkipHelper(
    context: Context,
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var playerRef: Player? = null
    private var enabled = false
    private var registered = false
    private var lastSkipMs = 0L

    fun attach(player: Player): Player.Listener {
        playerRef = player
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateRegistration()
            }
        }
        player.addListener(listener)

        scope.launch {
            dataStoreManager.getString(KEY_SHAKE_TO_SKIP)
                .map { it == DataStoreManager.TRUE }
                .distinctUntilChanged()
                .collect { on ->
                    enabled = on
                    updateRegistration()
                }
        }
        return listener
    }

    fun stop() {
        unregister()
        playerRef = null
    }

    private fun updateRegistration() {
        val shouldListen = enabled && (playerRef?.isPlaying == true) && accelerometer != null
        if (shouldListen && !registered) {
            sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
            registered = true
        } else if (!shouldListen && registered) {
            unregister()
        }
    }

    private fun unregister() {
        if (registered) {
            sensorManager?.unregisterListener(this)
            registered = false
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || !enabled) return
        val player = playerRef ?: return
        if (!player.isPlaying) return

        val gx = event.values[0] / SensorManager.GRAVITY_EARTH
        val gy = event.values[1] / SensorManager.GRAVITY_EARTH
        val gz = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gx * gx + gy * gy + gz * gz)
        if (gForce > SHAKE_THRESHOLD_G) {
            val now = System.currentTimeMillis()
            if (now - lastSkipMs > COOLDOWN_MS) {
                lastSkipMs = now
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val KEY_SHAKE_TO_SKIP = "smart_offline_shake_to_skip"
        private const val SHAKE_THRESHOLD_G = 2.7f
        private const val COOLDOWN_MS = 1500L
    }
}
