package com.simohypers.limusic.media3.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tracks daily listening minutes and streak locally in DataStoreManager,
 * and enforces quick sleep timer presets (`off`, `15`, `30`, `45`, `track`).
 */
@UnstableApi
class ListeningStatsHelper(
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
) {
    private var tickerJob: Job? = null
    private var sleepJob: Job? = null
    private var sleepMode: String = "off"
    private var playerRef: Player? = null

    fun attach(player: Player): Player.Listener {
        playerRef = player
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) startStatsTicker() else stopStatsTicker()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (sleepMode == "track" && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    sleepMode = "off"
                    player.pause()
                    scope.launch(Dispatchers.IO) {
                        dataStoreManager.putString(KEY_SLEEP_MODE, "off")
                    }
                }
            }
        }
        player.addListener(listener)
        if (player.isPlaying) startStatsTicker()

        scope.launch {
            dataStoreManager.getString(KEY_SLEEP_MODE)
                .distinctUntilChanged()
                .collect { raw ->
                    val mode = raw?.takeIf { it in setOf("off", "15", "30", "45", "track") } ?: "off"
                    sleepMode = mode
                    applySleepTimer(mode)
                }
        }
        return listener
    }

    fun stop() {
        stopStatsTicker()
        sleepJob?.cancel()
        sleepJob = null
        playerRef = null
    }

    private fun startStatsTicker() {
        if (tickerJob != null) return
        tickerJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(TICK_SECONDS * 1000L)
                val playing = withContext(Dispatchers.Main.immediate) { playerRef?.isPlaying == true }
                if (!playing) continue
                try {
                    val today = System.currentTimeMillis() / 86_400_000L
                    val savedDay = dataStoreManager.getString(KEY_DAILY_DAY).first()?.toLongOrNull() ?: -1L
                    val savedSec = dataStoreManager.getString(KEY_DAILY_SECONDS).first()?.toLongOrNull() ?: 0L
                    val streak = dataStoreManager.getString(KEY_STREAK_DAYS).first()?.toIntOrNull() ?: 0

                    if (savedDay != today) {
                        val nextStreak = if (savedDay == today - 1L) streak + 1 else 1
                        dataStoreManager.putString(KEY_DAILY_DAY, today.toString())
                        dataStoreManager.putString(KEY_DAILY_SECONDS, TICK_SECONDS.toString())
                        dataStoreManager.putString(KEY_STREAK_DAYS, nextStreak.toString())
                    } else {
                        dataStoreManager.putString(KEY_DAILY_SECONDS, (savedSec + TICK_SECONDS).toString())
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun stopStatsTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun applySleepTimer(mode: String) {
        sleepJob?.cancel()
        sleepJob = null
        val minutes = mode.toLongOrNull() ?: return
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            playerRef?.pause()
            sleepMode = "off"
            withContext(Dispatchers.IO) {
                dataStoreManager.putString(KEY_SLEEP_MODE, "off")
            }
        }
    }

    companion object {
        private const val TICK_SECONDS = 30L
        const val KEY_DAILY_DAY = "smart_offline_daily_day"
        const val KEY_DAILY_SECONDS = "smart_offline_daily_seconds"
        const val KEY_STREAK_DAYS = "smart_offline_streak_days"
        const val KEY_SLEEP_MODE = "smart_offline_sleep_timer_mode"
    }
}
