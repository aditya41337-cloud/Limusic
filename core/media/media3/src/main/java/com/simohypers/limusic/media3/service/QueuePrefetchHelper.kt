package com.simohypers.limusic.media3.service

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.mediaservice.handler.DownloadHandler
import com.simohypers.limusic.domain.repository.SongRepository
import com.simohypers.limusic.logger.Logger
import com.simohypers.limusic.media3.extension.toSongEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Watches the active Media3 queue and quietly queues the next [PREFETCH_COUNT] tracks
 * through DownloadHandler when Smart Offline + Queue Prefetch are enabled.
 *
 * Deduplicates by queue signature so frequent onTimelineChanged events (such as live
 * lyrics metadata updates) never cancel an in-flight prefetch.
 */
@UnstableApi
class QueuePrefetchHelper(
    private val scope: CoroutineScope,
    private val dataStoreManager: DataStoreManager,
    private val songRepository: SongRepository,
    private val downloadHandler: DownloadHandler,
) {
    private var prefetchJob: Job? = null
    private var lastQueueKey: String? = null

    fun attach(player: Player): Player.Listener {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                schedulePrefetch(player)
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    schedulePrefetch(player)
                }
            }
        }
        player.addListener(listener)
        schedulePrefetch(player)
        return listener
    }

    private fun schedulePrefetch(player: Player) {
        val count = player.mediaItemCount
        val currentIdx = player.currentMediaItemIndex
        if (count <= 1 || currentIdx < 0) return

        val endIdx = (currentIdx + PREFETCH_COUNT).coerceAtMost(count - 1)
        val upcomingItems = mutableListOf<MediaItem>()
        for (i in (currentIdx + 1)..endIdx) {
            val item = player.getMediaItemAt(i)
            if (item.mediaId.isNotBlank()) upcomingItems.add(item)
        }
        if (upcomingItems.isEmpty()) return

        val queueKey = upcomingItems.joinToString(",") { it.mediaId }
        if (queueKey == lastQueueKey && prefetchJob?.isActive == true) return
        if (queueKey == lastQueueKey) return
        lastQueueKey = queueKey

        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            try {
                val enabled = dataStoreManager.getString("smart_offline_enabled").first() == DataStoreManager.TRUE
                val prefetch = dataStoreManager.getString("smart_offline_queue_prefetch").first()?.let { it == DataStoreManager.TRUE } ?: true
                if (!enabled || !prefetch) {
                    lastQueueKey = null
                    return@launch
                }

                val alreadyDownloaded = songRepository.downloadedVideoIds().first()
                val missingItems = upcomingItems.filter { it.mediaId !in alreadyDownloaded }
                if (missingItems.isEmpty()) return@launch

                val missingIds = missingItems.map { it.mediaId }
                val existingById = songRepository.getSongsByListVideoId(missingIds).first().associateBy { it.videoId }
                val songs = missingItems.mapNotNull { item ->
                    existingById[item.mediaId] ?: item.toSongEntity()
                }
                if (songs.isNotEmpty()) {
                    Logger.d(TAG, "Prefetching ${songs.size} upcoming queue track(s)")
                    downloadHandler.downloadTracks(songs)
                }
            } catch (e: Exception) {
                lastQueueKey = null
                Logger.w(TAG, "Queue prefetch skipped: ${e.message}")
            }
        }
    }

    companion object {
        private const val TAG = "QueuePrefetchHelper"
        const val PREFETCH_COUNT = 10
    }
}
