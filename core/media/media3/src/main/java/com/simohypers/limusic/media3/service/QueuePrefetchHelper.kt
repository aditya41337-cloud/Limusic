package com.simohypers.limusic.media3.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Watches the active Media3 queue and quietly queues the next [PREFETCH_COUNT] tracks
 * through DownloadHandler when Smart Offline + Queue Prefetch are enabled.
 */
@UnstableApi
class QueuePrefetchHelper(
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
    private val songRepository: SongRepository,
    private val downloadHandler: DownloadHandler,
) {
    private var prefetchJob: Job? = null

    fun attach(player: Player): Player.Listener {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                schedulePrefetch(player)
            }
        }
        player.addListener(listener)
        return listener
    }

    private fun schedulePrefetch(player: Player) {
        val count = player.mediaItemCount
        val currentIdx = player.currentMediaItemIndex
        if (count <= 1 || currentIdx < 0) return

        val nextIds = mutableListOf<String>()
        val endIdx = (currentIdx + PREFETCH_COUNT).coerceAtMost(count - 1)
        for (i in (currentIdx + 1)..endIdx) {
            val id = player.getMediaItemAt(i).mediaId
            if (id.isNotBlank()) nextIds.add(id)
        }
        if (nextIds.isEmpty()) return

        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            try {
                val enabled = dataStoreManager.getString("smart_offline_enabled").first() == DataStoreManager.TRUE
                val prefetch = dataStoreManager.getString("smart_offline_queue_prefetch").first()?.let { it == DataStoreManager.TRUE } ?: true
                if (!enabled || !prefetch) return@launch

                val alreadyDownloaded = songRepository.downloadedVideoIds().first()
                val missingIds = nextIds.filter { it !in alreadyDownloaded }
                if (missingIds.isEmpty()) return@launch

                val songs = songRepository.getSongsByListVideoId(missingIds).first()
                if (songs.isNotEmpty()) {
                    Logger.d(TAG, "Prefetching ${songs.size} upcoming queue track(s)")
                    downloadHandler.downloadTracks(songs)
                }
            } catch (e: Exception) {
                Logger.w(TAG, "Queue prefetch skipped: ${e.message}")
            }
        }
    }

    companion object {
        private const val TAG = "QueuePrefetchHelper"
        const val PREFETCH_COUNT = 10
    }
}
