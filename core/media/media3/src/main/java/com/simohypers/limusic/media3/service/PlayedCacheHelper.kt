package com.simohypers.limusic.media3.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.domain.manager.DataStoreManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Records recently played videoIds (with epoch millis) in DataStoreManager according to
 * `smart_offline_played_cache_mode`: "off", "5", "10", or "day".
 */
@UnstableApi
class PlayedCacheHelper(
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
) {
    fun attach(player: Player): Player.Listener {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val videoId = mediaItem?.mediaId ?: return
                if (videoId.isBlank()) return
                recordPlayed(videoId)
            }
        }
        player.addListener(listener)
        return listener
    }

    private fun recordPlayed(videoId: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val mode = dataStoreManager.getString(KEY_MODE).first() ?: "10"
                if (mode == "off") return@launch

                val now = System.currentTimeMillis()
                val existing = dataStoreManager.getString(KEY_HISTORY).first()
                    ?.split(',')
                    ?.mapNotNull { entry ->
                        val parts = entry.split(':')
                        if (parts.size == 2) {
                            val id = parts[0].trim()
                            val ts = parts[1].trim().toLongOrNull()
                            if (id.isNotEmpty() && ts != null) id to ts else null
                        } else null
                    }
                    ?.filter { it.first != videoId }
                    ?.toMutableList()
                    ?: mutableListOf()

                existing.add(0, videoId to now)

                val pruned = when (mode) {
                    "5" -> existing.take(5)
                    "10" -> existing.take(10)
                    "day" -> existing.filter { now - it.second <= DAY_MS }
                    else -> existing.take(10)
                }

                dataStoreManager.putString(
                    KEY_HISTORY,
                    pruned.joinToString(",") { "${it.first}:${it.second}" },
                )
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val KEY_MODE = "smart_offline_played_cache_mode"
        const val KEY_HISTORY = "smart_offline_played_history"
        private const val DAY_MS = 86_400_000L
    }
}
